package io.github.bgaurav7.edgekernel.lab

import kotlin.math.max
import kotlin.math.min

/** One generation: first-token time, total time, streamed token count, memory change. */
data class Run(
    val ttftMs: Double,
    val totalMs: Double,
    val tokens: Int,
    val memDeltaMb: Double,
    val warmup: Boolean,
) {
    /** Decode speed: tokens over the time after the first one. Zero when there is no decode time. */
    val tokensPerSec: Double
        get() {
            val decodeMs = totalMs - max(0.0, ttftMs)
            return if (decodeMs > 0) tokens * 1000.0 / decodeMs else 0.0
        }

    companion object {
        /**
         * Builds a run from the time each token arrived, in ms after the request started.
         * With no token, first-token time is the total time (nothing was produced).
         */
        fun fromTokenTimes(tokenAtMs: List<Double>, totalMs: Double, memDeltaMb: Double, warmup: Boolean) =
            Run(tokenAtMs.firstOrNull() ?: totalMs, totalMs, tokenAtMs.size, memDeltaMb, warmup)
    }
}

data class Stats(val min: Double, val median: Double, val p95: Double, val max: Double, val mean: Double) {
    companion object {
        val EMPTY = Stats(0.0, 0.0, 0.0, 0.0, 0.0)

        /** p95 is the sorted value at index min((n * 0.95).toInt(), n - 1). */
        fun of(values: List<Double>): Stats {
            if (values.isEmpty()) return EMPTY
            val sorted = values.sorted()
            val n = sorted.size
            val median = if (n % 2 == 0) (sorted[n / 2 - 1] + sorted[n / 2]) / 2 else sorted[n / 2]
            return Stats(sorted.first(), median, sorted[min((n * 0.95).toInt(), n - 1)], sorted.last(), values.average())
        }
    }
}

data class Summary(val ttft: Stats, val total: Stats, val tokensPerSecMedian: Double, val memDeltaMaxMb: Double) {
    /** Stable means memory did not grow by [MEM_STABLE_MB] or more in any measured run. */
    val memStable: Boolean get() = memDeltaMaxMb < MEM_STABLE_MB

    companion object {
        const val MEM_STABLE_MB = 50.0

        /** Measured runs only; warm-ups are left out. */
        fun of(runs: List<Run>): Summary {
            val measured = runs.filterNot { it.warmup }
            return Summary(
                ttft = Stats.of(measured.map { it.ttftMs }),
                total = Stats.of(measured.map { it.totalMs }),
                tokensPerSecMedian = Stats.of(measured.map { it.tokensPerSec }).median,
                memDeltaMaxMb = measured.maxOfOrNull { it.memDeltaMb } ?: 0.0,
            )
        }
    }
}
