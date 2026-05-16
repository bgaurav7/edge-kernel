package com.cortexswarm.cortexkernel.demo.presentation

import com.cortexswarm.cortexkernel.demo.domain.FakeChatRepository
import com.cortexswarm.cortexkernel.demo.domain.usecases.CancelGenerationUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.ClearChatUseCase
import com.cortexswarm.cortexkernel.demo.domain.usecases.SendMessageUseCase
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatIntent
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `stop generation delegates to repository`() = runTest {
        val repo = FakeChatRepository()
        val viewModel = ChatViewModel(
            sendMessage = SendMessageUseCase(repo),
            clearChat = ClearChatUseCase(repo),
            cancelGeneration = CancelGenerationUseCase(repo),
            repository = repo,
        )
        viewModel.onIntent(ChatIntent.StopGeneration)
        assertEquals(1, repo.stopGenerationCalls)
    }

}
