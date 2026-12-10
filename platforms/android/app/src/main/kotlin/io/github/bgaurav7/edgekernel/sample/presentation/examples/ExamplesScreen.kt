package io.github.bgaurav7.edgekernel.sample.presentation.examples

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bgaurav7.edgekernel.sample.presentation.groupchat.GroupChatScreen
import io.github.bgaurav7.edgekernel.sample.presentation.media.AudioScreen
import io.github.bgaurav7.edgekernel.sample.presentation.media.MediaViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.media.VisionScreen
import io.github.bgaurav7.edgekernel.sample.presentation.planner.PlannerScreen
import io.github.bgaurav7.edgekernel.sample.presentation.structured.StructuredScreen
import io.github.bgaurav7.edgekernel.sample.presentation.tools.ToolsScreen

private enum class Example(val label: String) {
    Tools("Tools"),
    Structured("Structured output"),
    Vision("Vision"),
    Audio("Audio"),
    Planner("Planner"),
    GroupChat("Group chat"),
}

/** One list of small examples. Each opens full screen; back returns here. */
@Composable
fun ExamplesScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf<Example?>(null) }
    BackHandler(enabled = open != null) { open = null }

    val example = open
    if (example == null) {
        Column(
            modifier = modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Example.entries.forEach {
                OutlinedButton(onClick = { open = it }, modifier = Modifier.fillMaxWidth()) { Text(it.label) }
            }
        }
        return
    }
    Column(modifier = modifier.fillMaxSize()) {
        TextButton(onClick = { open = null }) { Text("Examples") }
        when (example) {
            Example.Tools -> ToolsScreen(viewModel(factory = factory))
            Example.Structured -> StructuredScreen(viewModel(factory = factory))
            Example.Vision -> VisionScreen(viewModel<MediaViewModel>(key = "vision", factory = factory))
            Example.Audio -> AudioScreen(viewModel<MediaViewModel>(key = "audio", factory = factory))
            Example.Planner -> PlannerScreen(viewModel(factory = factory))
            Example.GroupChat -> GroupChatScreen(viewModel(factory = factory))
        }
    }
}
