package com.cortexswarm.cortexkernel.demo.data.repository

import com.cortexswarm.cortexkernel.planning.ToolCallRecord

internal object ToolCallMapper {
    fun map(records: List<ToolCallRecord>, totalMs: Long): List<ToolCallRecord> {
        // In this architecture, ToolCallRecord is the source of truth from SDK.
        // UI mapping happens in the presentation layer via .toUiModel().
        return records
    }
}
