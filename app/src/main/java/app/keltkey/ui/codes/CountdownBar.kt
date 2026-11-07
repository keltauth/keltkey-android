package app.keltkey.ui.codes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import app.keltkey.totp.expiresAt
import app.keltkey.totp.secondsLeft
import app.keltkey.totp.timeStep

/**
 * A row's countdown (totp-codes §8.3; on every row with a key, strongbox-self-test M15): a 3 dp bar
 * along the row's bottom edge, anchored at the start edge, shrinking linearly from the remaining fraction of the period to nothing at
 * [expiresAt] (wall clock). No numbers, no semantics. A recreated composition (rotation) starts at the
 * remaining fraction. Only the draw phase reads the animated value.
 */
@Composable
fun CountdownBar(expiresAt: Long, periodMillis: Long, color: Color, modifier: Modifier = Modifier) {
    val fraction = remember(expiresAt) { Animatable(remainingMillis(expiresAt, periodMillis).toFloat() / periodMillis) }
    LaunchedEffect(expiresAt) {
        val remaining = remainingMillis(expiresAt, periodMillis)
        fraction.snapTo(remaining.toFloat() / periodMillis)
        fraction.animateTo(0f, tween(remaining.toInt(), easing = LinearEasing))
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(3.dp)
            .clearAndSetSemantics { }
            .drawBehind {
                val width = size.width * fraction.value
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                drawRect(color, Offset(x, 0f), Size(width, size.height))
            },
    )
}

/**
 * A closed row's countdown (strongbox-self-test M15, T13, §8.1): [CountdownBar] for the current time step
 * of the wall clock with [periodSeconds], restarted at each step end.
 */
@Composable
fun StepCountdownBar(periodSeconds: Int, color: Color, modifier: Modifier = Modifier) {
    val end = rememberStepEnd(periodSeconds)
    CountdownBar(end, periodSeconds * 1000L, color, modifier)
}

/** The end (wall clock) of the current time step of [periodSeconds], moved on at each step end (T13). */
@Composable
fun rememberStepEnd(periodSeconds: Int): Long {
    var end by remember(periodSeconds) { mutableLongStateOf(stepEnd(System.currentTimeMillis(), periodSeconds)) }
    LaunchedEffect(end, periodSeconds) {
        delay(end - System.currentTimeMillis())
        // From the old end at the latest, so the next end always lies after it.
        end = stepEnd(maxOf(System.currentTimeMillis(), end), periodSeconds)
    }
    return end
}

/**
 * The whole seconds left until [expiresAt] (wall clock), recomputed at each second boundary, for the
 * TalkBack text of a code (strongbox-self-test §8.2, R11.4).
 */
@Composable
fun rememberSecondsLeft(expiresAt: Long): Int {
    var seconds by remember(expiresAt) { mutableIntStateOf(secondsLeft(expiresAt, System.currentTimeMillis())) }
    LaunchedEffect(expiresAt) {
        while (true) {
            val now = System.currentTimeMillis()
            seconds = secondsLeft(expiresAt, now)
            val left = expiresAt - now
            if (left <= 0) break
            // The rounded-up value changes when the remaining time crosses a whole second.
            val toBoundary = left % 1000
            delay(if (toBoundary == 0L) 1000 else toBoundary)
        }
    }
    return seconds
}

private fun stepEnd(nowMillis: Long, periodSeconds: Int): Long = expiresAt(timeStep(nowMillis, periodSeconds), periodSeconds)

private fun remainingMillis(expiresAt: Long, periodMillis: Long): Long =
    (expiresAt - System.currentTimeMillis()).coerceIn(0, periodMillis)
