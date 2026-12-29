package io.github.bgaurav7.edgekernel.planning

import io.github.bgaurav7.edgekernel.connectors.ToolCall
import io.github.bgaurav7.edgekernel.connectors.ToolCallChunk
import org.json.JSONObject

/**
 * Incrementally assembles [ToolCallChunk] fragments into complete [ToolCall] objects.
 */
class ToolCallChunkAssembler {
    private val partials = mutableMapOf<Int, PartialToolCall>()

    private class PartialToolCall {
        var id: String? = null
        var name: String? = null
        val arguments = StringBuilder()
    }

    fun processChunk(chunk: ToolCallChunk): List<ToolCall> {
        val partial = partials.getOrPut(chunk.index) { PartialToolCall() }
        if (chunk.id != null) partial.id = chunk.id
        if (chunk.name != null) partial.name = chunk.name
        partial.arguments.append(chunk.argumentsDelta)
        return getAssembledCalls()
    }

    fun getAssembledCalls(): List<ToolCall> =
        partials.entries.sortedBy { it.key }.map { (_, p) ->
            ToolCall(id = p.id ?: "", name = p.name ?: "", arguments = emptyMap())
        }
    
    fun finalizeInference(): List<ToolCall> =
        partials.entries.sortedBy { it.key }.map { (_, p) ->
            ToolCall(id = p.id ?: "", name = p.name ?: "", arguments = parseArguments(p.arguments.toString()))
        }

    private fun parseArguments(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        return try {
            val obj = JSONObject(json)
            val map = mutableMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = if (obj.isNull(k)) {
                    "null"
                } else {
                    when (val v = obj.get(k)) {
                        is String -> v
                        else -> v.toString()
                    }
                }
            }
            map
        } catch (e: Exception) { emptyMap() }
    }
}
