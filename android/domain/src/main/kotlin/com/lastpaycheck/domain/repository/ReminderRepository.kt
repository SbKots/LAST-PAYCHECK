package com.lastpaycheck.domain.repository

import com.lastpaycheck.domain.model.DomainResult
import kotlinx.coroutines.flow.Flow

data class NotificationAccess(val permissionGranted: Boolean, val deliveryAllowed: Boolean)

/**
 * Opt-in reminder settings and delivery boundary. Delivery must recheck both persisted opt-in and
 * platform notification availability; background reminders must not advance or modify GameSession.
 */
interface ReminderRepository {
    fun observeEnabled(): Flow<DomainResult<Boolean>>
    fun access(): NotificationAccess
    suspend fun setEnabled(enabled: Boolean): DomainResult<Unit>
    suspend fun reconcile(): DomainResult<Unit>
    suspend fun deliver(): DomainResult<Unit>
}
