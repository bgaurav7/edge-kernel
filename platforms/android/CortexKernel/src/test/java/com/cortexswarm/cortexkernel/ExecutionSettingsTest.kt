package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.connectors.ConstrainedDecoding
import com.cortexswarm.cortexkernel.connectors.ConstraintType
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.ToolChoice
import com.cortexswarm.cortexkernel.connectors.ToolChoiceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ExecutionSettingsTest {

    @Test
    fun `ExecutionSettings factory preserves all fields`() {
        val toolChoice = ToolChoice(ToolChoiceMode.REQUIRED)
        toolChoice.forcedToolName = "myTool"
        val constraint = ConstrainedDecoding(ConstraintType.JSON_SCHEMA, "{}")
        
        val settings = ExecutionSettings(
            temperature = 0.7,
            maxTokens = 100,
            topP = 0.9,
            enableThinking = true,
            toolChoice = toolChoice,
            constrainedDecoding = constraint,
            stopSequences = listOf("END"),
            candidateCount = 1
        )

        assertEquals(0.7f, settings.temperature)
        assertEquals(100, settings.maxTokens)
        assertEquals(0.9f, settings.topP)
        assertEquals(true, settings.enableThinking)
        assertEquals(toolChoice, settings.toolChoice)
        assertEquals(constraint, settings.constrainedDecoding)
        assertEquals(listOf("END"), settings.stopSequences)
        assertEquals(1, settings.candidateCount)
    }
}
