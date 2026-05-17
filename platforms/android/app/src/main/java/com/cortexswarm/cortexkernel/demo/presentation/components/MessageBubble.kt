package com.cortexswarm.cortexkernel.demo.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.cortexswarm.com.cortexswarm.cortexkernel.core.ChatRole
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatMessageUiModel

@Composable
fun MessageBubble(
    message: ChatMessageUiModel,
    modifier: Modifier = Modifier,
) {
    val isUser = message.role == ChatRole.USER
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        if (!isUser && message.toolCalls.isNotEmpty()) {
            ToolCallTimeline(
                toolCalls = message.toolCalls,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(bottom = 6.dp),
            )
        }
        message.thinkingContent?.let { thinking ->
            ThinkingSection(
                thinking = thinking,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(bottom = 6.dp),
            )
        }
        message.imageData?.let { data ->
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.size)
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "User attached image",
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit
                )
            }
        }
        Box(contentAlignment = horizontalAlignment) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = containerColor,
                contentColor = contentColor,
            ) {
                Text(
                    text = if (message.isStreaming && message.text.isEmpty()) "▋"
                    else message.text + if (message.isStreaming) "▋" else "",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ThinkingSection(thinking: String, modifier: Modifier = Modifier) {
    var expanded by remember(thinking) { mutableStateOf(false) }
    Surface(
        modifier = modifier.clickable { expanded = !expanded },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = if (expanded) "Thinking" else "Thinking (tap to expand)",
                style = MaterialTheme.typography.labelMedium,
            )
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = thinking,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}
