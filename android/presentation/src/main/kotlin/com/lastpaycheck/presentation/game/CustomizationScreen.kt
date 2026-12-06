package com.lastpaycheck.presentation.game

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.Achievements
import com.lastpaycheck.domain.model.CustomizationAction
import com.lastpaycheck.domain.model.CustomizationState
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.domain.model.StyleKind
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption

@Composable internal fun ApartmentPreview(style: CustomizationState) {
    Box(Modifier.fillMaxWidth().aspectRatio(354f / 202)) {
        ApartmentArtwork(aspectRatio = 354f / 202)
        ApartmentOverlay(style, Modifier.matchParentSize())
    }
}

@Composable
internal fun CustomizationScreen(session: GameSession, game: MainViewModel, back: () -> Unit) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val busy by game.sectionBusy.collectAsStateWithLifecycle()
    var carId by rememberSaveable(session.id) { mutableStateOf(session.vehicles.activeVehicleId) }
    val sections =
        listOf(
            R.string.style_furniture,
            R.string.style_character,
            R.string.style_vehicle,
            R.string.style_collection
        )
    val items = StyleCatalog.items.filter { item ->
        when (section) {
            0 -> item.kind == StyleKind.FURNITURE
            1 -> item.kind.isCharacter
            2 -> item.kind.isCar
            else -> true
        }
    }
    var selected by rememberSaveable(section) { mutableStateOf(items.first().id) }
    val item = items.find { it.id == selected } ?: items.first()
    var position by rememberSaveable(selected) {
        mutableIntStateOf(
            session.customization.layout.entries.find { it.value == selected }?.key
                ?: StyleCatalog.positions(selected).firstOrNull() ?: 0
        )
    }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val preview = StyleCatalog.preview(session.customization, item, position, carId)
    fun action(value: CustomizationAction) = game.expansion(ExpansionAction.Customize(value))
    SectionPage(
        stringResource(R.string.style_title),
        gameTime(session.clock),
        session,
        back,
        footer = { StyleTabs(section, sections) { section = it } },
        screenTag = "screen.customization"
    ) {
        GamePauseNotice(session, game::togglePause, busy)
        LpCaption(stringResource(R.string.style_clock_frozen))
        if (section == 3) {
            LpBody(
                stringResource(
                    R.string.style_collection_progress,
                    session.customization.owned.size,
                    StyleCatalog.items.size
                )
            )
            SectionCard(stringResource(R.string.style_vehicle)) {
                LpBody(stringResource(R.string.style_owned_cars, session.vehicles.garage.size))
                session.vehicles.garage.forEach { car ->
                    LpBody(vehicleName(car.definition.id))
                    VehicleArtwork(
                        car.definition.id,
                        garage = true,
                        customization = session.customization
                    )
                }
            }
            SectionCard(stringResource(R.string.exp_achievements)) {
                Achievements.all.forEach { achievement ->
                    LpCaption(
                        goalName(achievement.id) + " · " + stringResource(
                            if (achievement.id in session.expansion.achievements) {
                                R.string.style_owned
                            } else {
                                R.string.style_locked
                            }
                        )
                    )
                }
            }
            items.forEach { ownedItem ->
                SectionCard(styleName(ownedItem.id)) {
                    LpCaption(
                        stringResource(
                            if (ownedItem.id in session.customization.owned) {
                                R.string.style_owned
                            } else {
                                R.string.style_locked
                            }
                        )
                    )
                    if (ownedItem.kind == StyleKind.FURNITURE) FurnitureArtwork(ownedItem)
                }
            }
        } else {
            if (section == 2) {
                if (session.vehicles.garage.isEmpty()) {
                    LpBody(
                        stringResource(R.string.style_car_required)
                    )
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    session.vehicles.garage.forEach { car ->
                        LpButton(vehicleName(car.definition.id), {
                            carId = car.definition.id
                        }, Modifier.testTag("style.car.${car.definition.id}"))
                    }
                }
            }
            SectionCard(
                stringResource(R.string.style_preview),
                Modifier.testTag("style.preview.panel")
            ) {
                when (section) {
                    0 -> ApartmentPreview(preview)
                    1 -> CharacterArtwork(preview)
                    else -> VehicleArtwork(carId.orEmpty(), garage = true, customization = preview)
                }
                LpBody(styleName(item.id))
                LpCaption(stringResource(R.string.style_preview_note))
                if (item.id == "bed_comfort") LpCaption(stringResource(R.string.style_bed_bonus))
                if (item.id == "desk_study") LpCaption(stringResource(R.string.style_desk_bonus))
                if (section == 0) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StyleCatalog.positions(item.id).sorted().forEach { slot ->
                            LpButton(
                                stringResource(R.string.style_position, slot + 1),
                                { position = slot },
                                Modifier.weight(1f).testTag("style.slot.$slot")
                                    .semantics { this.selected = slot == position },
                                if (slot == position) {
                                    LpButtonStyle.Primary
                                } else {
                                    LpButtonStyle.Secondary
                                }
                            )
                        }
                    }
                }
                val owned = item.id in session.customization.owned
                if (!owned) {
                    LpCaption(gameMoney(item.priceMinor))
                    if (!StyleCatalog.unlocked(
                            session,
                            item
                        )
                    ) {
                        LpCaption(stringResource(R.string.style_unlock_hint))
                    }
                    LpButton(
                        stringResource(
                            if (item.priceMinor == 0L) {
                                R.string.style_get_free
                            } else {
                                R.string.style_buy
                            }
                        ),
                        {
                            confirming = true
                        },
                        Modifier.fillMaxWidth().testTag("style.buy.${item.id}"),
                        enabled = !busy && !session.clock.isPaused &&
                            StyleCatalog.buyError(session, item) == null
                    )
                } else {
                    LpCaption(stringResource(R.string.style_owned))
                    LpButton(
                        stringResource(R.string.style_apply),
                        {
                            action(CustomizationAction.Equip(item.id, position, carId))
                        },
                        Modifier.fillMaxWidth().testTag("style.equip.${item.id}"),
                        enabled = !busy && !session.clock.isPaused &&
                            (section != 2 || carId != null)
                    )
                    if (section == 0 && item.id in session.customization.layout.values) {
                        LpButton(
                            stringResource(R.string.style_store),
                            { action(CustomizationAction.Store(item.id)) },
                            Modifier.fillMaxWidth(),
                            LpButtonStyle.Secondary,
                            !busy && !session.clock.isPaused
                        )
                    }
                }
            }
            items.forEach { candidate ->
                SectionCard(styleName(candidate.id)) {
                    if (candidate.kind == StyleKind.FURNITURE) FurnitureArtwork(candidate)
                    LpCaption(
                        stringResource(
                            if (candidate.id in session.customization.owned) {
                                R.string.style_owned
                            } else {
                                R.string.style_available
                            }
                        )
                    )
                    LpButton(
                        stringResource(R.string.style_preview),
                        { selected = candidate.id },
                        Modifier.fillMaxWidth().testTag("style.item.${candidate.id}"),
                        LpButtonStyle.Secondary
                    )
                }
            }
        }
    }
    if (confirming) {
        GameConfirmation(
            styleName(item.id),
            gameMoney(item.priceMinor),
            stringResource(R.string.style_buy),
            { confirming = false },
            {
                confirming = false
                action(CustomizationAction.Buy(item.id))
            }
        )
    }
}

@Composable
private fun StyleTabs(selected: Int, titles: List<Int>, select: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        titles.forEachIndexed { index, title ->
            LpButton(
                stringResource(title),
                { select(index) },
                Modifier.testTag("style.tab.$index"),
                if (index == selected) LpButtonStyle.Primary else LpButtonStyle.Secondary
            )
        }
    }
}
