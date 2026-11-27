package de.kronhardt.vorsatz.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Clock time in [zone], following the phone's 12/24-hour setting. */
@Composable
fun rememberTimeFormatter(zone: ZoneId): (Instant) -> String {
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    return remember(is24, zone) {
        val f = DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a").withZone(zone)
        val format: (Instant) -> String = { i -> f.format(i) }
        format
    }
}
