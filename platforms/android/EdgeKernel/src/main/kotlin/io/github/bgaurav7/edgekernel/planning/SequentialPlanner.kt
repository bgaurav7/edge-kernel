package io.github.bgaurav7.edgekernel.planning

import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.agents.AgentInvokeOptions
import io.github.bgaurav7.edgekernel.agents.ChatCompletionAgent
import io.github.bgaurav7.edgekernel.connectors.ExecutionSettingsDefaults
import io.github.bgaurav7.edgekernel.connectors.ToolCall
import io.github.bgaurav7.edgekernel.connectors.schemaDecoding
import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import io.github.bgaurav7.edgekernel.plugins.PluginRegistry
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Asks the model for a plan as structured JSON (ordered tool steps), then runs the steps through
 * the same tool path as chat, so [io.github.bgaurav7.edgekernel.plugins.FunctionFilter]s apply.
 *
 * The model picks the tools, so [approve] is required: it is asked before each step, and a refused
 * step does not run and ends the plan.
 *
 * A plan is checked as a whole before anything runs: valid JSON, at most [maxSteps] steps, every
 * tool registered. Running stops at the first error. No nested plans: a step is one tool call.
 */
class SequentialPlanner(
    private val kernel: Kernel,
    val maxSteps: Int = DEFAULT_MAX_STEPS,
    private val approve: (PlanStep) -> Boolean,
) : Planner {

    override fun createPlan(goal: String): Plan {
        val settings = ExecutionSettingsDefaults.`default`()
        settings.constrainedDecoding = schemaDecoding(PLAN_SCHEMA)
        // An empty registry: the model must answer with the plan, not call tools itself.
        val reply = ChatCompletionAgent(kernel, name = "Planner", instructions = instructions())
            .invoke("Goal: $goal", AgentInvokeOptions(settings), plugins = PluginRegistry())
        val error = reply.result.metadata["error"]
        if (reply.text.isEmpty() && error != null) throw PlanningException("The model could not make a plan: $error")
        return try {
            parsePlan(goal, reply.text)
        } catch (e: PlanningException) {
            throw PlanningException("${e.message} Model said: ${reply.text.take(400)}")
        }
    }

    /** Runs the steps in order through the function filters; stops after the first error. */
    fun run(plan: Plan): PlanOutcome {
        validate(plan) // a hand-built plan gets the same checks as a model's
        val results = mutableListOf<PlanStepResult>()
        for ((i, step) in plan.steps.withIndex()) {
            val rawResult = if (!approve(step)) {
                FunctionResult.Error("not approved")
            } else {
                invokeToolWithFilters(
                    ToolCall("plan-${i + 1}", step.tool, step.arguments),
                    kernel.plugins,
                    kernel.functionFilters,
                )
            }
            val result = when (rawResult) {
                is FunctionResult.Success -> FunctionResult.Success(truncateToolResult(rawResult.value))
                is FunctionResult.Error -> FunctionResult.Error(truncateToolResult(rawResult.message), rawResult.cause)
            }
            results += PlanStepResult(step, result)
            if (result is FunctionResult.Error) break
        }
        return PlanOutcome(plan, results)
    }

    fun createAndRun(goal: String): PlanOutcome = run(createPlan(goal))

    internal fun parsePlan(goal: String, json: String): Plan {
        val steps = try {
            val array = JSONObject(json).getJSONArray("steps")
            (0 until array.length()).map { i ->
                val step = array.getJSONObject(i)
                val args = step.optJSONArray("arguments") ?: JSONArray()
                PlanStep(
                    tool = step.requireString("tool"),
                    arguments = (0 until args.length()).associate { j ->
                        val pair = args.getJSONObject(j)
                        pair.requireString("name") to pair.argString("value")
                    },
                )
            }
        } catch (e: JSONException) {
            throw PlanningException("The plan is not valid JSON in the expected shape: ${e.message}")
        }
        return Plan(goal, steps).also(::validate)
    }

    /** Checks the whole plan before any step runs. */
    private fun validate(plan: Plan) {
        val steps = plan.steps
        if (steps.isEmpty()) throw PlanningException("The plan has no steps.")
        if (steps.size > maxSteps) throw PlanningException("The plan has ${steps.size} steps; the limit is $maxSteps.")
        for (step in steps) {
            val (plugin, function) = parseToolName(step.tool)
            val meta = kernel.plugins.getFunction(plugin, function)?.metadata
                ?: throw PlanningException("The plan uses an unknown tool '${step.tool}'.")
            val known = meta.parameters.map { it.name }.toSet()
            step.arguments.keys.firstOrNull { it !in known }?.let {
                throw PlanningException("'${step.tool}' has no argument '$it'.")
            }
            meta.parameters.firstOrNull { it.isRequired && it.name !in step.arguments }?.let {
                throw PlanningException("'${step.tool}' needs the argument '${it.name}'.")
            }
        }
    }

    private fun JSONObject.requireString(key: String): String =
        get(key) as? String ?: throw JSONException("'$key' is not a string")

    // Argument values may be strings, numbers or booleans; all become strings the same way on
    // both platforms (integer 5 -> "5", true -> "true"). Objects, arrays and null are rejected.
    private fun JSONObject.argString(key: String): String {
        if (isNull(key)) throw JSONException("'$key' is null")
        return when (val value = get(key)) {
            is String -> value
            is Boolean -> value.toString()
            is Number -> {
                val d = value.toDouble()
                if (!d.isInfinite() && d == kotlin.math.floor(d) && kotlin.math.abs(d) < 9e15) {
                    value.toLong().toString()
                } else {
                    value.toString()
                }
            }
            else -> throw JSONException("'$key' is not a string, number or boolean")
        }
    }

    private fun instructions(): String {
        val tools = kernel.plugins.allFunctions().joinToString("\n") { f ->
            val params = f.parameters.joinToString(", ") { it.name }
            "- ${f.fullyQualifiedName}($params): ${f.description}"
        }
        return "Make a plan of at most $maxSteps steps to reach the goal. Use only these tools, " +
            "by their exact names. Give each tool's \"arguments\" as a list of name and value pairs (empty if none). " +
            "Example: {\"steps\":[{\"tool\":\"Plugin.name\",\"arguments\":[{\"name\":\"text\",\"value\":\"abc\"}]}]}\n$tools"
    }

    companion object {
        const val DEFAULT_MAX_STEPS = 5

        const val PLAN_SCHEMA = """{"type":"object","properties":{"steps":{"type":"array","items":{"type":"object","properties":{"tool":{"type":"string"},"arguments":{"type":"array","items":{"type":"object","properties":{"name":{"type":"string"},"value":{"type":"string"}},"required":["name","value"]}}},"required":["tool","arguments"]}}},"required":["steps"]}"""
    }
}
