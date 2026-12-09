package io.github.bgaurav7.edgekernel.sample.presentation.media

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pick an image, ask about it. */
@Composable
fun VisionScreen(viewModel: MediaViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching { withContext(Dispatchers.IO) { readImage(context.contentResolver, uri) } }
                .onSuccess(viewModel::attach)
                .onFailure(viewModel::fail)
        }
    }
    MediaColumn(viewModel, "What is in this image?", modifier) {
        Button(onClick = { picker.launch("image/*") }) { Text("Pick image") }
        Button(onClick = {
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { Attachment.Image(readAsset(context, "sample_image.jpg"), "image/jpeg") } }
                    .onSuccess(viewModel::attach).onFailure(viewModel::fail)
            }
        }) { Text("Use sample image") }
    }
}

/** Record a clip, ask about it. */
@Composable
fun AudioScreen(viewModel: MediaViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startRecording()
    }
    // The view model outlives this screen; do not leave the microphone open when it goes.
    DisposableEffect(Unit) { onDispose { viewModel.stopRecording() } }
    MediaColumn(viewModel, "What is said in this clip?", modifier) {
        if (state.recording) {
            Button(onClick = viewModel::stopRecording) { Text("Stop recording") }
        } else {
            Button(onClick = { permission.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Record") }
        }
        Button(enabled = !state.recording, onClick = {
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { Attachment.Audio(readAsset(context, "sample_audio.wav")) } }
                    .onSuccess(viewModel::attach).onFailure(viewModel::fail)
            }
        }) { Text("Use sample clip") }
    }
}

private fun readAsset(context: Context, name: String): ByteArray = context.assets.open(name).use { it.readBytes() }

private fun readImage(resolver: ContentResolver, uri: Uri): Attachment.Image {
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Could not open the image.")
    return Attachment.Image(bytes, resolver.getType(uri) ?: "image/jpeg")
}

@Composable
private fun MediaColumn(
    viewModel: MediaViewModel,
    defaultQuestion: String,
    modifier: Modifier,
    picker: @Composable () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.init(defaultQuestion) }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        picker()
        Text(state.attachment?.label ?: "Nothing attached yet.")
        OutlinedTextField(
            value = state.question,
            onValueChange = viewModel::onQuestionChange,
            label = { Text("Question") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = viewModel::ask, enabled = state.attachment != null && !state.running && !state.recording) {
            Text(if (state.running) "Asking…" else "Ask")
        }
        if (state.answer.isNotEmpty()) Text(state.answer)
        if (state.error.isNotEmpty()) Text(state.error)
    }
}
