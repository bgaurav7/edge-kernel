package com.cortexswarm.cortexkernel.demo.domain

import com.cortexswarm.cortexkernel.demo.domain.models.FunctionInvocationRequest
import com.cortexswarm.cortexkernel.demo.domain.usecases.ClearChatUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.FetchModelInfoUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.GetPluginsUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.GetTemplatesUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.InvokePluginFunctionUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SelectTemplateUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SendMessageUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SetPluginEnabledUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateInstructionsUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateTemplateVariablesUseCase
import com.cortexswarm.cortexkernel.demo.domain.templates.BuiltInTemplates
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UseCaseTest {

    @Test
    fun `SendMessageUseCase delegates to repository`() = runTest {
        val repo = FakeChatRepository()
        val useCase = SendMessageUseCase(repo)

        useCase("Hello")

        assertEquals(1, repo.sendMessageCalls)
        assertEquals(1, repo.messages.value.size)
    }

    @Test
    fun `ClearChatUseCase delegates to repository`() {
        val repo = FakeChatRepository()
        val useCase = ClearChatUseCase(repo)

        useCase()

        assertEquals(1, repo.clearCalls)
    }

    @Test
    fun `UpdateInstructionsUseCase delegates to repository`() {
        val repo = FakeChatRepository()
        val useCase = UpdateInstructionsUseCase(repo)

        useCase("Be concise.")

        assertEquals(1, repo.updateInstructionsCalls)
        assertEquals("Be concise.", repo.instructions.value)
    }

    @Test
    fun `FetchModelInfoUseCase returns repository model info`() {
        val repo = FakeChatRepository()
        val useCase = FetchModelInfoUseCase(repo)

        val info = useCase()

        assertEquals("Fake", info.connectorName)
        assertEquals("fake-1", info.modelId)
        assertTrue(info.turnCount >= 0)
    }

    @Test
    fun `GetTemplatesUseCase returns built-in templates`() {
        val repo = FakeChatRepository()
        val useCase = GetTemplatesUseCase(repo)

        val templates = useCase()

        assertEquals(BuiltInTemplates.all.size, templates.size)
        assertTrue(templates.any { it.name == "Summarize" })
    }

    @Test
    fun `SelectTemplateUseCase selects template and initializes variables`() {
        val repo = FakeChatRepository()
        val useCase = SelectTemplateUseCase(repo)
        val summarizeId = BuiltInTemplates.all.first { it.name == "Summarize" }.id

        val selected = useCase(summarizeId)

        assertEquals(1, repo.selectTemplateCalls)
        assertNotNull(selected)
        assertEquals("Summarize", selected?.name)
        assertEquals(listOf("text"), repo.templateVariables.value.keys.toList())
    }

    @Test
    fun `UpdateTemplateVariablesUseCase updates preview`() {
        val repo = FakeChatRepository()
        SelectTemplateUseCase(repo)(BuiltInTemplates.all.first().id)
        val useCase = UpdateTemplateVariablesUseCase(repo)

        val preview = useCase(mapOf("text" to "hello"))

        assertFalse(preview.hasUnresolvedPlaceholders)
    }

    @Test
    fun `apply active template requires filled variables`() {
        val repo = FakeChatRepository()
        SelectTemplateUseCase(repo)(BuiltInTemplates.all.first { it.name == "Summarize" }.id)

        try {
            repo.applyActiveTemplate()
            error("Expected IllegalStateException")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("variables"))
        }

        UpdateTemplateVariablesUseCase(repo)(mapOf("text" to "hello world"))
        val preview = repo.applyActiveTemplate()

        assertFalse(preview.hasUnresolvedPlaceholders)
        assertEquals(1, repo.applyActiveTemplateCalls)
        assertNotNull(repo.activeTemplate.value)
    }

    @Test
    fun `GetPluginsUseCase returns plugins`() {
        val repo = FakeChatRepository()
        val useCase = GetPluginsUseCase(repo)

        val plugins = useCase()

        assertEquals(1, plugins.size)
        assertEquals("Echo", plugins.first().name)
    }

    @Test
    fun `SetPluginEnabledUseCase toggles plugin`() {
        val repo = FakeChatRepository()
        val useCase = SetPluginEnabledUseCase(repo)

        useCase("Echo", false)

        assertEquals(1, repo.setPluginEnabledCalls)
        assertFalse(GetPluginsUseCase(repo)().first().isEnabled)
    }

    @Test
    fun `InvokePluginFunctionUseCase invokes function`() = runTest {
        val repo = FakeChatRepository()
        val useCase = InvokePluginFunctionUseCase(repo)

        val result = useCase(
            FunctionInvocationRequest(
                pluginName = "Echo",
                functionName = "echo",
                arguments = mapOf("message" to "hi"),
            ),
        )

        assertEquals(1, repo.invokePluginFunctionCalls)
        assertTrue(result.success)
        assertEquals("ok", result.value)
    }
}
