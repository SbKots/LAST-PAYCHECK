package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.ProductQuote
import com.lastpaycheck.domain.model.checkedArithmetic
import com.lastpaycheck.domain.model.failure
import com.lastpaycheck.domain.model.flatMap
import com.lastpaycheck.domain.model.marketPrice
import com.lastpaycheck.domain.repository.CatalogRepository

/**
 * Returns a validated product quotation for the pinned session catalog without spending money.
 * The later purchase must submit the quoted minor-unit price and handle PriceChanged explicitly.
 */
class QuoteProductUseCase(
    private val catalog: CatalogRepository,
    private val coordinator: GameSessionCoordinator
) {

    suspend operator fun invoke(productId: String): DomainResult<ProductQuote> = checkedArithmetic {
        if (productId.isBlank()) return failure(GameError.InvalidInput("productId"))
        val session = coordinator.session.value ?: return failure(GameError.NoSession)
        catalog.validatedCatalog(session.catalogVersion).flatMap { current ->
            val product = current.products.find { it.id == productId }
                ?: return@flatMap failure(GameError.NotFound(productId))
            val unitPrice = session.marketPrice(product.basePriceMinor, legacyCategory = true)
            DomainResult.Success(ProductQuote(session.id, productId, unitPrice))
        }
    }
}
