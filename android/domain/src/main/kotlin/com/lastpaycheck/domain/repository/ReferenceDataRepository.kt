package com.lastpaycheck.domain.repository

import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ReferenceData

interface ReferenceDataRepository {
    suspend fun get(): DomainResult<ReferenceData>
    suspend fun refresh(): DomainResult<ReferenceData>
}
