package io.github.bgaurav7.edgekernel.lab

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTest {
    @Test
    fun `first token and tokens per second come from the token times`() {
        // 5 tokens, first at 200 ms, last at 1000 ms, request over at 1000 ms: 5 tokens in 800 ms of decode.
        val run = Run.fromTokenTimes(listOf(200.0, 400.0, 600.0, 800.0, 1000.0), 1000.0, 0.0, false)
        assertEquals(200.0, run.ttftMs, 0.0)
        assertEquals(5, run.tokens)
        assertEquals(6.25, run.tokensPerSec, 1e-9)
    }

    @Test
    fun `no tokens gives total as first-token time and zero speed`() {
        val run = Run.fromTokenTimes(emptyList(), 300.0, 0.0, false)
        assertEquals(300.0, run.ttftMs, 0.0)
        assertEquals(0, run.tokens)
        assertEquals(0.0, run.tokensPerSec, 0.0)
    }

    @Test
    fun `one token has no decode time so speed is zero`() {
        val run = Run.fromTokenTimes(listOf(250.0), 250.0, 0.0, false)
        assertEquals(250.0, run.ttftMs, 0.0)
        assertEquals(0.0, run.tokensPerSec, 0.0)
    }

    @Test
    fun `stats of an odd list`() {
        val s = Stats.of(listOf(5.0, 1.0, 3.0))
        assertEquals(listOf(1.0, 3.0, 5.0, 5.0, 3.0), listOf(s.min, s.median, s.p95, s.max, s.mean))
    }

    @Test
    fun `stats of an even list average the middle pair`() {
        assertEquals(2.5, Stats.of(listOf(4.0, 1.0, 3.0, 2.0)).median, 0.0)
    }

    @Test
    fun `stats of one value and of none`() {
        val one = Stats.of(listOf(7.0))
        assertEquals(listOf(7.0, 7.0, 7.0, 7.0, 7.0), listOf(one.min, one.median, one.p95, one.max, one.mean))
        assertEquals(Stats.EMPTY, Stats.of(emptyList()))
    }

    @Test
    fun `p95 is the hand-computed index for three ten and twenty values`() {
        // p95 index is min((n * 0.95).toInt(), n - 1): n=3 -> 2, n=10 -> 9, n=20 -> 19.
        assertEquals(3.0, Stats.of(listOf(1.0, 2.0, 3.0)).p95, 0.0)
        assertEquals(10.0, Stats.of((1..10).map { it.toDouble() }).p95, 0.0)
        assertEquals(20.0, Stats.of((1..20).map { it.toDouble() }).p95, 0.0)
    }

    @Test
    fun `p95 of twenty values is the last but one`() {
        assertEquals(20.0, Stats.of((1..20).map { it.toDouble() }).p95, 0.0) // index 19
        assertEquals(10.0, Stats.of((1..10).map { it.toDouble() }).p95, 0.0) // index 9
    }

    @Test
    fun `summary leaves out warm-ups and flags unstable memory`() {
        val runs = listOf(
            Run(900.0, 5000.0, 10, 400.0, warmup = true),
            Run(100.0, 1100.0, 11, 10.0, warmup = false),
            Run(200.0, 1200.0, 11, 60.0, warmup = false),
        )
        val s = Summary.of(runs)
        assertEquals(150.0, s.ttft.median, 0.0)
        assertEquals(60.0, s.memDeltaMaxMb, 0.0)
        assertFalse(s.memStable)
        assertTrue(Summary.of(listOf(Run(1.0, 2.0, 1, 49.9, false))).memStable)
        assertEquals(Summary.of(emptyList()).ttft, Stats.EMPTY)
    }

    @Test
    fun `report json has device model backend config runs and summary`() {
        val report = PerformanceReport(
            device = mapOf("model" to "Pixel", "os" to "Android 16"),
            model = "gemma-4-E2B-it", backend = "AUTO", prompt = "short",
            iterations = 2, warmups = 1, maxTokens = 128,
            runs = listOf(Run(900.0, 5000.0, 10, 1.0, true), Run(100.0, 1100.0, 11, 2.0, false)),
            timestamp = 1L,
        )
        val json = JSONObject(report.toJson())
        assertEquals("Pixel", json.getJSONObject("device").getString("model"))
        assertEquals("gemma-4-E2B-it", json.getString("model"))
        assertEquals("AUTO", json.getString("backend"))
        assertEquals(2, json.getJSONArray("runs").length())
        assertEquals(100.0, json.getJSONObject("summary").getJSONObject("ttftMs").getDouble("median"), 0.0)
        assertEquals(11.0, json.getJSONObject("summary").getDouble("tokensPerSecMedian"), 1e-9)
        assertTrue(json.getJSONObject("summary").getBoolean("memStable"))
        assertEquals(128, json.getJSONObject("config").getInt("maxTokens"))
    }
}
