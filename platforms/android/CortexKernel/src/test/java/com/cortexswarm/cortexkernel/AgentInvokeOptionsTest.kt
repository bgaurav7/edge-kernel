package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ConstraintType
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ToolChoiceMode
import com.cortexswarm.cortexkernel.connectors.jsonDecoding
import com.cortexswarm.cortexkernel.connectors.schemaDecoding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AgentInvokeOptionsTest {

    @Test
    fun `withAutoToolChoice sets AUTO mode`() {
        val options = AgentInvokeOptions().withAutoToolChoice()
        assertEquals(ToolChoiceMode.AUTO, options.executionSettings.toolChoice?.mode)
    }

    @Test
    fun `withNoToolChoice sets NONE mode`() {
        val options = AgentInvokeOptions().withNoToolChoice()
        assertEquals(ToolChoiceMode.NONE, options.executionSettings.toolChoice?.mode)
    }

    @Test
    fun `withSpecificTool sets REQUIRED mode and name`() {
        val options = AgentInvokeOptions().withSpecificTool("weather")
        assertEquals(ToolChoiceMode.REQUIRED, options.executionSettings.toolChoice?.mode)
        assertEquals("weather", options.executionSettings.toolChoice?.forcedToolName)
    }

    @Test
    fun `constrained decoding can be set on settings`() {
        val options = AgentInvokeOptions()
        options.executionSettings.constrainedDecoding = jsonDecoding()
        assertEquals(ConstraintType.JSON_SCHEMA, options.executionSettings.constrainedDecoding?.type)
        assertEquals("{}", options.executionSettings.constrainedDecoding?.constraint)
    }

    @Test
    fun `schema decoding can be set on settings`() {
        val options = AgentInvokeOptions()
        options.executionSettings.constrainedDecoding = schemaDecoding("{\"type\":\"object\"}")
        assertEquals(ConstraintType.JSON_SCHEMA, options.executionSettings.constrainedDecoding?.type)
        assertEquals("{\"type\":\"object\"}", options.executionSettings.constrainedDecoding?.constraint)
    }
}
