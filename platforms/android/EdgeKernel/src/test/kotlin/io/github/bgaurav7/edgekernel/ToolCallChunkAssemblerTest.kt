package io.github.bgaurav7.edgekernel

import io.github.bgaurav7.edgekernel.connectors.ToolCallChunk
import io.github.bgaurav7.edgekernel.planning.ToolCallChunkAssembler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCallChunkAssemblerTest {

    private fun chunk(
        index: Int,
        id: String? = null,
        name: String? = null,
        args: String = "",
    ): ToolCallChunk = ToolCallChunk(index, args).apply {
        this.id = id
        this.name = name
    }

    @Test
    fun `single complete chunk finalizes one tool call`() {
        val assembler = ToolCallChunkAssembler()
        assembler.processChunk(
            chunk(0, "call_1", "getWeather", "{\"city\":\"Mumbai\"}"),
        )
        val finalized = assembler.finalizeInference()
        assertEquals(1, finalized.size)
        assertEquals("call_1", finalized[0].id)
        assertEquals("getWeather", finalized[0].name)
        assertEquals("Mumbai", finalized[0].arguments["city"])
    }

    @Test
    fun `multi-chunk arguments are concatenated`() {
        val assembler = ToolCallChunkAssembler()
        assembler.processChunk(chunk(0, "call_1", "getWeather", "{\"city\":"))
        assembler.processChunk(chunk(0, null, null, "\"Mumbai\"}"))
        val finalized = assembler.finalizeInference()
        assertEquals(1, finalized.size)
        assertEquals("Mumbai", finalized[0].arguments["city"])
    }

    @Test
    fun `interleaved tool calls finalize in index order`() {
        val assembler = ToolCallChunkAssembler()
        assembler.processChunk(chunk(0, "c0", "fnA", "{\"a\":"))
        assembler.processChunk(chunk(1, "c1", "fnB", "{\"b\":"))
        assembler.processChunk(chunk(0, null, null, "\"1\"}"))
        assembler.processChunk(chunk(1, null, null, "\"2\"}"))
        val finalized = assembler.finalizeInference()
        assertEquals(2, finalized.size)
        assertEquals("fnA", finalized[0].name)
        assertEquals("1", finalized[0].arguments["a"])
        assertEquals("fnB", finalized[1].name)
        assertEquals("2", finalized[1].arguments["b"])
    }

    @Test
    fun `invalid JSON yields empty arguments without throwing`() {
        val assembler = ToolCallChunkAssembler()
        assembler.processChunk(chunk(0, "c0", "fn", "{not valid json"))
        val finalized = assembler.finalizeInference()
        assertEquals(1, finalized.size)
        assertTrue(finalized[0].arguments.isEmpty())
    }

    @Test
    fun `mixed JSON value types parse to strings`() {
        val assembler = ToolCallChunkAssembler()
        assembler.processChunk(
            chunk(
                0,
                "c0",
                "fn",
                "{\"q\":\"a, b: c\",\"n\":1.5,\"b\":true,\"o\":{\"x\":[1,2]},\"s\":\"say \\\"hi\\\" é\"}",
            ),
        )
        val finalized = assembler.finalizeInference()
        assertEquals(1, finalized.size)
        val args = finalized[0].arguments
        assertEquals(5, args.size)
        assertEquals("a, b: c", args["q"])
        assertEquals("1.5", args["n"])
        assertEquals("true", args["b"])
        assertEquals("{\"x\":[1,2]}", args["o"])
        assertEquals("say \"hi\" é", args["s"])
    }

    @Test
    fun `null and false values parse to compact text`() {
        val assembler = ToolCallChunkAssembler()
        assembler.processChunk(chunk(0, "c0", "fn", "{\"n\":null,\"f\":false,\"a\":[1,2]}"))
        val args = assembler.finalizeInference()[0].arguments
        assertEquals("null", args["n"])
        assertEquals("false", args["f"])
        assertEquals("[1,2]", args["a"])
    }

    @Test
    fun `top-level scalar JSON yields empty arguments`() {
        listOf("\"just a string\"", "1.5", "true", "null").forEach { input ->
            val assembler = ToolCallChunkAssembler()
            assembler.processChunk(chunk(0, "c0", "fn", input))
            val finalized = assembler.finalizeInference()
            assertEquals(1, finalized.size)
            assertTrue("input $input should yield empty map", finalized[0].arguments.isEmpty())
        }
    }

    @Test
    fun `non-object JSON yields empty arguments`() {
        val assembler = ToolCallChunkAssembler()
        assembler.processChunk(chunk(0, "c0", "fn", "[1]"))
        val finalized = assembler.finalizeInference()
        assertEquals(1, finalized.size)
        assertTrue(finalized[0].arguments.isEmpty())
    }

    @Test
    fun `getAssembledCalls preview has id and name but empty args`() {
        val assembler = ToolCallChunkAssembler()
        assembler.processChunk(chunk(0, "call_1", "getWeather", "{\"city\":\"Mumbai\"}"))
        val preview = assembler.getAssembledCalls()
        assertEquals(1, preview.size)
        assertEquals("call_1", preview[0].id)
        assertEquals("getWeather", preview[0].name)
        assertTrue(preview[0].arguments.isEmpty())
        assertEquals("Mumbai", assembler.finalizeInference()[0].arguments["city"])
    }
}
