package com.cortexswarm.cortexkernel

import com.cortexswarm.cortexkernel.agents.AgentInvokeOptions
import com.cortexswarm.cortexkernel.agents.ChatCompletionAgent
import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector
import com.cortexswarm.cortexkernel.connectors.ExecutionSettings
import com.cortexswarm.cortexkernel.connectors.InferenceResult
import com.cortexswarm.cortexkernel.history.ChatMessage
import com.cortexswarm.cortexkernel.kernel.CortexKernel
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate
import com.cortexswarm.cortexkernel.templates.PromptVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateTest {

    // ── Fakes ──────────────────────────────────────────────────────────────

    private class EchoConnector : ChatCompletionConnector {
        var lastMessage: String = ""
        override fun runCompletion(
            messages: List<ChatMessage>,
            settings: ExecutionSettings,
        ): InferenceResult {
            lastMessage = messages.last().content
            return InferenceResult(text = "echo: ${messages.last().content}")
        }
    }

    private fun kernel(connector: ChatCompletionConnector) =
        CortexKernel.builder().addConnector(connector).build()

    // ── KernelPromptTemplate — construction ────────────────────────────────

    @Test
    fun `template stores name and template string`() {
        val t = KernelPromptTemplate(name = "My Template", template = "Hello {{name}}")
        assertEquals("My Template", t.name)
        assertEquals("Hello {{name}}", t.template)
    }

    @Test
    fun `default name is Template`() {
        val t = KernelPromptTemplate(template = "Hello")
        assertEquals("Template", t.name)
    }

    @Test
    fun `from factory creates template with default name`() {
        val t = KernelPromptTemplate.from("Hello {{name}}")
        assertEquals("Hello {{name}}", t.template)
        assertEquals("Template", t.name)
    }

    @Test
    fun `from factory renders correctly`() {
        val t = KernelPromptTemplate.from("Greet {{name}}")
        assertEquals("Greet Alice", t.render(mapOf("name" to "Alice")))
    }

    // ── variables property ─────────────────────────────────────────────────

    @Test
    fun `variables extracts single placeholder`() {
        val t = KernelPromptTemplate(template = "Summarize: {{text}}")
        assertEquals(listOf("text"), t.variables)
    }

    @Test
    fun `variables extracts multiple distinct placeholders in order`() {
        val t = KernelPromptTemplate(template = "Translate {{text}} to {{language}}")
        assertEquals(listOf("text", "language"), t.variables)
    }

    @Test
    fun `variables deduplicates repeated placeholder`() {
        val t = KernelPromptTemplate(template = "{{x}} and {{x}} again")
        assertEquals(listOf("x"), t.variables)
    }

    @Test
    fun `variables returns empty list when no placeholders`() {
        val t = KernelPromptTemplate(template = "No variables here.")
        assertTrue(t.variables.isEmpty())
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

    // ── ChatCompletionAgent.invoke(template, variables) ────────────────────

    @Test
    fun `agent invoke with template sends rendered prompt`() {
        val connector = EchoConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val template = KernelPromptTemplate(
            name = "Summarize",
            template = "Summarize: {{text}}",
        )
        agent.invoke(template = template, variables = mapOf("text" to "hello world"))
        assertEquals("Summarize: hello world", connector.lastMessage)
    }

    @Test
    fun `agent invoke with template returns response from connector`() {
        val connector = EchoConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val template = KernelPromptTemplate(template = "Ping {{x}}")
        val response = agent.invoke(template = template, variables = mapOf("x" to "!"))
        assertEquals("echo: Ping !", response.text)
    }

    @Test
    fun `agent invoke with template uses default empty variables`() {
        val connector = EchoConnector()
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val template = KernelPromptTemplate(template = "Hello {{name}}")
        agent.invoke(template = template)
        assertEquals("Hello {{name}}", connector.lastMessage)
    }

    @Test
    fun `agent invoke with template respects invoke options`() {
        var capturedSettings: ExecutionSettings? = null
        val connector = object : ChatCompletionConnector {
            override fun runCompletion(
                messages: List<ChatMessage>,
                settings: ExecutionSettings,
            ): InferenceResult {
                capturedSettings = settings
                return InferenceResult(text = "ok")
            }
        }
        val agent = ChatCompletionAgent(kernel = kernel(connector))
        val template = KernelPromptTemplate(template = "Test")
        val options = AgentInvokeOptions(executionSettings = ExecutionSettings(maxTokens = 128))
        agent.invoke(template = template, options = options)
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
        val kernel = CortexKernel.builder().addConnector(connector).build()
        val agent = ChatCompletionAgent(
            kernel = kernel,
            instructions = "You are a helpful assistant.",
        )
        val template = KernelPromptTemplate(
            name = "Summarize",
            template = "Summarize the following text:\n\n{{text}}",
        )
        val response = agent.invoke(
            template = template,
            variables = mapOf("text" to "CortexKernel is an on-device AI SDK."),
        )
        assertTrue(response.text.contains("CortexKernel"))
    }
}
