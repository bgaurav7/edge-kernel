package io.github.bgaurav7.edgekernel.sample.presentation.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The model asks for a tool; a function filter asks you before it runs. */
@Composable
fun ToolsScreen(viewModel: ToolsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    val request by viewModel.approval.pending.collectAsState()

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = state.prompt,
            onValueChange = viewModel::onPromptChange,
            label = { Text("Ask for something that needs a tool") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = viewModel::run, enabled = !state.running) {
            Text(if (state.running) "Running…" else "Run")
        }
        Text(state.output)
    }

    request?.let { pending ->
        AlertDialog(
            // Dismissing is not consent.
            onDismissRequest = { viewModel.approval.answer(pending.id, false) },
            title = { Text("Run ${pending.name}?") },
            text = { Text(pending.arguments.entries.joinToString("\n") { "${it.key}: ${it.value}" }) },
            confirmButton = {
                TextButton(onClick = { viewModel.approval.answer(pending.id, true) }) { Text("Allow") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.approval.answer(pending.id, false) }) { Text("Decline") }
            },
        )
    }
}
