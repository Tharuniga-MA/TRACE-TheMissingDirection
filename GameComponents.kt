package com.trace.game.presentation.game.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trace.game.domain.model.Direction
import com.trace.game.domain.model.TraceColor
import com.trace.game.presentation.game.EdgeSlotUi
import com.trace.game.presentation.game.TokenUi
import kotlin.math.roundToInt

/* ==========================================================================
 * TRACE - Task 3: Presentation components
 * Responsive grid, colored cells, direction indicators, timer, score, lives.
 *
 * Everything here is STATELESS: it only draws what it is given.
 * Game rules, the countdown and scoring live in the ViewModel / game logic.
 * ========================================================================== */

// -------------------------------------------------------------------------
// 1. Color mapping (domain TraceColor -> Compose Color)
// -------------------------------------------------------------------------

/**
 * Matches on the enum name so this compiles whatever colors the domain enum
 * has. Unknown names fall back to grey. Add your real colors here.
 */
fun TraceColor.toComposeColor(): Color = when (name.uppercase()) {
    "RED" -> Color(0xFFE53935)
    "GREEN" -> Color(0xFF43A047)
    "BLUE" -> Color(0xFF1E88E5)
    "YELLOW" -> Color(0xFFFDD835)
    "ORANGE" -> Color(0xFFFB8C00)
    "PURPLE" -> Color(0xFF8E24AA)
    "PINK" -> Color(0xFFEC407A)
    "CYAN" -> Color(0xFF00ACC1)
    else -> Color(0xFF9E9E9E)
}

// -------------------------------------------------------------------------
// 2. Pure helpers (no Compose, easy to unit test)
//    The board is drawn on a "padded grid": the real grid plus one extra ring
//    of cells on every side for the arrow slots and the token's exit path.
// -------------------------------------------------------------------------

internal data class GridPoint(val x: Int, val y: Int)

/** Where a slot sits on the padded grid. */
internal fun EdgeSlotUi.toPaddedPoint(rows: Int, columns: Int): GridPoint = when (side) {
    Direction.LEFT -> GridPoint(x = 0, y = index + 1)
    Direction.RIGHT -> GridPoint(x = columns + 1, y = index + 1)
    Direction.UP -> GridPoint(x = index + 1, y = 0)
    Direction.DOWN -> GridPoint(x = index + 1, y = rows + 1)
}

/** Clockwise degrees to turn a right-pointing arrow so it points INTO the grid. */
internal fun Direction.inwardArrowRotation(): Float = when (this) {
    Direction.LEFT -> 0f
    Direction.RIGHT -> 180f
    Direction.UP -> 90f
    Direction.DOWN -> 270f
}

/** 0f..1f share of time left. Safe for bad input. */
internal fun timerFraction(remainingMillis: Long, totalMillis: Long): Float =
    if (totalMillis <= 0L) 0f
    else (remainingMillis.toFloat() / totalMillis.toFloat()).coerceIn(0f, 1f)

/** Whole seconds to display, rounded up (0.2s left shows "1"). */
internal fun secondsLeft(remainingMillis: Long): Int =
    ((remainingMillis.coerceAtLeast(0L) + 999L) / 1000L).toInt()

// -------------------------------------------------------------------------
// 3. Direction arrow
// -------------------------------------------------------------------------

/** Triangle arrow drawn with Canvas. Points right at 0 degrees. */
@Composable
fun DirectionArrow(
    rotationDegrees: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.30f, h * 0.20f)
            lineTo(w * 0.75f, h * 0.50f)
            lineTo(w * 0.30f, h * 0.80f)
            close()
        }
        rotate(degrees = rotationDegrees, pivot = center) {
            drawPath(path, color)
        }
    }
}

// -------------------------------------------------------------------------
// 4. Game board
// -------------------------------------------------------------------------

private enum class SlotState { Idle, Selected, Correct, Wrong }

