package com.nicevpn.v2.net

import android.net.TrafficStats
import android.os.Process
import com.nicevpn.v2.clash.ClashApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.coroutines.coroutineContext

data class SpeedSnapshot(
    val downBps: Long = 0,
    val upBps: Long = 0,
    val sessionRx: Long = 0,
    val sessionTx: Long = 0,
)

class SpeedMonitor(
    private val clashApi: ClashApiClient,
) {
    private val _state = MutableStateFlow(SpeedSnapshot())
    val state: StateFlow<SpeedSnapshot> = _state

    suspend fun loop(connected: () -> Boolean) = withContext(Dispatchers.IO) {
        var lastRx = currentRx()
        var lastTx = currentTx()
        var lastTs = System.currentTimeMillis()
        var sessionRx = 0L
        var sessionTx = 0L
        while (coroutineContext.isActive) {
            delay(1000)
            val now = System.currentTimeMillis()
            val elapsed = (now - lastTs).coerceAtLeast(1)
            var down = 0L
            var up = 0L
            if (connected()) {
                val traffic = try {
                    clashApi.readTrafficOnce()
                } catch (_: Exception) {
                    null
                }
                if (traffic != null) {
                    down = traffic.down
                    up = traffic.up
                }
            }
            val rx = currentRx()
            val tx = currentTx()
            if (down == 0L && up == 0L) {
                down = SpeedFormatter.deltaPerSecond(lastRx, rx, elapsed)
                up = SpeedFormatter.deltaPerSecond(lastTx, tx, elapsed)
            }
            sessionRx += ((rx - lastRx).coerceAtLeast(0))
            sessionTx += ((tx - lastTx).coerceAtLeast(0))
            lastRx = rx
            lastTx = tx
            lastTs = now
            _state.value = SpeedSnapshot(down, up, sessionRx, sessionTx)
        }
    }

    private fun currentRx(): Long {
        val uid = Process.myUid()
        val app = TrafficStats.getUidRxBytes(uid)
        return if (app >= 0) app else TrafficStats.getTotalRxBytes().coerceAtLeast(0)
    }

    private fun currentTx(): Long {
        val uid = Process.myUid()
        val app = TrafficStats.getUidTxBytes(uid)
        return if (app >= 0) app else TrafficStats.getTotalTxBytes().coerceAtLeast(0)
    }
}

class FluctuationMonitor {
    private val window = ArrayDeque<Int?>()
    private val _state = MutableStateFlow(FluctuationMath.snapshot(emptyList()))
    val state: StateFlow<FluctuationSnapshot> = _state

    suspend fun loop() = withContext(Dispatchers.IO) {
        while (coroutineContext.isActive) {
            val sample = probe()
            if (window.size >= 30) window.removeFirst()
            window.addLast(sample)
            _state.value = FluctuationMath.snapshot(window.toList())
            delay(2000)
        }
    }

    private fun probe(): Int? {
        val start = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("1.1.1.1", 443), 1800)
            }
            ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
        } catch (_: Exception) {
            try {
                val retryStart = System.nanoTime()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("8.8.8.8", 53), 1800)
                }
                ((System.nanoTime() - retryStart) / 1_000_000L).toInt().coerceAtLeast(1)
            } catch (_: Exception) {
                null
            }
        }
    }
}
