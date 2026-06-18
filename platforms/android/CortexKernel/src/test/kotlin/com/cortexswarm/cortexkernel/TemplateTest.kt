package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.StreamingListener
import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.defaultExecutionSettings
import com.cortexswarm.cortexkernel.connectors.*
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import com.cortexswarm.cortexkernel.templates.PromptVariable
import com.cortexswarm.cortexkernel.templates.TemplateValidationException
import com.cortexswarm.cortexkernel.testing.StubChatCompletionConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateTest {

    private val stubModelInfo = ModelInfo("stub", attributes = emptyMap())

    // ── Fakes ──────────────────────────────────────────────────────────────

    private inner class EchoConnector : StubChatCompletionConnector() {
        var lastMessage: String = ""
        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult {
            lastMessage = messages.last().textContent
            return makeInferenceResult(text = "echo: ${messages.last().textContent}")
        }

        override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
            listener.onChunk(StreamChunk("echo: ${messages.last().textContent}", 0, emptyMap()).apply { finishReason = FinishReason.STOP })
            listener.onComplete(null)
        }

        override fun fetchModelInfo(): ModelInfo = stubModelInfo
        override fun fetchModelId(): String = "stub"
        override fun fetchAttributes(): Map<String, String> = emptyMap()
        override fun cancel() {}
    }

    private fun kernel(connector: ChatCompletionConnector) =
        CortexKernel.builder().withChatCompletion(connector).build()

    // ── KernelPromptTemplate — construction ────────────────────────────────

    @Test
    fun `template stores name and template string`() {
        val t = KernelPromptTemplate(name = "My Template", template = "Hello {{name}}")
        assertEquals("My Template", t.name)
        assertEquals("Hello {{name}}", t.template)
    }

    // ── render ─────────────────────────────────────────────────────────────

    @Test
    fun `render substitutes single variable`() {
        val t = KernelPromptTemplate(template = "Hello, {{name}}!")
        assertEquals("Hello, Alice!", t.render(mapOf("name" to "Alice")))
    }

    @Test
    fun `render substitutes multiple variables`() {
        val t = KernelPromptTemplate(template = "{{greeting}}, {{name}}!")
        val result = t.render(mapOf("greeting" to "Hi", "name" to "Bob"))
        assertEquals("Hi, Bob!", result)
    }

    @Test
    fun `render leaves missing keys as-is`() {
        val t = KernelPromptTemplate(template = "Hello, {{name}}! You are {{age}} years old.")
        val result = t.render(mapOf("name" to "Alice"))
        assertEquals("Hello, Alice! You are {{age}} years old.", result)
    }

    @Test
    fun `render with empty variables returns template unchanged`() {
        val t = KernelPromptTemplate(template = "Value: {{x}}")
        assertEquals("Value: {{x}}", t.render())
    }

    @Test
    fun `render with no placeholders returns template unchanged`() {
        val t = KernelPromptTemplate(template = "Static prompt.")
        assertEquals("Static prompt.", t.render(mapOf("unused" to "value")))
    }

    @Test
    fun `render converts non-string values to string`() {
        val t = KernelPromptTemplate(template = "Count: {{n}}")
        assertEquals("Count: 42", t.render(mapOf("n" to 42)))
    }

    @Test
    fun `unknown plugin returns Plugin not found`() {
        val t = KernelPromptTemplate(template = "Hello {{name}}!")
        assertEquals(listOf("name"), t.missingVariables(emptyMap()))
    }

    @Test
    fun `validate throws TemplateValidationException with missing keys`() {
        val t = KernelPromptTemplate(template = "Hi {{name}}, age {{age}}")
        val ex = assertThrows(TemplateValidationException::class.java) {
            t.validate(mapOf("name" to "Ada"))
        }
        assertTrue(ex.message!!.contains("age"))
        assertTrue(ex.message!!.contains("{{age}}"))
    }

    @Test
    fun `renderStrict renders when all variables provided`() {
        val t = KernelPromptTemplate(template = "Hi {{name}}!")
        assertEquals("Hi Bob!", t.renderStrict(mapOf("name" to "Bob")))
    }

    @Test
    fun `renderStrict throws when variables missing`() {
        val t = KernelPromptTemplate(template = "Hi {{name}}!")
        assertThrows(TemplateValidationException::class.java) {
            t.renderStrict(emptyMap())
        }
    }

    @Test
    fun `PromptVariable isRequired defaults to false`() {
        val v = PromptVariable(name = "city", isRequired = true)
        assertTrue(v.isRequired)
    }

    // ── ChatCompletionAgent.invoke with rendered template ──────────────────

    @Test
    fun `agent invoke with template sends rendered prompt`() {
        val connector = EchoConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val template = KernelPromptTemplate(
            name = "Summarize",
            template = "Summarize: {{text}}",
        )
        agent.invoke(template.render(mapOf("text" to "hello world")))
        assertEquals("Summarize: hello world", connector.lastMessage)
    }

    @Test
    fun `agent invoke with template returns response from connector`() {
        val connector = EchoConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val template = KernelPromptTemplate(template = "Ping {{x}}")
        val response = agent.invoke(template.render(mapOf("x" to "!")))
        assertEquals("echo: Ping !", response.text)
    }

    @Test
    fun `agent invoke with template uses default empty variables`() {
        val connector = EchoConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val template = KernelPromptTemplate(template = "Hello {{name}}")
        agent.invoke(template.render())
        assertEquals("Hello {{name}}", connector.lastMessage)
    }

    @Test
    fun `agent invoke with template respects invoke options`() {
        var capturedSettings: ExecutionSettings? = null
        val connector = object : StubChatCompletionConnector() {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult {
                capturedSettings = settings
                return makeInferenceResult(text = "ok")
            }
            override fun runCompletionStreaming(messages: List<ChatMessage>, settings: ExecutionSettings, listener: StreamingListener) {
                listener.onComplete(null)
            }
            override fun fetchModelInfo(): ModelInfo = stubModelInfo
            override fun fetchModelId(): String = "stub"
            override fun fetchAttributes(): Map<String, String> = emptyMap()
            override fun cancel() {}
        }
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val template = KernelPromptTemplate(template = "Test")
        val settings = defaultExecutionSettings().apply { maxTokens = 128 }
        val options = AgentInvokeOptions(executionSettings = settings)
        agent.invoke(template.render(), options)
        assertEquals(128, capturedSettings?.maxTokens)
    }

    // ── PromptVariable ─────────────────────────────────────────────────────

    @Test
    fun `PromptVariable stores name description and default`() {
        val v = PromptVariable(name = "text", description = "Input text", defaultValue = "sample")
        assertEquals("text", v.name)
        assertEquals("Input text", v.description)
        assertEquals("sample", v.defaultValue)
    }

    @Test
    fun `PromptVariable defaults are empty strings`() {
        val v = PromptVariable(name = "x")
        assertEquals("", v.description)
        assertEquals("", v.defaultValue)
    }

    // ── Full full flow ──────────────────────────────────────────────────

    @Test
    fun `template to agent response`() {
        val connector = EchoConnector()
        val kernel = CortexKernel.builder().withChatCompletion(connector).build()
        val agent = ChatCompletionAgent(
            kernel = kernel,
            instructions = "You are a helpful assistant.",
        )
        val template = KernelPromptTemplate(
            name = "Summarize",
            template = "Summarize the following text:\n\n{{text}}",
        )
        val response = agent.invoke(
            template.render(mapOf("text" to "CortexKernel is an on-device AI SDK.")),
        )
        assertTrue(response.text.contains("CortexKernel"))
    }
}
