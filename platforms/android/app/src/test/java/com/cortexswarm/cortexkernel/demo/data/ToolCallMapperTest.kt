package com.cortexswarm.cortexkernel.demo.data

import com.cortexswarm.cortexkernel.connectors.ToolCall
import com.cortexswarm.cortexkernel.demo.data.repository.ResponseParser
import com.cortexswarm.cortexkernel.demo.data.repository.ToolCallMapper
import com.cortexswarm.cortexkernel.planning.ToolCallRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCallMapperTest {

    @Test
    fun `maps tool call records with timing split`() {
        val records = listOf(
            ToolCallRecord(
                call = ToolCall("1", "Echo.echo", mapOf("text" to "hi")),
                result = "hi",
            ),
        )
        val mapped = ToolCallMapper.map(records, totalMs = 100)
        assertEquals("Echo", mapped[0].pluginName)
        assertEquals("echo", mapped[0].functionName)
        assertEquals(100, mapped[0].durationMs)
        assertTrue(mapped[0].success)
    }

    @Test
    fun `extracts thinking block from response`() {
        val (visible, thinking) = ResponseParser.extractThinking(
            "[[thinking]]Reasoning here[[/thinking]] Answer text",
        )
        assertEquals("Answer text", visible)
        assertEquals("Reasoning here", thinking)
    }

    @Test
    fun `no thinking when marker absent`() {
        val (visible, thinking) = ResponseParser.extractThinking("Plain answer")
        assertEquals("Plain answer", visible)
        assertNull(thinking)
    }
}
