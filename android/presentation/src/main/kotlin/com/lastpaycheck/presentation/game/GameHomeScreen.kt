package com.lastpaycheck.presentation.game

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lastpaycheck.domain.model.ActivityRequest
import com.lastpaycheck.domain.model.GameClock
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.SessionStatus
import com.lastpaycheck.domain.model.TimedActivity
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.AdaptiveActionRow
import com.lastpaycheck.presentation.ui.components.AdaptiveColumn
import com.lastpaycheck.presentation.ui.components.FailurePanel
import com.lastpaycheck.presentation.ui.components.GameWindow
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.components.LpCard
import com.lastpaycheck.presentation.ui.components.LpHeading
import com.lastpaycheck.presentation.ui.components.LpHeadingLevel
import com.lastpaycheck.presentation.ui.components.gameNavigationUsesRail
import com.lastpaycheck.presentation.ui.components.gameWindow
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import com.lastpaycheck.presentation.ui.theme.LpSpacing
import java.math.BigDecimal
import java.text.NumberFormat
import kotlin.math.roundToInt

@Composable
internal fun GameHomeScreen(
    state: MainUiState,
    onAction: (ActivityRequest) -> Unit,
    onPuzzle: () -> Unit,
    onPause: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onCity: (() -> Unit)?,
    onTraining: () -> Unit,
    onFridge: () -> Unit,
    onSettings: () -> Unit
) {
    val scrollingHeader = LocalConfiguration.current.screenHeightDp < 360
    Surface(
        Modifier.fillMaxSize().testTag("screen.home"),
        color = LastPaycheckTheme.colors.background
    ) {
        Column(Modifier.safeDrawingPadding()) {
            val session = when (state) {
                is MainUiState.Content -> state.session
                is MainUiState.Error -> state.session
                else -> null
            }
            session?.takeUnless { scrollingHeader }?.let {
                GameStatusHeader(it) { HomeMenu(it, onPause, onSave, onBack, onSettings) }
            }
            AdaptiveColumn(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .verticalScroll(rememberScrollState()).padding(LpSpacing.base),
                spacing = if (gameWindow() == GameWindow.Compact) LpSpacing.sm else LpSpacing.base
            ) {
                if (scrollingHeader) {
                    session?.let {
                        GameStatusHeader(it) { HomeMenu(it, onPause, onSave, onBack, onSettings) }
                    }
                }
                session?.let { GamePauseNotice(it, onPause) }
                when (state) {
                    MainUiState.Loading -> GameLoading()
                    MainUiState.Empty -> LpBody(stringResource(R.string.game_no_save))
                    is MainUiState.Content -> HomeContent(
                        state.session,
                        onAction,
                        onPuzzle,
                        onCity,
                        onTraining,
                        onFridge
                    )
                    is MainUiState.Error -> {
                        state.session?.let { NeedsPanel(it.player.needs, compact = true) }
                        GameErrorPanel(state.reason, onRetry)
                    }
                }
                if (state !is MainUiState.Content) GameBackButton(onBack)
            }
        }
    }
}

