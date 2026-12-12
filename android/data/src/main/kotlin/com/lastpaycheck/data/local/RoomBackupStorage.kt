package com.lastpaycheck.data.local

import androidx.room.withTransaction
import com.lastpaycheck.domain.model.PauseReason
import kotlinx.serialization.json.Json

internal interface BackupStorage {
    suspend fun read(): BackupBundle?
    suspend fun restore(bundle: BackupBundle, expectedHash: String?)
}

internal class RoomBackupStorage(
    private val database: LocalDatabase,
    private val recovery: BackupRecoveryArchive
) : BackupStorage {
    private val dao = database.sessions()

    override suspend fun read(): BackupBundle? = database.withTransaction { readLocked() }

    private suspend fun readLocked(): BackupBundle? {
        val snapshot = dao.snapshot(0) ?: return null
        return BackupBundle(
            snapshot,
            dao.transactions(snapshot.sessionId),
            dao.receipts(snapshot.sessionId),
            database.promos().all()
        ).also { it.session() }
    }

    override suspend fun restore(bundle: BackupBundle, expectedHash: String?) {
        database.withTransaction {
            val session = bundle.session()
            val local = readLocked()
            check(local?.let(BackupCodec::hash) == expectedHash)
            local?.let {
                try {
                    recovery.writeVerified(it)
                } catch (error: java.io.IOException) {
                    throw BackupRecoveryFailure(error)
                }
            }
            val paused = session.copy(
                revision = Math.addExact(
                    maxOf(
                        session.revision,
                        local?.session()?.takeIf { it.id == session.id }?.revision ?: 0
                    ),
                    1L
                ),
                clock = session.clock.copy(
                    pauseReasons = setOf(PauseReason.MANUAL)
                )
            )
            val payload = Json.encodeToString(paused.toStored())
            val row = bundle.snapshot.copy(
                revision = paused.revision,
                payload = payload,
                sha256 = backupHash(payload)
            )
            dao.trimReceipts(session.id, -1)
            dao.trimTransactions(session.id, -1)
            bundle.receipts.forEach { dao.insertReceipt(it) }
            dao.insertTransactions(bundle.transactions)
            bundle.promos.forEach {
                if (database.promos().find(it.campaignId) == null) {
                    database.promos().insert(it)
                }
            }
            if (local != null && BackupCodec.isContinuation(local, bundle)) {
                dao.put(local.snapshot.copy(slot = 1))
            } else {
                dao.deleteSnapshot(1)
            }
            dao.put(row)
        }
    }
}
