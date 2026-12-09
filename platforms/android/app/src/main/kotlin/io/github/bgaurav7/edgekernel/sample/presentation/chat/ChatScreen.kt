package io.github.bgaurav7.edgekernel.sample.presentation.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.bgaurav7.edgekernel.sample.presentation.components.ChatInputBar
import io.github.bgaurav7.edgekernel.sample.presentation.components.LoadingIndicator
import io.github.bgaurav7.edgekernel.sample.presentation.components.MessageBubble

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.error) {
        uiState.error?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.onIntent(ChatIntent.DismissError)
        }
    }

    LaunchedEffect(uiState.messages.size, uiState.isLoading) {
        val lastIndex = when {
            uiState.isLoading -> uiState.messages.size
            uiState.messages.isEmpty() -> 0
            else -> uiState.messages.size - 1
        }
        if (lastIndex >= 0) {
            listState.animateScrollToItem(lastIndex)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(title = { Text("Chat") })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            ChatInputBar(
                canSend = uiState.canSend,
                onSend = { viewModel.onIntent(ChatIntent.Send(it)) },
                onSendImage = { bytes, mime, prompt -> viewModel.onIntent(ChatIntent.SendImage(bytes, mime, prompt)) },
                onSendAudio = { bytes, mime, prompt -> viewModel.onIntent(ChatIntent.SendAudio(bytes, mime, prompt)) },
                onClear = { viewModel.onIntent(ChatIntent.Clear) },
                canStop = uiState.canStop,
                onStop = { viewModel.onIntent(ChatIntent.StopGeneration) },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (uiState.messages.isEmpty() && !uiState.isLoading) {
                Text(
                    text = "Start a conversation\nType a message below to chat with the agent.",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    textAlign = TextAlign.Center,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    reverseLayout = false,
                ) {
                    items(uiState.messages, key = { it.id }) { message ->
                        MessageBubble(message = message)
                    }
                    if (uiState.isLoading) {
                        item(key = "loading") {
                            LoadingIndicator()
                        }
                    }
                }
            }
        }
    }
}
