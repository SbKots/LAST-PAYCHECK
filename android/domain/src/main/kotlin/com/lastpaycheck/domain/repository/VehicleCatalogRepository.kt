package com.lastpaycheck.domain.repository

import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.VehicleCatalog

/**
 * Vehicle/race catalog boundary. Prices are minor units; consumers validate catalog invariants before
 * submitting commands. Reading a catalog must not purchase a car or create an active race.
 */
interface VehicleCatalogRepository {
    suspend fun get(): DomainResult<VehicleCatalog>
    suspend fun refresh(): DomainResult<VehicleCatalog> = get()
}
