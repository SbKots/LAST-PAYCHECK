package com.lastpaycheck.presentation.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.CargoFlows
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.ShelfItem
import com.lastpaycheck.domain.model.WorkAction
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.theme.LpSpacing

@Composable
internal fun PickingShiftScreen(
    session: GameSession,
    shift: WorkShift,
    busy: Boolean,
    effect: com.lastpaycheck.domain.model.GameEffect?,
    game: MainViewModel,
    onBack: () -> Unit
) {
    var finishing by rememberSaveable(shift.id) { mutableStateOf(false) }
    val order = checkNotNull(shift.work.picking)
    val enabled = !busy && !session.clock.isPaused
    SectionPage(
        stringResource(R.string.work_orders),
        gameTime(session.clock),
        session,
        onBack,
        screenTag = "screen.picking",
        footer = {
            LpButton(
                stringResource(R.string.picking_confirm),
                { game.workAction(session.id, shift.id, WorkAction.ConfirmOrder(order.id)) },
                Modifier.fillMaxWidth().testTag("work.order.confirm"),
                enabled = enabled
            )
        }
    ) {
        GamePauseNotice(session, game::togglePause, busy)
        SectionCard(stringResource(R.string.picking_order)) {
            LpCaption(
                stringResource(
                    R.string.picking_shift_left,
                    (shift.remainingGameMillis / (shift.job.durationHours * 40_000L)).toInt()
                )
            )
            if (effect is com.lastpaycheck.domain.model.GameEffect.Placement) {
                LpCaption(
                    stringResource(
                        if (effect.correct) R.string.picking_ok else R.string.picking_wrong
                    )
                )
            }
            LpCaption(stringResource(R.string.picking_hint))
            LpCaption(
                stringResource(
                    R.string.picking_deadline,
                    (
                        (order.deadline - session.clock.gameMillis).coerceAtLeast(0) /
                            (shift.job.durationHours * 40_000L)
                        ).toInt()
                )
            )
            order.required.forEach { (item, quantity) ->
                LpBody(
                    stringResource(
                        R.string.picking_quantity,
                        stringResource(shelfLabel(item)),
                        order.basket[item] ?: 0,
                        quantity
                    )
                )
            }
        }
        SectionCard(stringResource(R.string.picking_shelves)) {
            ShelfItem.entries.forEach { item ->
                LpBody(stringResource(shelfLabel(item)))
                Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.sm)) {
                    LpButton(
                        "− " + stringResource(shelfLabel(item)),
                        {
                            game.workAction(
                                session.id,
                                shift.id,
                                WorkAction.Pick(order.id, item, -1)
                            )
                        },
                        Modifier.weight(1f).testTag("work.pick.minus.${item.name}"),
                        LpButtonStyle.Secondary,
                        enabled && (order.basket[item] ?: 0) > 0
                    )
                    LpBody((order.basket[item] ?: 0).toString())
                    LpButton(
                        "+ " + stringResource(shelfLabel(item)),
                        {
                            game.workAction(
                                session.id,
                                shift.id,
                                WorkAction.Pick(order.id, item, 1)
                            )
                        },
                        Modifier.weight(1f).testTag("work.pick.plus.${item.name}"),
                        enabled = enabled && (order.basket[item] ?: 0) < 5
                    )
                }
            }
        }
        SectionCard(stringResource(R.string.work_records)) {
            LpBody(
                stringResource(R.string.picking_completed, shift.work.completedOrders, shift.errors)
            )
            LpCaption(stringResource(R.string.work_speed_hint))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.sm)) {
            LpButton(
                stringResource(
                    if (session.clock.isPaused) R.string.game_unpause else R.string.game_pause
                ),
                game::togglePause,
                Modifier.weight(1f),
                LpButtonStyle.Secondary,
                !busy
            )
            LpButton(
                stringResource(R.string.game_finish_shift),
                { finishing = true },
                Modifier.weight(1f),
                LpButtonStyle.Secondary,
                enabled
            )
        }
    }
    if (finishing && enabled) {
        GameConfirmation(
            title = stringResource(R.string.game_finish_shift),
            message = stringResource(R.string.game_finish_shift_confirm),
            action = stringResource(R.string.game_finish_shift),
            onDismiss = { finishing = false },
            onConfirm = {
                finishing = false
                game.finishShift(session.id)
            }
        )
    }
}

@Composable
internal fun CargoFlowPanel(
    session: GameSession,
    shift: WorkShift,
    flows: CargoFlows,
    enabled: Boolean,
    game: MainViewModel
) {
    LpCaption(stringResource(R.string.flow_hint))
    flows.lanes.forEachIndexed { index, lane ->
        SectionCard(stringResource(R.string.flow_title, index + 1, lane.size)) {
            lane.forEach { box ->
                LpBody(
                    (if (box.id in flows.priority) "★ " else "• ") +
                        stringResource(
                            when (box.category) {
                                BoxCategory.FOOD -> R.string.sorting_food
                                BoxCategory.FRAGILE -> R.string.sorting_fragile
                                BoxCategory.GENERAL -> R.string.sorting_general
                            }
                        )
                )
            }
            LpButton(
                stringResource(
                    if (flows.selected == index) R.string.flow_selected else R.string.flow_select
                ),
                { game.workAction(session.id, shift.id, WorkAction.SelectFlow(index)) },
                Modifier.fillMaxWidth().testTag("work.flow.select.$index"),
                if (flows.selected == index) LpButtonStyle.Primary else LpButtonStyle.Secondary,
                enabled && lane.isNotEmpty()
            )
            LpButton(
                stringResource(
                    if (flows.paused == index) R.string.flow_paused else R.string.flow_pause
                ),
                { game.workAction(session.id, shift.id, WorkAction.PauseFlow(index)) },
                Modifier.fillMaxWidth().testTag("work.flow.pause.$index"),
                LpButtonStyle.Secondary,
                enabled && flows.paused == null && session.clock.gameMillis >= flows.pauseReadyAt
            )
        }
    }
    LpCaption(
        stringResource(
            R.string.flow_total,
            flows.lanes.sumOf {
                it.size
            },
            shift.work.overflow
        )
    )
}

private fun shelfLabel(item: ShelfItem) = when (item) {
    ShelfItem.BOLTS -> R.string.picking_bolts
    ShelfItem.GLOVES -> R.string.picking_gloves
    ShelfItem.TAPE -> R.string.picking_tape
}
