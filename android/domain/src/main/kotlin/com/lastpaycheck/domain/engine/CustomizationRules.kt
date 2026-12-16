package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.model.CustomizationAction
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.domain.model.StyleKind
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.failure
import com.lastpaycheck.domain.model.stylePrice

internal object CustomizationRules {
    fun handle(
        session: GameSession,
        action: CustomizationAction,
        ledger: Ledger
    ): DomainResult<GameTransition> {
        val id = when (action) {
            is CustomizationAction.Buy -> action.id
            is CustomizationAction.Equip -> action.id
            is CustomizationAction.Store -> action.id
        }
        val item = StyleCatalog.find(id) ?: return failure(GameError.NotFound(id))
        val style = session.customization
        var next = session
        when (action) {
            is CustomizationAction.Buy -> {
                StyleCatalog.buyError(session, item)?.let { return failure(it) }
                next = session.copy(
                    player = session.player.copy(
                        moneyMinor = session.player.moneyMinor - session.stylePrice(item)
                    ),
                    customization = style.copy(owned = style.owned + id)
                )
                val category = when {
                    item.kind == StyleKind.FURNITURE || item.kind.isFinish ->
                        TransactionCategory.FURNITURE
                    item.kind.isCar -> TransactionCategory.CAR_STYLE
                    else -> TransactionCategory.COSMETIC
                }
                ledger.record(next, category, -session.stylePrice(item))
            }
            is CustomizationAction.Equip -> {
                if (item.kind == StyleKind.GARAGE) {
                    return failure(
                        GameError.InvalidInput("automaticDecoration")
                    )
                }
                if (!StyleCatalog.owns(
                        style,
                        item
                    )
                ) {
                    return failure(GameError.InvalidInput("notOwned"))
                }
                if (item.kind == StyleKind.FURNITURE &&
                    action.position !in StyleCatalog.positions(id)
                ) {
                    return failure(GameError.InvalidInput("position"))
                }
                if (item.kind.isCar &&
                    session.vehicles.garage.none { it.definition.id == action.carId }
                ) {
                    return failure(GameError.InvalidInput("carRequired"))
                }
                next = session.copy(
                    customization = StyleCatalog.preview(style, item, action.position, action.carId)
                )
            }
            is CustomizationAction.Store -> {
                if (id !in style.owned || item.kind != StyleKind.FURNITURE) {
                    return failure(
                        GameError.InvalidInput("furniture")
                    )
                }
                next = session.copy(
                    customization = style.copy(layout = style.layout.filterValues { it != id })
                )
            }
        }
        return DomainResult.Success(GameTransition(next, ledger.transactions))
    }
}