/**
 * Responsive board: grid cells, the moving colored token and the arrow slots.
 *
 * @param rows / columns     size of the real grid
 * @param token              moving cell, or null when nothing is visible.
 *                           row/col may be -1..rows (or columns) to slide out.
 * @param edgeSlots          arrow slots to show (empty during observation)
 * @param selectedSlot       slot the player tapped
 * @param correctSlot        set only in the Feedback phase to reveal the answer
 * @param roundKey           change every round so the token does not glide
 *                           from the previous round's position
 * @param moveDurationMillis time the token needs to move one cell
 */
@Composable
fun GameBoard(
    rows: Int,
    columns: Int,
    token: TokenUi?,
    modifier: Modifier = Modifier,
    edgeSlots: List<EdgeSlotUi> = emptyList(),
    selectedSlot: EdgeSlotUi? = null,
    correctSlot: EdgeSlotUi? = null,
    roundKey: Any? = null,
    moveDurationMillis: Int = 350,
    onSlotClick: ((EdgeSlotUi) -> Unit)? = null,
) {
    require(rows > 0 && columns > 0) { "Grid must have at least 1 row and 1 column" }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        // +2 because of the arrow ring on both sides.
        val byWidth = maxWidth / (columns + 2)
        val cell: Dp = if (maxHeight == Dp.Infinity) byWidth
        else minOf(byWidth, maxHeight / (rows + 2))
        val cellPx = with(LocalDensity.current) { cell.toPx() }

        Box(Modifier.size(cell * (columns + 2), cell * (rows + 2))) {
            GridCells(rows, columns, cellPx)

            edgeSlots.forEach { slot ->
                val state = when {
                    correctSlot != null && slot == correctSlot -> SlotState.Correct
                    slot == selectedSlot && correctSlot != null -> SlotState.Wrong
                    slot == selectedSlot -> SlotState.Selected
                    else -> SlotState.Idle
                }
                EdgeSlot(
                    slot = slot, rows = rows, columns = columns,
                    cell = cell, cellPx = cellPx, state = state,
                    onClick = onSlotClick?.let { cb -> { cb(slot) } },
                )
            }

            if (token != null) {
                key(roundKey) {
                    MovingToken(token, cell, cellPx, moveDurationMillis)
                }
            }
        }
    }
}

@Composable
private fun GridCells(rows: Int, columns: Int, cellPx: Float) {
    val cellColor = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxSize()) {
        val gap = cellPx * 0.06f
        val side = cellPx - gap * 2
        for (r in 0 until rows) {
            for (c in 0 until columns) {
                drawRoundRect(
                    color = cellColor,
                    topLeft = Offset((c + 1) * cellPx + gap, (r + 1) * cellPx + gap),
                    size = Size(side, side),
                    cornerRadius = CornerRadius(cellPx * 0.15f),
                )
            }
        }
    }
}

@Composable
private fun MovingToken(token: TokenUi, cell: Dp, cellPx: Float, durationMillis: Int) {
    val row by animateFloatAsState(
        targetValue = token.row.toFloat(),
        animationSpec = tween(durationMillis, easing = LinearEasing),
        label = "tokenRow",
    )
    val col by animateFloatAsState(
        targetValue = token.col.toFloat(),
        animationSpec = tween(durationMillis, easing = LinearEasing),
        label = "tokenCol",
    )
    Box(
        Modifier
            .offset { IntOffset(((col + 1f) * cellPx).roundToInt(), ((row + 1f) * cellPx).roundToInt()) }
            .size(cell)
            .padding(cell * 0.08f)
            .background(token.color.toComposeColor(), RoundedCornerShape(cell * 0.2f))
            .semantics { contentDescription = "${token.color.name.lowercase()} cell" }
    )
}

