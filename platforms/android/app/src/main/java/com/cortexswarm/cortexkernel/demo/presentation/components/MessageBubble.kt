package com.cortexswarm.cortexkernel.demo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cortexswarm.cortexkernel.demo.domain.models.MessageRole
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatMessageUiModel

@Composable
fun MessageBubble(
    message: ChatMessageUiModel,
    modifier: Modifier = Modifier,
) {
    val isUser = message.role == MessageRole.User
    val horizontalAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    val containerColor = when {
        message.isError -> MaterialTheme.colorScheme.errorContainer
        isUser -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when {
        message.isError -> MaterialTheme.colorScheme.onErrorContainer
        isUser -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = horizontalAlignment,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            contentColor = contentColor,
        ) {
            Text(
                text = if (message.isStreaming && message.text.isEmpty()) "▋" else message.text + if (message.isStreaming) "▋" else "",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
