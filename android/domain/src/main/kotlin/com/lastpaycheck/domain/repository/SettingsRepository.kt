package com.lastpaycheck.domain.repository

import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSettings
import kotlinx.coroutines.flow.Flow

/**
 * Observable durable preferences shared by UI and background work. Failed reads/writes are typed
 * results; changing settings must not create or replace a game session.
 */
interface SettingsRepository {
    fun observe(): Flow<DomainResult<GameSettings>>
    suspend fun update(settings: GameSettings): DomainResult<GameSettings>
}
