package app.keltkey.ui.codes

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The countdown tones for TalkBack users (strongbox-self-test M18–M21, T12, T19, §8.3): while [on], the
 * tones of [code] (the open row's or the check screen's code) and, with [grid], the Codes list's 30 s
 * wall-clock grid, with a tone every 10 s. No tone plays within 5 s after a focus move ([lastFocusMoveAt]); a skipped or late tone is
 * never played later. A change of any input restarts the schedule from the current time.
 */
@Composable
fun CountdownTones(on: Boolean, code: CodeTimer?, grid: Boolean, lastFocusMoveAt: () -> Long?) {
    var source by remember { mutableStateOf<CodeTimer?>(null) }
    LaunchedEffect(code) { source = ToneSchedule.toneCode(code, source, System.currentTimeMillis()) }

    var player by remember { mutableStateOf<TonePlayer?>(null) }
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        // Assigned inside the block, so a player opened just as the tones turn off is still closed.
        var opened: TonePlayer? = null
        try {
            withContext(Dispatchers.Default) { opened = TonePlayer.open() }
            player = opened ?: return@LaunchedEffect
            awaitCancellation()
        } finally {
            player = null
            opened?.close()
        }
    }

    val focusMoveAt by rememberUpdatedState(lastFocusMoveAt)
    LaunchedEffect(player, source, grid) {
        val p = player ?: return@LaunchedEffect
        var after = System.currentTimeMillis()
        while (true) {
            val event = ToneSchedule.next(after, source, grid) ?: break
            delay(event.at - System.currentTimeMillis())
            if (ToneSchedule.plays(event, System.currentTimeMillis(), focusMoveAt())) {
                p.play(event.tone)
                Log.d(TAG, "Tones: played ${event.tone.name}")
            } else {
                Log.d(TAG, "Tones: skipped ${event.tone.name}")
            }
            after = event.at
        }
    }
}

private const val TAG = "KeltKey"
