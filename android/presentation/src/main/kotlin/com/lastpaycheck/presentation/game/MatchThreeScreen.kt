package com.lastpaycheck.presentation.game

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.ActivityRequest
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.MatchBoard
import com.lastpaycheck.domain.model.TimedActivity
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.GameWindow
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.components.gameWindow
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.delay

@Composable
internal fun MatchThreeScreen(session: GameSession, game: MainViewModel, back: () -> Unit) {
    val puzzle = session.activeActivity as? TimedActivity.Puzzle
    val busy by game.sectionBusy.collectAsStateWithLifecycle()
    val error by game.puzzleError.collectAsStateWithLifecycle()
    val window = gameWindow()
    val controls: @Composable () -> Unit = {
        LpBody(stringResource(R.string.puzzle_title))
        if (puzzle == null) LpCaption(stringResource(R.string.puzzle_rules))
        if (session.clock.isPaused) LpCaption(stringResource(R.string.progress_unpause_hint))
        if (puzzle != null) {
            LpBody(
                stringResource(
                    R.string.puzzle_score,
                    puzzle.board.score,
                    puzzle.board.movesLeft,
                    puzzle.board.combo
                )
            )
            LpCaption(
                stringResource(
                    R.string.puzzle_timer,
                    (puzzle.remainingGameMillis + 143_999) / 144_000
                )
            )
            if (puzzle.board.movesLeft == 0) LpCaption(stringResource(R.string.puzzle_no_moves))
            LpButton(
                stringResource(R.string.puzzle_finish),
                {
                    game.puzzleAction(session.id, ExpansionAction.PuzzleFinish(puzzle.id))
                },
                Modifier.fillMaxWidth().testTag(
                    "puzzle.finish"
                ),
                enabled = !busy && !session.clock.isPaused
            )
        } else {
            session.lastPuzzleResult?.let {
                LpBody(stringResource(R.string.puzzle_result, it.score, it.mood, it.energy))
            }
            LpButton(
                stringResource(R.string.puzzle_start),
                { game.start(ActivityRequest.Puzzle) },
                Modifier.fillMaxWidth().testTag("puzzle.start"),
                enabled = !busy && !session.clock.isPaused &&
                    session.activeActivity == null && session.vehicles.race == null
            )
        }
        error?.let {
            LpCaption(
                stringResource(
                    if (it is GameError.InvalidInput) {
                        R.string.puzzle_invalid
                    } else {
                        R.string.game_storage_error
                    }
                )
            )
        }
        LpButton(
            stringResource(
                if (session.clock.isPaused) R.string.game_unpause else R.string.game_pause
            ),
            game::togglePause,
            Modifier.fillMaxWidth().testTag("puzzle.pause"),
            LpButtonStyle.Secondary,
            !busy
        )
        LpButton(
            stringResource(R.string.game_back),
            back,
            Modifier.fillMaxWidth(),
            LpButtonStyle.Secondary
        )
    }
    Surface(
        Modifier.fillMaxSize().testTag("screen.puzzle"),
        color = LastPaycheckTheme.colors.background
    ) {
        BoxWithConstraints(Modifier.safeDrawingPadding().padding(8.dp)) {
            val wide = window != GameWindow.Compact && maxWidth >= 580.dp
            val field: @Composable () -> Unit = {
                if (puzzle != null) {
                    PuzzleBoard(puzzle.id, puzzle.board, !busy && !session.clock.isPaused) { a, b ->
                        game.puzzleAction(session.id, ExpansionAction.PuzzleSwap(puzzle.id, a, b))
                    }
                } else {
                    ApartmentPreview(session.customization)
                }
            }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.weight(1.3f).fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) { field() }
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) { controls() }
                }
            } else {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    field()
                    controls()
                }
            }
        }
    }
}

@Composable
private fun PuzzleBoard(id: String, board: MatchBoard, enabled: Boolean, swap: (Int, Int) -> Unit) {
    var selectedCell by rememberSaveable(id) { mutableIntStateOf(-1) }
    var pulse by rememberSaveable(id) { mutableFloatStateOf(1f) }
    val latestSwap by rememberUpdatedState(swap)
    val latestEnabled by rememberUpdatedState(enabled)
    LaunchedEffect(board.movesLeft) {
        pulse = 0.88f
        delay(120)
        pulse = 1f
    }
    val names = stringArrayResource(R.array.puzzle_tiles)
    val glyphs = listOf("●", "◆", "★", "■", "♥︎", "✿")
    val palette = listOf(
        Color(0xFF226EAA),
        Color(0xFFB66013),
        Color(0xFF7951A6),
        Color(0xFF267654),
        Color(0xFFB53B58),
        Color(0xFF426373)
    )
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val edge = minOf(maxWidth, if (constraints.hasBoundedHeight) maxHeight else maxWidth)
        Column(
            Modifier.size(edge).testTag("puzzle.board").pointerInput(id, board.movesLeft) {
                var start = Offset.Zero
                var delta = Offset.Zero
                detectDragGestures(onDragStart = {
                    start = it
                    delta = Offset.Zero
                }, onDrag = { change, amount ->
                    change.consume()
                    delta += amount
                }, onDragEnd = {
                    val tile = size.width / 6f
                    if (latestEnabled && max(abs(delta.x), abs(delta.y)) > tile / 4) {
                        val a = (start.y / tile).toInt() * 6 + (start.x / tile).toInt()
                        val b = a + if (abs(delta.x) > abs(delta.y)) {
                            if (delta.x > 0) 1 else -1
                        } else {
                            if (delta.y > 0) 6 else -6
                        }
                        if (a in 0..35 && b in 0..35 &&
                            abs(a / 6 - b / 6) + abs(a % 6 - b % 6) == 1
                        ) {
                            selectedCell = -1
                            latestSwap(a, b)
                        }
                    }
                })
            }
        ) {
            repeat(6) { row ->
                Row(Modifier.weight(1f)) {
                    repeat(6) { column ->
                        val index = row * 6 + column
                        val tile = board.cells[index]
                        val color by animateColorAsState(palette[tile], label = "tile")
                        val scale by animateFloatAsState(
                            if (index in board.lastCleared) pulse else 1f,
                            label = "match"
                        )
                        val description =
                            stringResource(R.string.puzzle_cell, row + 1, column + 1, names[tile])
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .background(color, MaterialTheme.shapes.small)
                                .border(
                                    if (index == selectedCell) 3.dp else 1.dp,
                                    if (index == selectedCell) {
                                        LastPaycheckTheme.colors.accent
                                    } else {
                                        LastPaycheckTheme.colors.controlBorder
                                    },
                                    MaterialTheme.shapes.small
                                )
                                .testTag("puzzle.cell.$index").semantics {
                                    contentDescription = description
                                    selected = index == selectedCell
                                }.clickable(enabled && board.movesLeft > 0, role = Role.Button) {
                                    val first = selectedCell
                                    when {
                                        first == index -> selectedCell = -1
                                        first < 0 ||
                                            abs(first / 6 - row) + abs(first % 6 - column) != 1 -> {
                                            selectedCell = index
                                        }
                                        else -> {
                                            selectedCell = -1
                                            swap(first, index)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                glyphs[tile],
                                color = Color.White,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    }
                }
            }
        }
    }
}
