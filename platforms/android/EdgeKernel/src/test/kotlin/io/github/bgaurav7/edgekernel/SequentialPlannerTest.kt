package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.connectors.makeInferenceResult
import io.github.bgaurav7.edgekernel.planning.Plan
import io.github.bgaurav7.edgekernel.planning.PlanStep
import io.github.bgaurav7.edgekernel.planning.PlanningException
import io.github.bgaurav7.edgekernel.planning.SequentialPlanner
import io.github.bgaurav7.edgekernel.plugins.FunctionFilter
import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import io.github.bgaurav7.edgekernel.plugins.KernelParameterMetadata
import io.github.bgaurav7.edgekernel.plugins.Plugin
import io.github.bgaurav7.edgekernel.plugins.kernelFunction
import io.github.bgaurav7.edgekernel.testing.ScriptedChatConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SequentialPlannerTest {
    private val ran = mutableListOf<String>()
    private val refused = mutableSetOf<String>()
    private val filtered = mutableListOf<String>()

    private fun plugin() = Plugin.builder("Note", "Notes")
        .addFunction(kernelFunction("add", "Adds a note", listOf(KernelParameterMetadata("text", "The note", true))) { a ->
            ran += "add:${a["text"]}"; FunctionResult.Success("added")
        })
        .addFunction(kernelFunction("fail", "Always fails") { ran += "fail"; FunctionResult.Error("boom") })
        .build()

    private fun planner(planJson: String, maxSteps: Int = 5): SequentialPlanner {
        val kernel = Kernel.builder()
            .withChatCompletion(ScriptedChatConnector(makeInferenceResult(text = planJson)))
            .withPlugin(plugin())
            .withFunctionFilter(FunctionFilter { call, next -> filtered += call.name; next(call) })
            .build()
        return SequentialPlanner(kernel, maxSteps) { it.tool !in refused }
    }

    private fun step(tool: String, text: String = "x") =
        """{"tool":"$tool","arguments":[{"name":"text","value":"$text"}]}"""

    @Test
    fun `a 3-step plan runs in order through the function filters`() {
        val p = planner("""{"steps":[${step("Note.add", "1")},${step("Note.add", "2")},${step("Note.add", "3")}]}""")

        val outcome = p.createAndRun("write three notes")

        assertEquals(listOf("add:1", "add:2", "add:3"), ran)
        assertEquals(listOf("Note.add", "Note.add", "Note.add"), filtered)
        assertEquals(3, outcome.results.size)
        assertTrue(!outcome.failed)
    }

    @Test
    fun `running stops at the first error`() {
        val p = planner("""{"steps":[${step("Note.add")},{"tool":"Note.fail"},${step("Note.add")}]}""")

        val outcome = p.createAndRun("g")

        assertEquals(listOf("add:x", "fail"), ran)
        assertTrue(outcome.failed)
    }

    @Test
    fun `broken JSON, an unknown tool or too many steps run nothing`() {
        listOf(
            "not json",
            """{"steps":[${step("Note.nope")}]}""",
            """{"steps":[${step("Note.add")},${step("Note.add")}]}""",
            """{"steps":[]}""",
        ).forEach { json ->
            assertThrows(PlanningException::class.java) { planner(json, maxSteps = 1).createAndRun("g") }
        }
        assertTrue(ran.isEmpty())
    }

    @Test
    fun `a later step with a missing or unknown argument stops the plan before any step runs`() {
        listOf(
            """{"steps":[${step("Note.add")},{"tool":"Note.add"}]}""",
            """{"steps":[${step("Note.add")},{"tool":"Note.add","arguments":[{"name":"nope","value":"v"}]}]}""",
            """{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":[1]}]}]}""",
            """{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":{"v":1}}]}]}""",
            """{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":null}]}]}""",
        ).forEach { json ->
            assertThrows(PlanningException::class.java) { planner(json).createAndRun("g") }
        }
        assertTrue(ran.isEmpty())
    }

    @Test
    fun `number and boolean argument values become strings`() {
        val p = planner("""{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":5}]}]}""")
        p.createAndRun("g")
        assertEquals(listOf("add:5"), ran)

        ran.clear()
        val q = planner("""{"steps":[{"tool":"Note.add","arguments":[{"name":"text","value":true}]}]}""")
        q.createAndRun("g")
        assertEquals(listOf("add:true"), ran)
    }

    @Test
    fun `a hand-built plan is checked before it runs`() {
        val p = planner("""{"steps":[]}""", maxSteps = 2)

        assertThrows(PlanningException::class.java) { p.run(Plan("g", List(3) { PlanStep("Note.add", mapOf("text" to "x")) })) }
        assertThrows(PlanningException::class.java) { p.run(Plan("g", listOf(PlanStep("Note.nope")))) }
        assertTrue(ran.isEmpty())
    }

    @Test
    fun `a refused step does not run and ends the plan`() {
        refused += "Note.fail"
        val p = planner("""{"steps":[${step("Note.add")},{"tool":"Note.fail"},${step("Note.add")}]}""")

        val outcome = p.createAndRun("g")

        assertEquals(listOf("add:x"), ran)
        assertEquals(listOf("Note.add"), filtered)
        assertTrue(outcome.failed)
    }
}
