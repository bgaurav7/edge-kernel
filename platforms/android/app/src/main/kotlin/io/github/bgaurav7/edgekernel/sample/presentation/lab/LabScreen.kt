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
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Modifier

/** Device measurements. Performance is built; Backends and Accuracy come next. */
@Composable
fun LabScreen(factory: ViewModelProvider.Factory, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = open != null) { open = null }
    if (open == "Performance") {
        Column(modifier = modifier.fillMaxSize()) {
            TextButton(onClick = { open = null }) { Text("Lab") }
            PerformanceScreen(viewModel(factory = factory))
        }
        return
    }
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ListItem(
            headlineContent = { Text("Performance") },
            supportingContent = { Text("Time to first token, tokens per second, memory") },
            modifier = Modifier.clickable { open = "Performance" },
        )
        listOf("Backends", "Accuracy").forEach { name ->
            ListItem(
                headlineContent = { Text(name) },
                supportingContent = { Text("Not available yet") },
            )
        }
    }
}
