package com.nicevpn.v2.net

data class FluctuationSnapshot(
    val samples: List<Int?>,
    val rttMs: Int,
    val jitterMs: Int,
    val lossPercent: Double,
    val stability: String,
)

object FluctuationMath {
    fun jitterMs(samples: List<Int>): Int {
        if (samples.size < 2) return 0
        var sum = 0.0
        for (i in 1 until samples.size) {
            sum += kotlin.math.abs(samples[i] - samples[i - 1])
        }
        return (sum / (samples.size - 1)).toInt()
    }

    fun lossPercent(samples: List<Int?>): Double {
        if (samples.isEmpty()) return 0.0
        val lost = samples.count { it == null }
        return lost * 100.0 / samples.size
    }

    fun stability(rttMs: Int, jitterMs: Int, lossPercent: Double): String = when {
        lossPercent >= 20.0 || jitterMs >= 80 || rttMs >= 400 -> "波动较大"
        lossPercent >= 8.0 || jitterMs >= 40 || rttMs >= 220 -> "轻微波动"
        lossPercent >= 2.0 || jitterMs >= 18 || rttMs >= 120 -> "稳定"
        else -> "极佳"
    }

    fun snapshot(samples: List<Int?>): FluctuationSnapshot {
        val ok = samples.filterNotNull()
        val rtt = ok.lastOrNull() ?: 0
        val jitter = jitterMs(ok)
        val loss = lossPercent(samples)
        return FluctuationSnapshot(
            samples = samples,
            rttMs = rtt,
            jitterMs = jitter,
            lossPercent = loss,
            stability = stability(rtt, jitter, loss),
        )
    }
}
