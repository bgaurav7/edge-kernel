package io.github.bgaurav7.edgekernel.lab

import org.json.JSONArray
import org.json.JSONObject

/** What one backend did on the same short prompt. An unavailable backend carries its reason and no numbers. */
data class BackendResult(val backend: String, val available: Boolean, val error: String = "", val ttftMs: Double = 0.0, val tokensPerSec: Double = 0.0, val tokens: Int = 0)

private fun envelope(kind: String, timestamp: Long, device: Map<String, String>, model: String, backend: String) =
    JSONObject().put("kind", kind).put("timestamp", timestamp).put("device", JSONObject(device)).put("model", model).put("backend", backend)

fun backendsReportJson(results: List<BackendResult>, device: Map<String, String>, model: String, timestamp: Long): String =
    envelope("backends", timestamp, device, model, "ALL").put(
        "results",
        JSONArray(
            results.map {
                JSONObject().put("backend", it.backend).put("available", it.available).put("error", it.error)
                    .put("ttftMs", it.ttftMs).put("tokensPerSec", it.tokensPerSec).put("tokens", it.tokens)
            },
        ),
    ).toString(2)

fun AccuracyResult.toReportJson(device: Map<String, String>, model: String, backend: String, timestamp: Long): String =
    envelope("accuracy", timestamp, device, model, backend)
        .put("planned", total).put("answered", answered).put("correct", correct).put("accuracy", accuracy)
        .put("elapsedMs", elapsedMs).put("timedOut", timedOut)
        .put("bySubject", JSONObject().also { o -> bySubject.forEach { (k, v) -> o.put(k, JSONObject().put("correct", v.first).put("asked", v.second)) } })
        .toString(2)

fun EvalResult.toReportJson(device: Map<String, String>, model: String, backend: String, timestamp: Long): String =
    envelope("edgemmeval", timestamp, device, model, backend)
        .put("run", outcomes.size).put("passed", passed).put("passRate", passRate).put("elapsedMs", elapsedMs)
        .put("byModality", JSONObject().also { o -> byModality.forEach { (k, v) -> o.put(k, JSONObject().put("passed", v.first).put("run", v.second)) } })
        .put(
            "samples",
            JSONArray(outcomes.map { JSONObject().put("id", it.sample.testId).put("passed", it.score.passed).put("score", it.score.value).put("method", it.score.method) }),
        ).toString(2)
