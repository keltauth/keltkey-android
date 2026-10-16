package net.keltsch.keltkey.ui.credentials

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.Countdown

/** The time left until a ghost's purge, as shown (passkey-trash M8): "in 29 days", "in 3 hours", "in less than an hour". */
@Composable
fun countdownText(c: Countdown): String = when (c) {
    is Countdown.Days -> pluralStringResource(R.plurals.countdown_days, c.days, c.days)
    is Countdown.Hours -> pluralStringResource(R.plurals.countdown_hours, c.hours, c.hours)
    Countdown.UnderAnHour -> stringResource(R.string.countdown_under_an_hour)
}