@Composable
internal fun HomeSections(
    onWork: (() -> Unit)?,
    onShop: (() -> Unit)?,
    onHome: () -> Unit,
    onFinance: () -> Unit,
    onHero: () -> Unit,
    selected: Int
) {
    val rail = gameNavigationUsesRail()
    val labels = listOf(
        R.string.game_home_section,
        R.string.game_work_section,
        R.string.game_shop_section,
        R.string.game_finance_section,
        R.string.game_character_section
    )
    val icons = listOf(
        R.drawable.game_ic_home,
        R.drawable.game_ic_work,
        R.drawable.game_ic_shop,
        R.drawable.game_ic_finance,
        R.drawable.game_ic_hero
    )
    val actions = listOf(onHome, onWork, onShop, onFinance, onHero)
    Surface(color = LastPaycheckTheme.colors.surface) {
        if (rail) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(LpSpacing.sm)
            ) {
                labels.forEachIndexed { index, label ->
                    SectionLink(
                        label,
                        icons[index],
                        Modifier.fillMaxWidth(),
                        actions[index],
                        selected == label
                    )
                }
            }
        } else if (LocalDensity.current.fontScale >= 1.5f) {
            Column(Modifier.fillMaxWidth().testTag("navigation.largeText")) {
                labels.indices.chunked(3).forEach { group ->
                    Row(Modifier.fillMaxWidth()) {
                        group.forEach { index ->
                            SectionLink(
                                labels[index],
                                icons[index],
                                Modifier.weight(1f),
                                actions[index],
                                selected == labels[index]
                            )
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { index, label ->
                    SectionLink(
                        label,
                        icons[index],
                        Modifier.weight(1f),
                        actions[index],
                        selected == label
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLink(
    label: Int,
    icon: Int,
    modifier: Modifier,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false
) {
    val colors = LastPaycheckTheme.colors
    val tint = if (selected) colors.primary else colors.textSecondary
    val click = if (onClick == null) {
        Modifier
    } else {
        Modifier.clickable(
            role = Role.Button,
            onClick = onClick
        )
    }
    val title = stringResource(label)
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val textWidth = measurer.measure(
        AnnotatedString(title),
        labelStyle,
        softWrap = false
    ).size.width
    BoxWithConstraints(modifier) {
        val showLabel = !gameNavigationUsesRail() &&
            with(LocalDensity.current) { textWidth.toDp() } <= maxWidth - 8.dp
        Column(
            Modifier.fillMaxWidth().then(click).testTag("tab.$label").heightIn(min = 72.dp)
                .semantics(mergeDescendants = true) {
                    this.selected = selected
                    contentDescription = title
                }
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(LpSpacing.sm)
        ) {
            Box(
                Modifier.fillMaxWidth(
                    0.7f
                ).height(2.dp).background(if (selected) tint else Color.Transparent)
            )
            GameIcon(icon, tint)
            if (showLabel) {
                Text(
                    title,
                    color = tint,
                    style = labelStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

@Composable
private fun HomeContent(
    session: GameSession,
    onAction: (ActivityRequest) -> Unit,
    onPuzzle: () -> Unit,
    onCity: (() -> Unit)?,
    onTraining: () -> Unit,
    onFridge: () -> Unit
) {
    var confirmation by rememberSaveable { mutableStateOf(false) }
    var sleeping by rememberSaveable { mutableStateOf(false) }
    LpCaption(
        stringResource(
            R.string.exp_home,
            session.expansion.count("boxes"),
            session.expansion.claimedQuests.size
        )
    )
    NeedsPanel(session.player.needs, compact = true)
    Box(
        Modifier.padding(top = LpSpacing.base, bottom = LpSpacing.md)
            .background(Color(0xFF435D58))
    ) {
        androidx.compose.foundation.layout.Spacer(Modifier.fillMaxWidth().aspectRatio(354f / 202))
        ApartmentOverlay(
            session.customization,
            Modifier.matchParentSize(),
            when (session.activeActivity) {
                is TimedActivity.Sleep -> ApartmentMode.SLEEP
                is TimedActivity.Rest -> ApartmentMode.REST
                else -> ApartmentMode.HOME
            }
        )
        Surface(
            Modifier.padding(LpSpacing.md),
            shape = MaterialTheme.shapes.small,
            color = LastPaycheckTheme.colors.surfaceAlt
        ) {
            LpCaption(
                stringResource(R.string.game_at_home),
                Modifier.padding(horizontal = LpSpacing.md, vertical = LpSpacing.xs),
                LastPaycheckTheme.colors.textPrimary
            )
        }
    }
    LpButton(
        stringResource(R.string.puzzle_title),
        onPuzzle,
        Modifier.fillMaxWidth().testTag("home.puzzle")
    )
    val activity = session.activeActivity
    val canAct = session.status == SessionStatus.ACTIVE && !session.clock.isPaused
    val ready = canAct && activity == null
    AdaptiveActionRow(
        listOf(stringResource(R.string.game_training_action), stringResource(R.string.game_rest)),
        true
    ) { actionModifier ->
        HomeAction(
            R.string.game_training_action,
            R.drawable.game_ic_study,
            actionModifier,
            onClick = onTraining
        )
        HomeAction(R.string.game_rest, R.drawable.game_ic_mood, actionModifier, ready) {
            sleeping = false
            confirmation = true
        }
    }
    LpCaption(
        stringResource(R.string.game_home_description),
        Modifier.padding(vertical = LpSpacing.md)
    )
    val food = session.inventory.quantities.keys.firstOrNull()
    AdaptiveActionRow(
        listOf(stringResource(R.string.game_fridge), stringResource(R.string.game_sleep)),
        true
    ) { actionModifier ->
        HomeAction(
            R.string.game_fridge,
            R.drawable.game_ic_food,
            actionModifier,
            onClick = onFridge
        )
        HomeAction(R.string.game_sleep, R.drawable.game_ic_sleep, actionModifier, ready) {
            sleeping = true
            confirmation = true
        }
    }
    CityAction(onCity)
    val activityLabel = when {
        session.status == SessionStatus.FINISHED -> R.string.game_finished
        activity is TimedActivity.Rest -> R.string.game_resting
        activity is TimedActivity.Sleep -> R.string.game_sleeping
        activity is TimedActivity.Food -> R.string.game_eating
        activity is com.lastpaycheck.domain.model.WorkShift -> R.string.responsive_work_active
        activity is TimedActivity.Course -> R.string.responsive_course_active
        activity is TimedActivity.Puzzle -> R.string.puzzle_title
        else -> null
    }
    activityLabel?.let { LpBody(stringResource(it)) }
    if (food != null) {
        LpCaption(stringResource(R.string.game_in_stock, session.inventory.quantity(food)))
    }
    if (confirmation) {
        GameConfirmation(
            stringResource(if (sleeping) R.string.game_sleep else R.string.game_rest),
            stringResource(
                if (sleeping) R.string.progress_sleep_details else R.string.progress_rest_details
            ),
            stringResource(if (sleeping) R.string.game_sleep else R.string.game_rest),
            { confirmation = false },
            {
                confirmation = false
                onAction(if (sleeping) ActivityRequest.Sleep else ActivityRequest.Rest)
            }
        )
    }
}

@Composable
private fun CityAction(onCity: (() -> Unit)?) {
    LpButton(
        stringResource(R.string.game_go_to_city),
        { onCity?.invoke() },
        Modifier.fillMaxWidth().testTag("home.city"),
        enabled = onCity != null,
        pinLeadingIcon = true
    ) { tint ->
        Icon(
            painterResource(R.drawable.game_ic_back),
            contentDescription = null,
            modifier = Modifier.size(20.dp).rotate(180f),
            tint = tint
        )
    }
}

@Composable
private fun HomeMenu(
    session: GameSession,
    onPause: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val paused = PauseReason.MANUAL in session.clock.pauseReasons
    val job = stringResource(R.string.game_job, gameJob(session.player.selectedJobId))
    val pause = stringResource(if (paused) R.string.game_unpause else R.string.game_pause)
    val save = stringResource(R.string.game_save)
    val back = stringResource(R.string.game_back)
    val settings = stringResource(R.string.progress_settings)
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painterResource(R.drawable.game_ic_more),
                stringResource(R.string.game_apartment_actions),
                tint = LastPaycheckTheme.colors.textSecondary
            )
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            LpCaption(
                job,
                Modifier.padding(horizontal = LpSpacing.base, vertical = LpSpacing.sm)
            )
            HomeMenuItem(
                pause,
                if (paused) R.drawable.game_ic_play else R.drawable.game_ic_pause,
                enabled = session.status == SessionStatus.ACTIVE
            ) {
                expanded = false
                onPause()
            }
            HomeMenuItem(save, R.drawable.game_ic_save) {
                expanded = false
                onSave()
            }
            HomeMenuItem(back, R.drawable.game_ic_back) {
                expanded = false
                onBack()
            }
            HomeMenuItem(settings, R.drawable.game_ic_more) {
                expanded = false
                onSettings()
            }
        }
    }
}

@Composable
private fun HomeMenuItem(label: String, icon: Int, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { LpBody(label) },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = { GameIcon(icon, LastPaycheckTheme.colors.textSecondary) }
    )
}

@Composable
private fun GameStatusHeader(session: GameSession, actions: @Composable () -> Unit) =
    Surface(color = LastPaycheckTheme.colors.surface) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = LpSpacing.lg,
                vertical = LpSpacing.md
            ),
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                LpHeading(stringResource(R.string.game_apartment), LpHeadingLevel.Card)
                LpCaption(gameTime(session.clock))
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = LastPaycheckTheme.colors.surfaceAlt
            ) {
                Box(Modifier.padding(horizontal = LpSpacing.md, vertical = LpSpacing.sm)) {
                    LpCaption(
                        gameMoney(session.player.moneyMinor),
                        color = LastPaycheckTheme.colors.accent
                    )
                }
            }
            actions()
        }
    }

@Composable
internal fun GameBackButton(onBack: () -> Unit) {
    LpButton(
        stringResource(R.string.game_back),
        onBack,
        Modifier.fillMaxWidth(),
        style = LpButtonStyle.Outline
    )
}

@Composable
internal fun NeedsPanel(needs: Needs, compact: Boolean = false) {
    if (LocalDensity.current.fontScale >= 1.5f) {
        Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.sm)) {
            Need(R.string.game_satiety, needs.satiety, Modifier.fillMaxWidth(), compact = compact)
            Need(
                R.string.game_energy,
                needs.energy,
                Modifier.fillMaxWidth(),
                accent = true,
                compact = compact
            )
            Need(R.string.game_mood, needs.mood, Modifier.fillMaxWidth(), compact = compact)
            Need(R.string.game_health, needs.health, Modifier.fillMaxWidth(), compact = compact)
        }
        return
    }
    val gap = if (compact) LpSpacing.sm else LpSpacing.md
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Need(R.string.game_satiety, needs.satiety, Modifier.weight(1f), compact = compact)
            Need(
                R.string.game_energy,
                needs.energy,
                Modifier.weight(1f),
                accent = true,
                compact = compact
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Need(R.string.game_mood, needs.mood, Modifier.weight(1f), compact = compact)
            Need(R.string.game_health, needs.health, Modifier.weight(1f), compact = compact)
        }
    }
}

@Composable
internal fun Need(
    label: Int,
    value: Double,
    modifier: Modifier,
    accent: Boolean = false,
    compact: Boolean = false
) {
    val colors = LastPaycheckTheme.colors
    val tint = if (accent) colors.accent else colors.primary
    val description = stringResource(R.string.a11y_need, stringResource(label), value.roundToInt())
    Surface(
        modifier.clearAndSetSemantics { contentDescription = description },
        shape = MaterialTheme.shapes.small,
        color = colors.surface
    ) {
        Column(
            Modifier.padding(LpSpacing.md),
            verticalArrangement = Arrangement.spacedBy(LpSpacing.sm)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(LpSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (compact) {
                    val icon = when (label) {
                        R.string.game_satiety -> R.drawable.game_ic_food
                        R.string.game_energy -> R.drawable.game_ic_energy
                        R.string.game_mood -> R.drawable.game_ic_mood
                        else -> R.drawable.game_ic_health
                    }
                    GameIcon(icon, tint)
                }
                LpCaption(stringResource(label), Modifier.weight(1f))
                LpCaption(
                    value.roundToInt().toString(),
                    color = tint
                )
            }
            LinearProgressIndicator(
                progress = { (value / 100).toFloat() },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = tint,
                trackColor = colors.surfaceAlt,
                gapSize = 0.dp,
                drawStopIndicator = {}
            )
        }
    }
}

@Composable
private fun HomeAction(
    label: Int,
    icon: Int,
    modifier: Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val actionModifier = if (label == R.string.game_fridge) {
        modifier.testTag("home.fridge")
    } else {
        modifier
    }
    LpButton(
        stringResource(label),
        onClick,
        actionModifier,
        LpButtonStyle.Secondary,
        enabled,
        pinLeadingIcon = false
    ) {
        GameIcon(icon, it)
    }
}

@Composable
internal fun GameIcon(icon: Int, tint: Color) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint)
}

