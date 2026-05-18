package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.plugins.FunctionInvocationException
import com.cortexswarm.cortexkernel.plugins.FunctionNotFoundException
import com.cortexswarm.cortexkernel.plugins.FunctionResult
import com.cortexswarm.cortexkernel.plugins.KernelFunctionMetadata
import com.cortexswarm.cortexkernel.plugins.KernelParameterMetadata
import com.cortexswarm.cortexkernel.plugins.Plugin
import com.cortexswarm.cortexkernel.plugins.PluginNotFoundException
import com.cortexswarm.cortexkernel.plugins.PluginRegistry
import com.cortexswarm.cortexkernel.plugins.kernelFunction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginTest {

    // ── Helpers ───────────────────────────────────────────────────────────

    private fun echoPlugin(name: String = "Echo") = Plugin.builder(name)
        .addFunction(kernelFunction(
            name = "echo",
            description = "Echoes input",
            parameters = listOf(KernelParameterMetadata("text", "Input text")),
        ) { args -> FunctionResult.Success(args["text"] ?: "") })
        .addFunction(kernelFunction(
            name = "reverse",
            description = "Reverses input",
        ) { args -> FunctionResult.Success((args["text"] ?: "").reversed()) })
        .build()

    // ── KernelParameterMetadata ───────────────────────────────────────────

    @Test
    fun `KernelParameterMetadata stores fields`() {
        val p = KernelParameterMetadata("text", "Some text", isRequired = false)
        assertEquals("text", p.name)
        assertEquals("Some text", p.description)
        assertFalse(p.isRequired)
    }

    @Test
    fun `KernelParameterMetadata defaults isRequired to true`() {
        assertTrue(KernelParameterMetadata("x").isRequired)
    }

    // ── KernelFunctionMetadata ────────────────────────────────────────────

    @Test
    fun `KernelFunctionMetadata builds fullyQualifiedName`() {
        val meta = KernelFunctionMetadata("Weather", "getForecast", "Returns forecast")
        assertEquals("Weather.getForecast", meta.fullyQualifiedName)
    }

    // ── Plugin / KernelFunctionDefinition ─────────────────────────────────

    @Test
    fun `Plugin stores name and description`() {
        val plugin = Plugin.builder("Weather", "Provides weather data").build()
        assertEquals("Weather", plugin.name)
        assertEquals("Provides weather data", plugin.description)
    }

    @Test
    fun `Plugin registers functions by name`() {
        val plugin = echoPlugin()
        assertNotNull(plugin.functions["echo"])
        assertNotNull(plugin.functions["reverse"])
    }

    @Test
    fun `addFunction stamps pluginName onto metadata`() {
        val plugin = echoPlugin("MyPlugin")
        assertEquals("MyPlugin", plugin.functions["echo"]?.metadata?.pluginName)
    }

    @Test
    fun `kernelFunction builder creates invokable definition`() {
        val fn = kernelFunction("greet", "Says hello") { args ->
            FunctionResult.Success("Hello, ${args["name"] ?: "World"}!")
        }
        val result = fn.invoke(mapOf("name" to "Alice"))
        assertTrue(result is FunctionResult.Success)
        assertEquals("Hello, Alice!", (result as FunctionResult.Success).value)
    }

    // ── FunctionResult ────────────────────────────────────────────────────

    @Test
    fun `FunctionResult Success isSuccess and getOrNull`() {
        val r = FunctionResult.Success("ok")
        assertTrue(r.isSuccess)
        assertEquals("ok", r.getOrNull())
    }

    @Test
    fun `FunctionResult Error isSuccess false and getOrNull null`() {
        val r = FunctionResult.Error("oops")
        assertFalse(r.isSuccess)
        assertNull(r.getOrNull())
    }

    @Test
    fun `FunctionResult Success getOrThrow returns value`() {
        assertEquals("hello", FunctionResult.Success("hello").getOrThrow())
    }

    @Test(expected = FunctionInvocationException::class)
    fun `FunctionResult Error getOrThrow throws`() {
        FunctionResult.Error("bad").getOrThrow()
    }

    @Test
    fun `FunctionResult toString shows value or error`() {
        assertEquals("hi", FunctionResult.Success("hi").toString())
        assertEquals("Error: bad", FunctionResult.Error("bad").toString())
    }

    // ── FunctionResult factory helpers ────────────────────────────────────

    @Test
    fun `FunctionResult success factory returns Success`() {
        val r = FunctionResult.success("ok")
        assertTrue(r is FunctionResult.Success)
        assertEquals("ok", (r as FunctionResult.Success).value)
    }

    @Test
    fun `FunctionResult failure factory returns Error`() {
        val r = FunctionResult.failure("bad input")
        assertTrue(r is FunctionResult.Error)
        assertEquals("bad input", (r as FunctionResult.Error).message)
    }

    @Test
    fun `FunctionResult failure factory with cause stores cause`() {
        val cause = IllegalArgumentException("root")
        val r = FunctionResult.failure("wrapped", cause) as FunctionResult.Error
        assertEquals(cause, r.cause)
    }

    @Test
    fun `FunctionResult failure isSuccess is false`() {
        assertFalse(FunctionResult.failure("err").isSuccess)
    }

    // ── PluginRegistry ────────────────────────────────────────────────────

    @Test
    fun `PluginRegistry starts empty`() {
        assertTrue(PluginRegistry().isEmpty)
    }

    @Test
    fun `PluginRegistry add and getPlugin`() {
        val registry = PluginRegistry()
        val plugin = echoPlugin()
        registry.add(plugin)
        assertEquals(plugin, registry.getPlugin("Echo"))
    }

    @Test
    fun `PluginRegistry getPlugin returns null for unknown name`() {
        assertNull(PluginRegistry().getPlugin("Unknown"))
    }

    @Test
    fun `PluginRegistry getFunction returns function`() {
        val registry = PluginRegistry()
        registry.add(echoPlugin())
        assertNotNull(registry.getFunction("Echo", "echo"))
    }

    @Test
    fun `PluginRegistry getFunction returns null for unknown function`() {
        val registry = PluginRegistry()
        registry.add(echoPlugin())
        assertNull(registry.getFunction("Echo", "nonexistent"))
    }

    @Test
    fun `PluginRegistry allFunctions returns flat list`() {
        val registry = PluginRegistry()
        registry.add(echoPlugin())
        val fns = registry.allFunctions()
        assertEquals(2, fns.size)
        assertTrue(fns.any { it.name == "echo" })
        assertTrue(fns.any { it.name == "reverse" })
    }

    @Test
    fun `PluginRegistry allPlugins returns all added plugins`() {
        val registry = PluginRegistry()
        registry.add(echoPlugin("A"))
        registry.add(echoPlugin("B"))
        assertEquals(2, registry.allPlugins.size)
    }

    @Test
    fun `PluginRegistry replaces plugin with same name on re-add`() {
        val registry = PluginRegistry()
        registry.add(echoPlugin("Echo"))
        registry.add(echoPlugin("Echo"))
        assertEquals(1, registry.allPlugins.size)
    }

    // ── KernelBuilder.withPlugin ───────────────────────────────────────────

    @Test
    fun `KernelBuilder withPlugin makes plugin available on kernel`() {
        val kernel = CortexKernel.builder()
            .withPlugin(echoPlugin())
            .build(allowMissingChatCompletion = true)
        assertNotNull(kernel.plugins.getPlugin("Echo"))
    }

    // ── PluginRegistry direct invocation ───────────────────────────────────

    @Test
    fun `plugin function invoke returns Success for valid call`() {
        val kernel = CortexKernel.builder().withPlugin(echoPlugin()).build(allowMissingChatCompletion = true)
        val result = kernel.invokeFunctionForTest("Echo", "echo", mapOf("text" to "hello"))
        assertEquals(FunctionResult.Success("hello"), result)
    }

    @Test(expected = PluginNotFoundException::class)
    fun `plugin function invoke throws PluginNotFoundException for unknown plugin`() {
        val kernel = CortexKernel.builder().build(allowMissingChatCompletion = true)
        kernel.invokeFunctionForTest("Ghost", "fn")
    }

    @Test(expected = FunctionNotFoundException::class)
    fun `plugin function invoke throws FunctionNotFoundException for unknown function`() {
        val kernel = CortexKernel.builder().withPlugin(echoPlugin()).build(allowMissingChatCompletion = true)
        kernel.invokeFunctionForTest("Echo", "nonexistent")
    }

    @Test
    fun `plugin function invoke handler can return Error result`() {
        val plugin = Plugin.builder("Test")
            .addFunction(kernelFunction("fail") { FunctionResult.Error("deliberate") })
            .build()
        val kernel = CortexKernel.builder().withPlugin(plugin).build(allowMissingChatCompletion = true)
        val result = kernel.invokeFunctionForTest("Test", "fail")
        assertTrue(result is FunctionResult.Error)
    }

    @Test(expected = FunctionInvocationException::class)
    fun `plugin function invoke wraps handler exception in FunctionInvocationException`() {
        val plugin = Plugin.builder("Test")
            .addFunction(kernelFunction("boom") { throw RuntimeException("BOOM") })
            .build()
        val kernel = CortexKernel.builder().withPlugin(plugin).build(allowMissingChatCompletion = true)
        kernel.invokeFunctionForTest("Test", "boom")
    }

    // ── Full full flow ──────────────────────────────────────────────────

    @Test
    fun `register plugin and invoke function`() {
        val plugin = Plugin.builder("Calc", "Simple arithmetic")
            .addFunction(kernelFunction(
                name = "add",
                description = "Adds two numbers",
                parameters = listOf(
                    KernelParameterMetadata("a", "First number"),
                    KernelParameterMetadata("b", "Second number"),
                ),
            ) { args ->
                val a = args["a"]?.toDoubleOrNull() ?: 0.0
                val b = args["b"]?.toDoubleOrNull() ?: 0.0
                FunctionResult.Success((a + b).toString())
            })
            .build()

        val kernel = CortexKernel.builder()
            .withPlugin(plugin)
            .build(allowMissingChatCompletion = true)

        val result = kernel.invokeFunctionForTest("Calc", "add", mapOf("a" to "3", "b" to "4"))
        assertEquals("7.0", result.getOrThrow())
    }
}

private fun CortexKernel.invokeFunctionForTest(
    pluginName: String,
    functionName: String,
    arguments: Map<String, String> = emptyMap(),
): FunctionResult {
    val fn = plugins.getFunction(pluginName, functionName)
        ?: throw if (plugins.getPlugin(pluginName) == null) {
            PluginNotFoundException(pluginName)
        } else {
            FunctionNotFoundException(pluginName, functionName)
        }
    return try {
        fn.invoke(arguments)
    } catch (e: Exception) {
        throw FunctionInvocationException(e.message ?: "Unknown", cause = e)
    }
}
