package com.lastpaycheck.domain.repository

import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.PromoCheck

data class PromoRedemption(
    val campaignId: String,
    val sessionId: String,
    val amountMinor: Long,
    val gameMillis: Long
)

interface PromoRepository {
    suspend fun verify(raw: String): PromoCheck
    suspend fun history(): DomainResult<List<PromoRedemption>>
}
