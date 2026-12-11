package com.lastpaycheck.domain.repository

import com.lastpaycheck.domain.model.SessionRevision

enum class CloudBackupIssue { AUTH, NETWORK, CONFLICT, INVALID, TOO_LARGE, STORAGE }

sealed interface CloudBackupResult<out T> {
    data class Success<T>(val value: T) : CloudBackupResult<T>
    data class Failure(val issue: CloudBackupIssue) : CloudBackupResult<Nothing>
}

/** Review ticket binds explicit actions to the authenticated owner and both unchanged snapshots. */
data class CloudBackupPreview(
    val owner: String,
    val cloudRevision: Int,
    val cloudGameId: String?,
    val cloudDay: Long?,
    val updatedAt: String?,
    val localRevision: SessionRevision?,
    val localHash: String?,
    val cloudHash: String?,
    val canUpload: Boolean,
    val canRestore: Boolean,
    val legacyDataPresent: Boolean = false
)

interface CloudBackupRepository {
    suspend fun preview(): CloudBackupResult<CloudBackupPreview>
    suspend fun upload(review: CloudBackupPreview): CloudBackupResult<Unit>
    suspend fun restore(review: CloudBackupPreview): CloudBackupResult<Unit>
}
