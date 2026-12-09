package io.github.bgaurav7.edgekernel.sample.presentation.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bgaurav7.edgekernel.lab.RunHistory

private val LAB_SCREENS = listOf(
    "Performance" to "Time to first token, tokens per second, memory",
    "Backends" to "The same run on CPU, GPU, NPU and AUTO",
    "Accuracy" to "MMLU questions: score, time, by subject",
    "EdgeMMEval" to "Text, image and audio samples with pass rates",
    "History" to "Past runs on this device",
)

/** The Lab list: each entry is a measurement screen. */
@Composable
fun LabScreen(factory: ViewModelProvider.Factory, history: RunHistory, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = open != null) { open = null }
    val screen = open
    if (screen != null) {
        Column(modifier = modifier.fillMaxSize()) {
            TextButton(onClick = { open = null }) { Text("Lab") }
            when (screen) {
                "Performance" -> PerformanceScreen(viewModel(factory = factory))
                "Backends" -> BackendsScreen(viewModel(factory = factory))
                "Accuracy" -> AccuracyScreen(viewModel(factory = factory))
                "EdgeMMEval" -> EdgeEvalScreen(viewModel(factory = factory))
                else -> HistoryScreen(history)
            }
        }
        return
    }
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        LAB_SCREENS.forEach { (name, blurb) ->
            ListItem(headlineContent = { Text(name) }, supportingContent = { Text(blurb) }, modifier = Modifier.clickable { open = name })
        }
    }
}
