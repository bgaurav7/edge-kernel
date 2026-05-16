package com.cortexswarm.cortexkernel.demo.domain

import com.cortexswarm.cortexkernel.demo.domain.usecases.ClearChatUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.FetchModelInfoUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SendMessageUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateInstructionsUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
}
