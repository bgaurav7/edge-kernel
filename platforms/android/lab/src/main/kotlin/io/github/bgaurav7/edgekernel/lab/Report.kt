package io.github.bgaurav7.edgekernel.lab

import org.json.JSONArray
import org.json.JSONObject

/** One finished Performance run as shareable JSON: device, model, backend, config and every metric. */
data class PerformanceReport(
    val device: Map<String, String>,
    val model: String,
    val backend: String,
    val prompt: String,
    val iterations: Int,
    val warmups: Int,
    val maxTokens: Int,
    val runs: List<Run>,
    val timestamp: Long,
) {
    val summary: Summary get() = Summary.of(runs)

    fun toJson(): String {
        val s = summary
        return JSONObject()
            .put("kind", "performance")
            .put("timestamp", timestamp)
            .put("device", JSONObject(device))
            .put("model", model)
            .put("backend", backend)
            .put("config", JSONObject().put("prompt", prompt).put("iterations", iterations).put("warmups", warmups).put("maxTokens", maxTokens))
            .put("runs", JSONArray(runs.map { it.toJson() }))
            .put(
                "summary",
                JSONObject()
                    .put("ttftMs", s.ttft.toJson())
                    .put("totalMs", s.total.toJson())
                    .put("tokensPerSecMedian", s.tokensPerSecMedian)
                    .put("memDeltaMaxMb", s.memDeltaMaxMb)
                    .put("memStable", s.memStable),
            )
            .toString(2)
    }

    private fun Run.toJson() = JSONObject()
        .put("warmup", warmup).put("ttftMs", ttftMs).put("totalMs", totalMs)
        .put("tokens", tokens).put("tokensPerSec", tokensPerSec).put("memDeltaMb", memDeltaMb)

    private fun Stats.toJson() = JSONObject()
        .put("min", min).put("median", median).put("p95", p95).put("max", max).put("mean", mean)
}
