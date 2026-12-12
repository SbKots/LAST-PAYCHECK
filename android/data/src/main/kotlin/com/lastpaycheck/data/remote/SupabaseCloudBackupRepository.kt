package com.lastpaycheck.data.remote

import com.lastpaycheck.data.auth.SupabaseAccountRepository
import com.lastpaycheck.data.local.BackupBundle
import com.lastpaycheck.data.local.BackupCodec
import com.lastpaycheck.data.local.BackupStorage
import com.lastpaycheck.data.local.BackupTooLarge
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.data.remote.dto.SaveArgsDto
import com.lastpaycheck.data.remote.dto.SaveRequestDto
import com.lastpaycheck.domain.model.AuthError
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.RemoteFailure
import com.lastpaycheck.domain.repository.CloudBackupIssue
import com.lastpaycheck.domain.repository.CloudBackupPreview
import com.lastpaycheck.domain.repository.CloudBackupRepository
import com.lastpaycheck.domain.repository.CloudBackupResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Explicit, owner-bound backup/restore over the existing RLS view and revision-checked RPC. */
class SupabaseCloudBackupRepository internal constructor(
    private val storage: BackupStorage,
    private val network: SupabaseNetwork,
    private val now: () -> String = { java.time.Instant.now().toString() },
    private val owner: suspend () -> String?
) : CloudBackupRepository {
    constructor(
        local: LocalPersistence,
        network: SupabaseNetwork,
        account: SupabaseAccountRepository
    ) :
        this(local.backupStorage, network, owner = {
            // providerToken refreshes the protected Auth session and verifies the user remotely.
            when (val current = account.current()) {
                is com.lastpaycheck.domain.model.AuthResult.Success -> current.value?.id
                is com.lastpaycheck.domain.model.AuthResult.Failure -> {
                    val issue = when (current.reason) {
                        AuthError.NETWORK,
                        AuthError.TIMEOUT -> CloudBackupIssue.NETWORK
                        AuthError.STORAGE -> CloudBackupIssue.STORAGE
                        AuthError.INVALID_RESPONSE -> CloudBackupIssue.INVALID
                        AuthError.SERVER,
                        AuthError.CONFIGURATION,
                        AuthError.UNKNOWN -> CloudBackupIssue.SERVER
                        else -> CloudBackupIssue.AUTH
                    }
                    fail(issue)
                }
                is com.lastpaycheck.domain.model.AuthResult.Invalid -> null
            }
        })

    private val mutex = Mutex()

    override suspend fun preview() = guarded {
        val state = state()
        CloudBackupResult.Success(state.review)
    }

    override suspend fun upload(review: CloudBackupPreview) = guarded {
        val state = state()
        if (state.review != review || !review.canUpload) fail(CloudBackupIssue.CONFLICT)
        val local = state.local ?: fail(CloudBackupIssue.STORAGE)
        val encoded = BackupCodec.withBackup(state.document, review.owner, local, now())
        val saved = remote {
            network.saveApi.saveGame(
                SaveRequestDto(
                    SaveArgsDto(encoded, review.cloudRevision)
                ),
                review.owner
            )
        }
        val savedBundle = BackupCodec.fromDocument(review.owner, saved.snapshot)
            ?: fail(CloudBackupIssue.INVALID)
        if (saved.userId != review.owner || saved.revision != review.cloudRevision + 1 ||
            saved.snapshot != encoded ||
            BackupCodec.hash(savedBundle) != review.localHash
        ) {
            fail(CloudBackupIssue.INVALID)
        }
        CloudBackupResult.Success(Unit)
    }

    override suspend fun restore(review: CloudBackupPreview) = guarded {
        val state = state()
        if (state.review != review || !review.canRestore) fail(CloudBackupIssue.CONFLICT)
        storage.restore(state.cloud ?: fail(CloudBackupIssue.INVALID), review.localHash)
        CloudBackupResult.Success(Unit)
    }

    private data class State(
        val local: BackupBundle?,
        val cloud: BackupBundle?,
        val document: kotlinx.serialization.json.JsonObject,
        val review: CloudBackupPreview
    )

    private suspend fun state(): State {
        val id = owner() ?: fail(CloudBackupIssue.AUTH)
        val rows = remote { network.saveApi.readOwnSave(id) }
        if (rows.size > 1 || rows.any { it.userId != id || it.revision <= 0 }) {
            fail(CloudBackupIssue.INVALID)
        }
        val row = rows.singleOrNull()
        val document = row?.snapshot ?: kotlinx.serialization.json.JsonObject(emptyMap())
        val cloud = BackupCodec.fromDocument(id, document)
        val local = storage.read()
        val localSession = local?.session()
        val cloudSession = cloud?.session()
        return State(
            local,
            cloud,
            document,
            CloudBackupPreview(
                id, row?.revision ?: 0, cloudSession?.id, cloudSession?.clock?.day, row?.updatedAt,
                localSession?.identity,
                local?.let(
                    BackupCodec::hash
                ),
                row?.let { com.lastpaycheck.data.local.backupHash(document.toString()) },
                local != null && (cloud == null || BackupCodec.isContinuation(cloud, local)),
                cloud != null,
                document.keys.any { it != com.lastpaycheck.data.local.ANDROID_BACKUP_KEY },
                cloudSession?.let {
                    com.lastpaycheck.domain.repository.CloudGameSummary(
                        it.player.name,
                        it.clock.day,
                        it.player.level,
                        it.player.moneyMinor,
                        it.revision,
                        1
                    )
                },
                localSession?.let {
                    com.lastpaycheck.domain.repository.CloudGameSummary(
                        it.player.name,
                        it.clock.day,
                        it.player.level,
                        it.player.moneyMinor,
                        it.revision,
                        1
                    )
                },
                BackupCodec.creationDate(document)
            )
        )
    }

    private suspend fun <T : Any> remote(call: suspend () -> retrofit2.Response<T>): T =
        when (val result = network.calls.execute(call)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> {
                val issue = when ((result.error as? GameError.Remote)?.reason) {
                    RemoteFailure.AUTH_REQUIRED, RemoteFailure.FORBIDDEN -> CloudBackupIssue.AUTH
                    RemoteFailure.STALE_REVISION, RemoteFailure.CONFLICT ->
                        CloudBackupIssue.CONFLICT
                    RemoteFailure.INVALID_RESPONSE -> CloudBackupIssue.INVALID
                    RemoteFailure.SERVER, RemoteFailure.HTTP -> CloudBackupIssue.SERVER
                    else -> CloudBackupIssue.NETWORK
                }
                fail(issue)
            }
        }

    private suspend fun <T> guarded(
        block: suspend () -> CloudBackupResult<T>
    ): CloudBackupResult<T> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: BackupFailure) {
                CloudBackupResult.Failure(error.issue)
            } catch (_: com.lastpaycheck.data.local.BackupRecoveryFailure) {
                CloudBackupResult.Failure(CloudBackupIssue.STORAGE)
            } catch (_: BackupTooLarge) {
                CloudBackupResult.Failure(CloudBackupIssue.TOO_LARGE)
            } catch (_: IllegalStateException) {
                CloudBackupResult.Failure(CloudBackupIssue.CONFLICT)
            } catch (_: android.database.sqlite.SQLiteException) {
                CloudBackupResult.Failure(CloudBackupIssue.STORAGE)
            } catch (_: IllegalArgumentException) {
                CloudBackupResult.Failure(CloudBackupIssue.INVALID)
            } catch (_: java.io.IOException) {
                CloudBackupResult.Failure(CloudBackupIssue.NETWORK)
            } catch (_: RuntimeException) {
                CloudBackupResult.Failure(CloudBackupIssue.INVALID)
            }
        }
    }
}

private class BackupFailure(val issue: CloudBackupIssue) : RuntimeException()
private fun fail(issue: CloudBackupIssue): Nothing = throw BackupFailure(issue)
