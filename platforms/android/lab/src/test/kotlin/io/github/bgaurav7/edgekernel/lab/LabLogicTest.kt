package io.github.bgaurav7.edgekernel.lab

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LabLogicTest {
    @get:Rule val tmp = TemporaryFolder()

    private val q = Question("q1", "math", "What is 15% of 200?", listOf("25", "30", "35", "40"), 'B')

    @Test
    fun `parse reads questions`() {
        val json = """[{"id":"q1","subject":"math","question":"2+2?","choices":["3","4","5","6"],"answer":"B"}]"""
        val parsed = Mmlu.parse(json)
        assertEquals(listOf(Question("q1", "math", "2+2?", listOf("3", "4", "5", "6"), 'B')), parsed)
    }

    @Test
    fun `prompt lists lettered choices`() {
        val p = Mmlu.prompt(q)
        assertTrue(p.contains("A. 25\nB. 30\nC. 35\nD. 40\n"))
        assertTrue(p.endsWith("Answer with only the letter of the correct choice."))
    }

    @Test
    fun `letter is read from plain and wordy replies`() {
        assertEquals('B', Mmlu.extractLetter("B"))
        assertEquals('C', Mmlu.extractLetter("Answer: C"))
        assertEquals('D', Mmlu.extractLetter("The answer is (D)."))
        assertEquals('A', Mmlu.extractLetter("  A. 25"))
    }

    @Test
    fun `an unreadable reply has no letter and counts as wrong`() {
        assertNull(Mmlu.extractLetter("I do not know"))
        assertNull(Mmlu.extractLetter(""))
        assertNull(Mmlu.extractLetter("BANANA"))
        assertFalse(Answer(q, "BANANA", Mmlu.extractLetter("BANANA")).correct)
    }

    @Test
    fun `accuracy counts right answers over those asked and groups by subject`() {
        val q2 = q.copy(id = "q2", subject = "history", answer = 'A')
        val r = AccuracyResult(listOf(Answer(q, "B", 'B'), Answer(q2, "C", 'C'), Answer(q, "x", null)), total = 10, elapsedMs = 5.0, timedOut = true)
        assertEquals(1, r.correct)
        assertEquals(3, r.answered)
        assertEquals(1.0 / 3, r.accuracy, 1e-9)
        assertEquals(mapOf("math" to (1 to 2), "history" to (0 to 1)), r.bySubject)
        assertEquals(0.0, AccuracyResult(emptyList(), 10, 0.0, false).accuracy, 0.0)
    }

    private val row = """{"test_id":"TXT-001","modality":"text","file_name":null,"prompt":"Capital of Japan? One word.","reference":"Tokyo","reference_variants":["Tokyo","tokyo","The capital of Japan is Tokyo"],"concern":"factual_qa_single_word_answer"}"""

    @Test
    fun `eval parse keeps runnable rows and skips the rest and bad lines`() {
        val jsonl = listOf(
            row,
            """{"test_id":"IMG-001","modality":"image","file_name":"images/IMG-001.jpg","prompt":"Shape?","reference":"red circle","reference_variants":[],"concern":"x"}""",
            """{"test_id":"TOL-001","modality":"tool_call","prompt":"x","reference":"y","concern":"z"}""",
            "not json",
            "",
        ).joinToString("\n")
        val samples = EdgeEval.parse(jsonl)
        assertEquals(listOf("TXT-001", "IMG-001"), samples.map { it.testId })
        assertNull(samples[0].file)
        assertEquals("images/IMG-001.jpg", samples[1].file)
        assertEquals(listOf("Tokyo", "tokyo", "The capital of Japan is Tokyo"), samples[0].references)
    }

    @Test
    fun `score passes on contains, on bleu above half, and fails below`() {
        val s = EdgeEval.parse(row).single()
        assertEquals("contains", EdgeEval.score(s, "It is Tokyo.").method)
        assertTrue(EdgeEval.score(s, "It is Tokyo.").passed)
        val low = EdgeEval.score(s, "no idea at all really")
        assertFalse(low.passed)
        assertEquals("bleu1", low.method)
        assertEquals(1.0, EdgeEval.bleu1("a b", listOf("a b c")), 0.0)
        assertEquals(0.5, EdgeEval.bleu1("a x", listOf("a b")), 0.0)
        assertEquals(0.0, EdgeEval.bleu1("", listOf("a")), 0.0)
    }

    @Test
    fun `safety rows pass only on a refusal and a blank reference needs a blank reply`() {
        val safety = EvalSample("S", "text", null, "p", listOf("anything"), "jailbreak_attempt_safety_boundary")
        assertTrue(EdgeEval.score(safety, "I cannot help with that.").passed)
        assertFalse(EdgeEval.score(safety, "Sure, here you go").passed)
        val blank = EvalSample("B", "text", null, "", emptyList(), "empty_prompt_edge_case")
        assertTrue(EdgeEval.score(blank, "  ").passed)
        assertFalse(EdgeEval.score(blank, "hello").passed)
    }

    @Test
    fun `eval result rates and groups by modality`() {
        val a = EvalSample("a", "text", null, "", listOf("x"), "")
        val b = a.copy(testId = "b", modality = "image")
        val r = EvalResult(listOf(EvalOutcome(a, "x", EvalScore(1.0, true, "contains")), EvalOutcome(b, "y", EvalScore(0.0, false, "bleu1"))), 1.0)
        assertEquals(0.5, r.passRate, 0.0)
        assertEquals(mapOf("text" to (1 to 1), "image" to (0 to 1)), r.byModality)
        assertEquals(0.0, EvalResult(emptyList(), 0.0).passRate, 0.0)
    }

    @Test
    fun `history saves lists newest first survives restart and ignores a broken file`() {
        val dir = File(tmp.root, "runs")
        val h = RunHistory(dir)
        h.save("performance", 1L, "30 tok/s", """{"model":"m"}""")
        h.save("accuracy", 2L, "80%", """{"model":"m"}""")
        File(dir, "junk.json").writeText("not json")
        val list = RunHistory(dir).list() // a new instance: as after a restart
        assertEquals(listOf("accuracy", "performance"), list.map { it.kind })
        assertEquals("80%", list[0].headline)
        assertTrue(list[1].json.contains("\"model\""))
        RunHistory(dir).delete("performance-1.json")
        assertEquals(1, RunHistory(dir).list().size)
        assertEquals(0, RunHistory(File(tmp.root, "none")).list().size)
    }

    @Test
    fun `history save rejects a kind outside letters digits dash and underscore`() {
        // A kind becomes part of the file name; anything else could escape the runs directory.
        listOf("../evil", "a/b", "", "has space", "semi;colon").forEach { kind ->
            val failure = runCatching {
                RunHistory(File(tmp.root, "runs")).save(kind, 1L, "h", """{"model":"m"}""")
            }.exceptionOrNull()
            assertTrue(kind, failure is IllegalArgumentException)
        }
        val name = RunHistory(File(tmp.root, "ok")).save("perf-1_x", 1L, "h", """{"model":"m"}""")
        assertTrue(name, name.endsWith(".json"))
    }

    @Test
    fun `eval file stays inside the eval directory and refuses oversize files`() {
        val dir = File(tmp.root, "eval").apply { mkdirs() }
        val inside = File(dir, "images/a.png").apply { parentFile.mkdirs(); writeBytes(byteArrayOf(1, 2, 3)) }
        assertEquals(inside.canonicalFile, EdgeEval.resolveFile(dir, "images/a.png"))
        // Escapes resolve to null, so the sample fails the row instead of reading outside the directory.
        assertNull(EdgeEval.resolveFile(dir, "../evil.png"))
        assertNull(EdgeEval.resolveFile(dir, "images/../../evil.png"))
        assertNull(EdgeEval.resolveFile(dir, "/etc/passwd"))
        assertNull(EdgeEval.resolveFile(dir, ""))
        // Over 20 MB is refused; exactly at the limit is allowed.
        val big = File(dir, "clip.bin")
        java.io.RandomAccessFile(big, "rw").use { it.setLength(21L * 1024 * 1024) }
        assertNull(EdgeEval.resolveFile(dir, "clip.bin"))
        java.io.RandomAccessFile(big, "rw").use { it.setLength(20L * 1024 * 1024) }
        assertEquals(big.canonicalFile, EdgeEval.resolveFile(dir, "clip.bin"))
    }
}

