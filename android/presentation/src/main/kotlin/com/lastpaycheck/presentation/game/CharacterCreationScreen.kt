package com.lastpaycheck.presentation.game

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lastpaycheck.domain.model.CharacterCreation
import com.lastpaycheck.domain.model.CustomizationState
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.domain.model.StyleKind
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.components.LpTextField

@Composable
internal fun CharacterCreationScreen(
    creating: Boolean,
    confirm: (CharacterCreation) -> Unit,
    back: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var age by rememberSaveable { mutableStateOf("25") }
    var appearance by rememberSaveable { mutableStateOf(HashMap(CustomizationState().character)) }
    var category by rememberSaveable { mutableStateOf(StyleKind.HAIR.name) }
    val character = CharacterCreation(name, age.toIntOrNull() ?: 0, appearance)
    val preview = character.customization()
    val options = StyleCatalog.items.filter { it.kind.name == category && it.priceMinor == 0L }
    val listState = rememberLazyListState()
    val cardWidth = 180.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    LaunchedEffect(category, appearance[category]) {
        listState.animateScrollToItem(
            options.indexOfFirst {
                it.id == appearance[category]
            }.coerceAtLeast(0)
        )
    }
    EditorLayout(
        stringResource(R.string.character_create),
        "screen.character_creation",
        preview = { CharacterArtwork(preview) },
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LpButton(
                    stringResource(R.string.game_back),
                    back,
                    Modifier.weight(1f),
                    LpButtonStyle.Secondary,
                    !creating
                )
                LpButton(
                    stringResource(R.string.character_confirm),
                    { confirm(character) },
                    Modifier.weight(1f).testTag("character.confirm"),
                    enabled = !creating && character.isValid()
                )
            }
        }
    ) {
        LpTextField(
            name,
            { name = it },
            stringResource(R.string.progress_character_name),
            Modifier.fillMaxWidth().testTag("character.name")
        )
        LpTextField(
            age,
            { age = it.filter(Char::isDigit).take(2) },
            stringResource(R.string.character_age),
            Modifier.fillMaxWidth().testTag("character.age"),
            supportingText = stringResource(R.string.character_age_hint),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StyleKind.entries.filter { it.isCharacter }.forEach { kind ->
                LpButton(
                    styleCategory(kind),
                    { category = kind.name },
                    Modifier.testTag(
                        "character.category.${kind.name}"
                    ).semantics { selected = category == kind.name },
                    if (category == kind.name) LpButtonStyle.Primary else LpButtonStyle.Secondary
                )
            }
        }
        LazyRow(
            Modifier.testTag("character.items"),
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                StyleCatalog.items.filter {
                    it.kind.name == category && it.priceMinor == 0L
                },
                key = { it.id }
            ) { item ->
                Column(Modifier.width(cardWidth)) {
                    CharacterArtwork(
                        StyleCatalog.preview(preview, item, 0, null),
                        Modifier.height(100.dp)
                    )
                    LpCaption(styleName(item.id))
                    val chosen = appearance[category] == item.id
                    val description = styleName(item.id)
                    LpButton(
                        stringResource(
                            if (chosen) R.string.character_selected else R.string.polish_try_on
                        ),
                        { appearance = HashMap(appearance + (category to item.id)) },
                        Modifier.fillMaxWidth().testTag(
                            "character.item.${item.id}"
                        ).semantics {
                            selected = chosen
                            contentDescription = description
                        },
                        if (chosen) LpButtonStyle.Primary else LpButtonStyle.Secondary
                    )
                }
            }
        }
        LpCaption(stringResource(R.string.character_draft_hint))
    }
}

@Composable
internal fun styleCategory(kind: StyleKind): String = stringResource(
    when (kind) {
        StyleKind.FACE -> R.string.character_face
        StyleKind.SKIN -> R.string.character_skin
        StyleKind.HAIR -> R.string.character_hair
        StyleKind.HAIR_COLOR -> R.string.character_hair_color
        StyleKind.CLOTHES -> R.string.character_clothes
        StyleKind.SHOES -> R.string.character_shoes
        StyleKind.HAT -> R.string.character_hat
        StyleKind.ACCESSORY -> R.string.character_accessory
        else -> R.string.style_vehicle
    }
)
