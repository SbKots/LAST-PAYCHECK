package com.lastpaycheck.data.catalog

import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.Course
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.EconomicScenario
import com.lastpaycheck.domain.model.GameCatalog
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.InitialConditions
import com.lastpaycheck.domain.model.Job
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.Product
import com.lastpaycheck.domain.model.ProgressionEconomy
import com.lastpaycheck.domain.model.WorkBankEconomy
import com.lastpaycheck.domain.repository.CatalogRepository
import java.math.BigDecimal

class TrainingGameCatalogRepository(
    private val references: com.lastpaycheck.domain.repository.ReferenceDataRepository? = null
) : CatalogRepository {
    override suspend fun getVersion(): String = current.version

    override suspend fun get(version: String?): DomainResult<GameCatalog> {
        val result = if (version == null || version == current.version) {
            DomainResult.Success(current)
        } else if (version == economy.version) {
            DomainResult.Success(economy)
        } else if (version == catalog.version) {
            DomainResult.Success(catalog)
        } else {
            DomainResult.Failure(GameError.CatalogUnavailable)
        }

        val reference = (references?.get() as? DomainResult.Success)?.value?.inflation
        return if (result is DomainResult.Success && reference != null) {
            DomainResult.Success(
                result.value.copy(
                    scenarios = result.value.scenarios.map {
                        it.copy(
                            annualInflationPercent = reference.annualPercent,
                            year = reference.year,
                            inflationSource = "worldbank:FP.CPI.TOTL.ZG:published-copy"
                        )
                    }
                )
            )
        } else {
            result
        }
    }

    override suspend fun refresh(): DomainResult<GameCatalog> = get()

    private companion object {
        const val VERSION = "training-1"

        val catalog = GameCatalog(
            version = VERSION,
            source = CatalogSource.TRAINING,
            initial = InitialConditions(
                moneyMinor = 100_000,
                needs = Needs.of(100, 100, 100, 100),
                jobId = "warehouse-helper",
                dailyRentMinor = 10_000
            ),
            jobs = listOf(
                Job("warehouse-helper", "Помощник склада", 0, 10, 400, 100, 40, 2),
                Job("warehouse-picker", "Комплектовщик", 1, 10, 500, 120, 45, 3),
                Job("warehouse-senior", "Старший сортировщик", 2, 10, 600, 150, 50, 4)
            ),
            products = listOf(Product("meal", 5_000, 30, 10)),
            courses = listOf(Course("logistics", 25_000, 2, 100)),
            scenarios = listOf(
                EconomicScenario(
                    id = "training-rus",
                    version = VERSION,
                    country = "RUS",
                    year = 2026,
                    annualInflationPercent = BigDecimal.valueOf(5),
                    source = CatalogSource.TRAINING
                )
            )
        )
        val economy = ProgressionEconomy.catalog(catalog)
        val current = WorkBankEconomy.catalog(economy)
    }
}
