package ua.pererva.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Where the UI takes the time from (epoch ms). Screenshot tests pin it to a fixed school day. */
val LocalClock = staticCompositionLocalOf<() -> Long> { { System.currentTimeMillis() } }

/** Current time, ticking on every whole second. */
@Composable
fun rememberNow(): LocalDateTime {
    val clock = LocalClock.current
    fun read() = LocalDateTime.ofInstant(Instant.ofEpochMilli(clock()), ZoneId.systemDefault())
    val now by produceState(read()) {
        while (true) {
            delay(1000 - System.currentTimeMillis() % 1000)
            value = read()
        }
    }
    return now
}
