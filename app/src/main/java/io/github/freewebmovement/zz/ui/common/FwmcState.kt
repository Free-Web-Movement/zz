package io.github.freewebmovement.zz.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.freewebmovement.zz.MainApplication
import kotlinx.coroutines.delay
import org.json.JSONObject
import rs.zz.coin.FwmcApi

/**
 * Snapshot of the embedded fwmc node state, refreshed every [periodMs] ms so
 * Compose reacts when the node finishes starting/stopping in background.
 */
data class FwmcNodeSnapshot(
    val running: Boolean,
    val port: Int,
    val address: String,
)

@Composable
fun rememberFwmcNodeSnapshot(periodMs: Long = 2000): FwmcNodeSnapshot {
    var snap by remember {
        mutableStateOf(FwmcNodeSnapshot(running = false, port = 0, address = ""))
    }
    LaunchedEffect(periodMs) {
        while (true) {
            val c = MainApplication.getApp().fwmc
            val running = c?.isRunning == true
            val liveAddress = if (running) {
                runCatching {
                    JSONObject(FwmcApi.getData()).optString("my_address")
                }.getOrDefault("")
            } else ""
            snap = FwmcNodeSnapshot(
                running = running,
                port = c?.port ?: 0,
                address = liveAddress.ifEmpty { c?.address ?: "" },
            )
            delay(periodMs)
        }
    }
    return snap
}
