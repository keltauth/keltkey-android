package net.keltsch.keltkey.ui.credentials

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import net.keltsch.keltkey.data.Countdown

/**
 * The time left until a ghost's purge, as shown (passkey-trash M8): "in 29 days", "in 3 hours", "in less
 * than an hour", from the entry kind's [texts] (totp-codes T29).
 */
@Composable
fun countdownText(c: Countdown, texts: EntryTexts): String = when (c) {
    is Countdown.Days -> pluralStringResource(texts.countdownDays, c.days, c.days)
    is Countdown.Hours -> pluralStringResource(texts.countdownHours, c.hours, c.hours)
    Countdown.UnderAnHour -> stringResource(texts.countdownUnderAnHour)
}
