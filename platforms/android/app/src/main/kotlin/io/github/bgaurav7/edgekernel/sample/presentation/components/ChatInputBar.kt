package io.github.bgaurav7.edgekernel.sample.presentation.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun ChatInputBar(
    canSend: Boolean,
    onSend: (String) -> Unit,
    onSendImage: (ByteArray, String, String) -> Unit,
    onSendAudio: (ByteArray, String, String) -> Unit = { _, _, _ -> },
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    canStop: Boolean = false,
    onStop: (() -> Unit)? = null,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    
    val imageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            val bytes = context.contentResolver.openInputStream(it)?.use { stream -> stream.readBytes() }
            if (bytes != null) {
                onSendImage(bytes, context.contentResolver.getType(it) ?: "image/jpeg", text)
                text = ""
            }
        }
    }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            val bytes = context.contentResolver.openInputStream(it)?.use { stream -> stream.readBytes() }
            if (bytes != null) {
                onSendAudio(bytes, context.contentResolver.getType(it) ?: "audio/mpeg", text)
                text = ""
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        IconButton(
            onClick = { imageLauncher.launch("image/*") },
            enabled = canSend,
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "Attach image")
        }
        TextButton(
            onClick = { audioLauncher.launch("audio/*") },
            enabled = canSend,
            modifier = Modifier.padding(bottom = 4.dp),
        ) {
            Text("Audio")
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.weight(1f),
            placeholder = { Text("Message…") },
            shape = RoundedCornerShape(24.dp),
            maxLines = 4,
            enabled = canSend,
        )
        if (canStop && onStop != null) {
            Button(
                onClick = onStop,
                modifier = Modifier.padding(start = 8.dp),
            ) {
                Text("Stop")
            }
        } else {
            Button(
                onClick = {
                    onSend(text)
                    text = ""
                },
                enabled = canSend && text.isNotBlank(),
                modifier = Modifier.padding(start = 8.dp),
            ) {
                Text("Send")
            }
        }
        TextButton(onClick = onClear) {
            Text("Clear")
        }
    }
}