@Composable
private fun EdgeSlot(
    slot: EdgeSlotUi,
    rows: Int,
    columns: Int,
    cell: Dp,
    cellPx: Float,
    state: SlotState,
    onClick: (() -> Unit)?,
) {
    val point = slot.toPaddedPoint(rows, columns)
    val tint: Color = when (state) {
        SlotState.Idle -> MaterialTheme.colorScheme.onSurfaceVariant
        SlotState.Selected -> MaterialTheme.colorScheme.primary
        SlotState.Correct -> Color(0xFF2E7D32)
        SlotState.Wrong -> MaterialTheme.colorScheme.error
    }
    val label = "Enter from ${slot.side.name.lowercase()}, position ${slot.index + 1}"

    Box(
        modifier = Modifier
            .offset { IntOffset((point.x * cellPx).roundToInt(), (point.y * cellPx).roundToInt()) }
            .size(cell)
            .padding(cell * 0.06f)
            .background(
                tint.copy(alpha = if (state == SlotState.Idle) 0.08f else 0.22f),
                CircleShape,
            )
            .then(
                if (onClick != null) Modifier.clickable(
                    role = Role.Button, onClickLabel = label, onClick = onClick,
                ) else Modifier
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        DirectionArrow(
            rotationDegrees = slot.side.inwardArrowRotation(),
            color = tint,
            modifier = Modifier.fillMaxSize(0.8f),
        )
    }
}

// -------------------------------------------------------------------------
// 5. HUD: score, lives, timer
// -------------------------------------------------------------------------

/**
 * Top bar of the game screen. The countdown itself lives in the ViewModel;
 * this only displays the values it is given.
 */
@Composable
fun GameHud(
    score: Int,
    lives: Int,
    maxLives: Int,
    remainingMillis: Long,
    totalMillis: Long,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScoreDisplay(score)
            LivesDisplay(lives, maxLives)
        }
        TimerBar(remainingMillis, totalMillis)
    }
}

@Composable
private fun ScoreDisplay(score: Int) {
    val shown by animateIntAsState(score, tween(400), label = "score")
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "Score $score" }) {
        Text(
            "SCORE", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "$shown", fontSize = 28.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun LivesDisplay(lives: Int, maxLives: Int) {
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = "Lives: $lives of $maxLives" },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(maxLives) { i ->
            val full = i < lives
            Text(
                text = if (full) "♥" else "♡",
                fontSize = 26.sp,
                color = if (full) Color(0xFFE53935) else MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun TimerBar(remainingMillis: Long, totalMillis: Long) {
    val fraction by animateFloatAsState(
        targetValue = timerFraction(remainingMillis, totalMillis),
        animationSpec = tween(100, easing = LinearEasing),
        label = "timerFraction",
    )
    val barColor by animateColorAsState(
        if (fraction <= 0.25f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        label = "timerColor",
    )
    val seconds = secondsLeft(remainingMillis)

    Row(
        modifier = Modifier.fillMaxWidth()
            .clearAndSetSemantics { contentDescription = "Time left: $seconds seconds" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Spacer(Modifier.width(10.dp))
        Text("${seconds}s", style = MaterialTheme.typography.titleMedium, color = barColor)
    }
}

// -------------------------------------------------------------------------
// 6. Android Studio previews
// -------------------------------------------------------------------------

private fun previewSlots(rows: Int, columns: Int): List<EdgeSlotUi> =
    Direction.values().flatMap { d ->
        val count = if (d == Direction.LEFT || d == Direction.RIGHT) rows else columns
        (0 until count).map { EdgeSlotUi(d, it) }
    }

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun RecallPhasePreview() = MaterialTheme {
    Column {
        GameHud(score = 1250, lives = 2, maxLives = 3, remainingMillis = 4200, totalMillis = 10_000)
        GameBoard(
            rows = 5, columns = 5,
            token = null,
            edgeSlots = previewSlots(5, 5),
            selectedSlot = EdgeSlotUi(Direction.LEFT, 2),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun ObservingPhasePreview() = MaterialTheme {
    GameBoard(
        rows = 4, columns = 6,
        token = TokenUi(TraceColor.values().first(), row = 1, col = 3),
        modifier = Modifier.fillMaxWidth(),
    )
}