@Composable
internal fun GamePage(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize(), color = LastPaycheckTheme.colors.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.safeDrawingPadding().imePadding()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(LpSpacing.base),
                verticalArrangement = Arrangement.spacedBy(LpSpacing.md),
                content = content
            )
        }
    }
}

@Composable
internal fun ApartmentArtwork(aspectRatio: Float = 16f / 9) {
    ApartmentPreview(com.lastpaycheck.domain.model.CustomizationState())
}

@Composable
internal fun GameLoading() {
    LpBody(stringResource(R.string.game_loading))
}

@Composable
internal fun GameErrorPanel(reason: GameError, onRetry: () -> Unit) {
    if (reason is GameError.Remote || reason == GameError.StorageFailure ||
        reason is GameError.InvalidSnapshot
    ) {
        FailurePanel(reason, onRetry = onRetry)
        return
    }
    if (reason is GameError.Vehicle) {
        LpBody(vehicleError(reason))
        return
    }
    val label = when (reason) {
        is GameError.InvalidSnapshot -> R.string.game_invalid_save
        GameError.CatalogUnavailable, GameError.InvalidCatalog -> R.string.game_catalog_error
        GameError.Busy -> R.string.game_busy
        GameError.Paused -> R.string.progress_unpause_hint
        is GameError.InsufficientFunds -> R.string.game_insufficient_funds
        is GameError.PriceChanged -> R.string.game_price_changed
        GameError.InsufficientEnergy -> R.string.game_no_energy
        GameError.UnavailableJob -> R.string.game_job_locked
        is GameError.NotFound -> R.string.game_item_missing
        GameError.GameFinished -> R.string.game_finished
        GameError.NoActiveShift, GameError.BoxAlreadyPlaced -> R.string.game_turn_changed
        else -> R.string.game_storage_error
    }
    LpCard(stringResource(R.string.game_error), Modifier.fillMaxWidth()) {
        LpBody(stringResource(label))
        LpButton(stringResource(R.string.catalog_retry), onRetry, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun gameTime(clock: GameClock): String =
    stringResource(R.string.game_time, clock.day, clock.minuteOfDay / 60, clock.minuteOfDay % 60)

@Composable
internal fun gameMoney(amount: Long): String =
    stringResource(R.string.game_money, gameAmount(amount))

@Composable
internal fun gameAmount(amount: Long): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return formatGameAmount(amount, locale)
}

internal fun formatGameAmount(amount: Long, locale: java.util.Locale): String {
    val format = NumberFormat.getNumberInstance(locale)
    format.maximumFractionDigits = 2
    return format.format(BigDecimal.valueOf(amount, 2))
}

@Composable
internal fun gameJob(id: String): String = stringResource(
    when (id) {
        "warehouse-helper" -> R.string.game_warehouse_helper
        "warehouse-picker" -> R.string.game_warehouse_picker
        "warehouse-senior" -> R.string.game_warehouse_senior
        else -> R.string.game_unknown_job
    }
)

@Composable
internal fun themeToggleLabel(dark: Boolean) =
    stringResource(if (dark) R.string.use_light_theme else R.string.use_dark_theme)
