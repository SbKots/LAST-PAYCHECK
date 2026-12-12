package com.lastpaycheck.presentation.game

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.CustomizationAction
import com.lastpaycheck.domain.model.CustomizationState
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.domain.model.StyleItem
import com.lastpaycheck.domain.model.StyleKind
import com.lastpaycheck.domain.model.stylePrice
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.AdaptiveActionRow
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption

@Composable
internal fun ApartmentPreview(style: CustomizationState, mode: ApartmentMode = ApartmentMode.HOME) {
    Box(Modifier.fillMaxWidth().aspectRatio(354f / 202)) {
        ApartmentOverlay(style, Modifier.matchParentSize(), mode)
    }
}

@Composable
internal fun CustomizationScreen(session: GameSession, game: MainViewModel, back: () -> Unit) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var category by rememberSaveable(section) { mutableStateOf("") }
    val busy by game.sectionBusy.collectAsStateWithLifecycle()
    var carId by rememberSaveable(session.id) { mutableStateOf(session.vehicles.activeVehicleId) }
    val sections = listOf(
        R.string.style_furniture,
        R.string.style_character,
        R.string.style_vehicle,
        R.string.style_collection
    )
    val allItems = StyleCatalog.items.filter {
        when (section) {
            0 -> it.kind == StyleKind.FURNITURE || it.kind.isFinish
            1 -> it.kind.isCharacter
            2 -> it.kind.isCar
            else -> true
        }
    }
    val categories = allItems.map(::itemCategory).distinct()
    val activeCategory = category.takeIf { it in categories } ?: categories.first()
    val items = allItems.filter { itemCategory(it) == activeCategory }
    var selected by rememberSaveable(section, activeCategory) { mutableStateOf(items.first().id) }
    val item = items.find { it.id == selected } ?: items.first()
    val listState = rememberLazyListState()
    LaunchedEffect(section, activeCategory, selected) {
        listState.animateScrollToItem(items.indexOfFirst { it.id == selected }.coerceAtLeast(0))
    }
    var position by rememberSaveable(selected) {
        mutableIntStateOf(
            session.customization.layout.entries.find { it.value == selected }?.key
                ?: StyleCatalog.positions(selected).firstOrNull() ?: 0
        )
    }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val preview = StyleCatalog.preview(session.customization, item, position, carId)
    fun action(value: CustomizationAction) = game.expansion(ExpansionAction.Customize(value))
    val owned = StyleCatalog.owns(session.customization, item)
    val installed = when {
        item.kind.isFinish -> session.customization.finishes[item.kind.name] == item.id
        item.kind == StyleKind.FURNITURE -> session.customization.layout[position] == item.id
        item.kind.isCharacter -> session.customization.character[item.kind.name] == item.id
        else -> (
            session.customization.cars[carId]?.get(item.kind.name)
                ?: StyleCatalog.factoryPart(item.kind)
            ) == item.id
    }
    if (section == 3) {
        SectionPage(
            stringResource(R.string.style_collection),
            "",
            session,
            back,
            footer = { StyleTabs(section, sections) { section = it } },
            screenTag = "screen.customization"
        ) {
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
            allItems.forEach { candidate ->
                SectionCard(styleName(candidate.id)) {
                    LpCaption(
                        stringResource(
                            if (StyleCatalog.owns(session.customization, candidate)) {
                                R.string.style_owned
                            } else {
                                R.string.style_locked
                            }
                        )
                    )
                    if (candidate.kind == StyleKind.FURNITURE) FurnitureArtwork(candidate)
                }
            }
        }
        return
    }
    EditorLayout(
        stringResource(R.string.style_title),
        "screen.customization",
        preview = {
            Box(Modifier.fillMaxWidth().testTag("style.preview.panel")) {
                when (section) {
                    0 -> ApartmentPreview(preview, ApartmentMode.EDIT)
                    1 -> CharacterArtwork(preview)
                    else -> VehicleArtwork(carId.orEmpty(), garage = true, customization = preview)
                }
            }
        },
        footer = {
            StyleTabs(section, sections) { section = it }
            AdaptiveActionRow(
                listOf(stringResource(R.string.game_back), stringResource(R.string.style_equipped))
            ) { actionModifier ->
                LpButton(
                    stringResource(R.string.game_back),
                    back,
                    actionModifier,
                    LpButtonStyle.Secondary
                )
                LpButton(
                    stringResource(
                        when {
                            !owned -> R.string.style_buy
                            installed -> R.string.style_equipped
                            else -> R.string.style_apply
                        }
                    ),
                    {
                        if (!owned) {
                            confirming = true
                        } else {
                            action(
                                CustomizationAction.Equip(item.id, position, carId)
                            )
                        }
                    },
                    actionModifier.testTag(
                        if (!owned) "style.buy.${item.id}" else "style.equip.${item.id}"
                    ),
                    enabled = !busy && !session.clock.isPaused && !installed &&
                        (
                            if (owned) {
                                section != 2 || carId != null
                            } else {
                                StyleCatalog.buyError(session, item) == null
                            }
                            )
                )
            }
        }
    ) {
        GamePauseNotice(session, game::togglePause, busy)
        LpCaption(styleName(item.id))
        LpCaption(stringResource(R.string.style_preview_note))
        LpCaption(stringResource(R.string.style_clock_frozen))
        if (item.kind == StyleKind.FURNITURE) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StyleCatalog.positions(item.id).sorted().forEach { slot ->
                    LpButton(
                        stringResource(R.string.style_position, slot + 1),
                        { position = slot },
                        Modifier.testTag("style.slot.$slot")
                            .semantics { this.selected = slot == position },
                        if (slot == position) LpButtonStyle.Primary else LpButtonStyle.Secondary
                    )
                }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { value ->
                LpButton(
                    categoryTitle(value),
                    { category = value },
                    Modifier.testTag(
                        "style.category.$value"
                    ).semantics { this.selected = value == activeCategory },
                    if (value == activeCategory) LpButtonStyle.Primary else LpButtonStyle.Secondary
                )
            }
        }
        if (section == 2) {
            if (session.vehicles.garage.isEmpty()) {
                LpBody(
                    stringResource(R.string.style_car_required)
                )
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                session.vehicles.garage.forEach { car ->
                    LpButton(
                        vehicleName(car.definition.id),
                        { carId = car.definition.id },
                        Modifier.testTag("style.car.${car.definition.id}")
                            .semantics { this.selected = carId == car.definition.id },
                        if (carId == car.definition.id) {
                            LpButtonStyle.Primary
                        } else {
                            LpButtonStyle.Secondary
                        }
                    )
                }
            }
        }
        LazyRow(
            Modifier.testTag("style.items"),
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items.size, key = { items[it].id }) { index ->
                val candidate = items[index]
                Column(Modifier.width(200.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))) {
                    val thumbnail = StyleCatalog.preview(
                        session.customization,
                        candidate,
                        StyleCatalog.positions(candidate.id).firstOrNull() ?: 0,
                        carId
                    )
                    when (section) {
                        0 -> if (candidate.kind.isFinish) {
                            ApartmentPreview(
                                thumbnail
                            )
                        } else {
                            FurnitureArtwork(candidate)
                        }
                        1 -> CharacterArtwork(thumbnail, Modifier.height(100.dp))
                        else -> VehicleArtwork(carId.orEmpty(), customization = thumbnail)
                    }
                    val description = styleName(candidate.id)
                    LpCaption(description)
                    LpCaption(gameMoney(session.stylePrice(candidate)))
                    LpCaption(
                        stringResource(
                            if (StyleCatalog.owns(session.customization, candidate)) {
                                R.string.style_owned
                            } else {
                                R.string.style_available
                            }
                        )
                    )
                    LpButton(
                        stringResource(
                            if (selected == candidate.id) {
                                R.string.style_selected
                            } else {
                                R.string.style_preview
                            }
                        ),
                        { selected = candidate.id },
                        Modifier.testTag("style.item.${candidate.id}")
                            .semantics {
                                this.selected = selected == candidate.id
                                contentDescription = description
                            },
                        LpButtonStyle.Secondary
                    )
                }
            }
        }
        if (section == 0) {
            if (owned && item.id in session.customization.layout.values) {
                LpButton(
                    stringResource(R.string.style_store),
                    { action(CustomizationAction.Store(item.id)) },
                    enabled = !busy && !session.clock.isPaused
                )
            }
        }
        LpCaption(
            stringResource(
                when {
                    installed -> R.string.style_equipped
                    owned -> R.string.style_owned
                    else -> R.string.style_preview_note
                }
            )
        )
        if (item.id == "bed_comfort") LpCaption(stringResource(R.string.style_bed_bonus))
        if (item.id == "desk_study") LpCaption(stringResource(R.string.style_desk_bonus))
    }
    if (confirming) {
        GameConfirmation(
            styleName(item.id),
            gameMoney(session.stylePrice(item)),
            stringResource(R.string.style_buy),
            { confirming = false },
            {
                confirming = false
                action(CustomizationAction.Buy(item.id))
            }
        )
    }
}

