package com.cortexswarm.cortexkernel.demo.data.repository

import com.cortexswarm.cortexkernel.demo.domain.models.ToolCallTimelineEntry
import com.cortexswarm.cortexkernel.planning.ToolCallRecord

internal object ToolCallMapper {
    fun map(records: List<ToolCallRecord>, totalMs: Long): List<ToolCallTimelineEntry> {
        if (records.isEmpty()) return emptyList()
        val perCallMs = (totalMs / records.size).coerceAtLeast(1L)
        return records.map { record ->
            val dot = record.call.name.indexOf('.')
            val pluginName = if (dot >= 0) record.call.name.substring(0, dot) else record.call.name
            val functionName = if (dot >= 0) record.call.name.substring(dot + 1) else record.call.name
            val isError = record.result.startsWith("Error:")
            ToolCallTimelineEntry(
                id = record.call.id,
                pluginName = pluginName,
                functionName = functionName,
                arguments = record.call.arguments,
                result = record.result,
                durationMs = perCallMs,
                success = !isError,
            )
        }
    }
}
