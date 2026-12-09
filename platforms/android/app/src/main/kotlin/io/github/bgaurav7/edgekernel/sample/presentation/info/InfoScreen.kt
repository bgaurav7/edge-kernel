package io.github.bgaurav7.edgekernel.sample.presentation.info

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoScreen(
    viewModel: InfoViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    val expandedPlugins = remember { mutableStateSetOf<String>() }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Info") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            uiState.modelInfo?.let { model ->
                InfoCard(title = "Model") {
                    Text("Connector: ${model.attributes["connector_name"] ?: "Unknown"}")
                    Text("Model: ${model.modelName}", modifier = Modifier.padding(top = 4.dp))
                    Text("ID: ${model.modelId}", modifier = Modifier.padding(top = 4.dp))
                    Text("Family: ${model.attributes["model_family"] ?: "N/A"}", modifier = Modifier.padding(top = 4.dp))
                    Text("Backend: ${model.attributes["backend"] ?: "N/A"}", modifier = Modifier.padding(top = 4.dp))
                    Text("Context: ${model.attributes["context_window"] ?: "Unknown"} tokens", modifier = Modifier.padding(top = 4.dp))
                    Text(
                        "Modalities: ${model.attributes["supported_modalities"] ?: "text"}",
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            if (uiState.showDiagnostics) {
                InfoCard(title = "Token usage", modifier = Modifier.padding(top = 12.dp)) {
                    val usage = uiState.usage
                    if (usage == null) {
                        Text("Send a message to populate usage stats.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Prompt: ${usage.promptTokens}")
                        Text("Completion: ${usage.completionTokens}", modifier = Modifier.padding(top = 4.dp))
                        Text("Total: ${usage.totalTokens}", modifier = Modifier.padding(top = 4.dp))
                    }
                }

                InfoCard(title = "Execution", modifier = Modifier.padding(top = 12.dp)) {
                    val timing = uiState.timing
                    if (timing == null) {
                        Text("No timing data yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("${timing.executionMs} ms")
                    }
                }

                uiState.thinkingContent?.let { thinking ->
                    InfoCard(title = "Thinking", modifier = Modifier.padding(top = 12.dp)) {
                        Text(thinking, style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (uiState.toolCalls.isNotEmpty()) {
                    InfoCard(title = "Last tool calls", modifier = Modifier.padding(top = 12.dp)) {
                        uiState.toolCalls.forEach { call ->
                            Text(
                                "${call.pluginName}.${call.functionName} — ${if (call.success) "ok" else "failed"} (${call.durationMs} ms)",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                    }
                }
            }

            InfoCard(title = "Embedding", modifier = Modifier.padding(top = 12.dp)) {
                OutlinedTextField(
                    value = uiState.embeddingSampleText,
                    onValueChange = viewModel::setEmbeddingSampleText,
                    label = { Text("Sample text") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = viewModel::generateEmbedding,
                    enabled = !uiState.isGeneratingEmbedding,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(if (uiState.isGeneratingEmbedding) "Generating…" else "Generate embedding")
                }
                uiState.embeddingError?.let { err ->
                    Text(
                        err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                uiState.embeddingPreview?.let { preview ->
                    Text(
                        preview,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            InfoCard(title = "SDK", modifier = Modifier.padding(top = 12.dp)) {
                Text("Phases 1–7 — Kernel through Diagnostics")
                Text(
                    "Auto tool calling · Streaming · Diagnostics",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text("Manual plugin invoke", style = MaterialTheme.typography.titleMedium)
            Text(
                "Plugin toggles for chat live in Settings. Invoke functions here for testing.",
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                style = MaterialTheme.typography.bodySmall,
            )

            uiState.pluginError?.let { error ->
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            if (uiState.plugins.isEmpty()) {
                Text(
                    "No plugins registered.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            uiState.plugins.forEach { plugin ->
                val expanded = plugin.name in expandedPlugins
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        if (expanded) expandedPlugins.remove(plugin.name)
                                        else expandedPlugins.add(plugin.name)
                                    },
                            ) {
                                Text(plugin.name, style = MaterialTheme.typography.titleMedium)
                                if (plugin.description.isNotBlank()) {
                                    Text(
                                        plugin.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp
                                else Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (expanded) "Collapse" else "Expand",
                                modifier = Modifier.clickable {
                                    if (expanded) expandedPlugins.remove(plugin.name)
                                    else expandedPlugins.add(plugin.name)
                                },
                            )
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                                plugin.functions.forEach { fn ->
                                    val isSelected =
                                        uiState.selectedPluginName == plugin.name &&
                                        uiState.selectedFunctionName == fn.name

                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            if (isSelected) viewModel.clearSelection()
                                            else viewModel.selectFunction(plugin.name, fn.name)
                                        },
                                        label = { Text(fn.name) },
                                        modifier = Modifier.padding(bottom = 4.dp),
                                        enabled = plugin.isEnabled,
                                    )

                                    if (fn.description.isNotBlank()) {
                                        Text(
                                            fn.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                                        )
                                    }

                                    AnimatedVisibility(visible = isSelected && plugin.isEnabled) {
                                        PluginInvocationPanel(
                                            uiState = uiState,
                                            parameters = fn.parameters.map { it.name },
                                            onArgumentChange = viewModel::setArgument,
                                            onInvoke = viewModel::invoke,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PluginInvocationPanel(
    uiState: InfoUiState,
    parameters: List<String>,
    onArgumentChange: (String, String) -> Unit,
    onInvoke: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        parameters.forEach { key ->
            OutlinedTextField(
                value = uiState.argumentValues[key] ?: "",
                onValueChange = { onArgumentChange(key, it) },
                label = { Text(key) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                singleLine = true,
            )
        }

        Button(
            onClick = onInvoke,
            modifier = Modifier.fillMaxWidth(),
            enabled = !uiState.isInvoking,
        ) { Text(if (uiState.isInvoking) "Invoking…" else "Invoke") }

        uiState.lastResult?.let { result ->
            Spacer(Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (!result.success) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        "Result — ${uiState.lastInvoked}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!result.success) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        result.value ?: result.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(top = 4.dp),
                        color = if (!result.success) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Column(modifier = Modifier.padding(top = 8.dp)) {
                content()
            }
        }
    }
}