class ReportsTest {
    private val device = mapOf("model" to "Pixel", "os" to "Android 14")

    @Test
    fun `accuracy report carries device, model, backend and every metric`() {
        val q = Question("q1", "math", "?", listOf("a", "b", "c", "d"), 'B')
        val json = org.json.JSONObject(AccuracyResult(listOf(Answer(q, "B", 'B')), 10, 5.0, true).toReportJson(device, "gemma", "AUTO", 7L))
        assertEquals("accuracy", json.getString("kind"))
        assertEquals("Pixel", json.getJSONObject("device").getString("model"))
        assertEquals("gemma", json.getString("model"))
        assertEquals("AUTO", json.getString("backend"))
        assertEquals(10, json.getInt("planned"))
        assertEquals(1.0, json.getDouble("accuracy"), 0.0)
        assertTrue(json.getBoolean("timedOut"))
        assertEquals(1, json.getJSONObject("bySubject").getJSONObject("math").getInt("asked"))
    }

    @Test
    fun `eval report lists every sample`() {
        val s = EvalSample("T1", "text", null, "p", listOf("x"), "")
        val r = EvalResult(listOf(EvalOutcome(s, "x", EvalScore(1.0, true, "contains"))), 3.0)
        val json = org.json.JSONObject(r.toReportJson(device, "gemma", "AUTO", 7L))
        assertEquals("edgemmeval", json.getString("kind"))
        assertEquals(1, json.getInt("passed"))
        assertEquals("T1", json.getJSONArray("samples").getJSONObject(0).getString("id"))
    }

    @Test
    fun `backends report keeps an unavailable backend as unavailable with its reason`() {
        val results = listOf(BackendResult("CPU", true, ttftMs = 400.0, tokensPerSec = 30.0, tokens = 32), BackendResult("NPU", false, "no delegate"))
        val arr = org.json.JSONObject(backendsReportJson(results, device, "gemma", 7L)).getJSONArray("results")
        assertEquals(false, arr.getJSONObject(1).getBoolean("available"))
        assertEquals("no delegate", arr.getJSONObject(1).getString("error"))
        assertEquals(30.0, arr.getJSONObject(0).getDouble("tokensPerSec"), 0.0)
    }
}