private fun itemCategory(item: StyleItem): String = when {
    item.kind != StyleKind.FURNITURE -> item.kind.name
    item.id in setOf("computer", "television") -> "electronics"
    item.id == "lamp" -> "lighting"
    item.id in setOf("plant", "poster", "rug", "decor") -> "decor"
    else -> "furniture"
}

@Composable private fun categoryTitle(category: String): String = when (category) {
    "electronics" -> stringResource(R.string.style_electronics)
    "lighting" -> stringResource(R.string.style_lighting)
    "decor" -> stringResource(R.string.style_decor_category)
    "furniture" -> stringResource(R.string.style_furniture)
    else -> if (StyleKind.valueOf(category).isCharacter) {
        styleCategory(StyleKind.valueOf(category))
    } else {
        stringResource(
            when (StyleKind.valueOf(category)) {
                StyleKind.WALL -> R.string.style_wall_category
                StyleKind.FLOOR -> R.string.style_floor_category
                StyleKind.PAINT -> R.string.style_color_category
                StyleKind.FRONT_BUMPER -> R.string.style_front_category
                StyleKind.REAR_BUMPER -> R.string.style_rear_category
                StyleKind.WHEELS -> R.string.style_wheels_category
                StyleKind.SPOILER -> R.string.style_spoiler_category
                else -> R.string.style_decor_category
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
