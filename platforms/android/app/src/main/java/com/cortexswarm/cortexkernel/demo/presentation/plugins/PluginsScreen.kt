package com.cortexswarm.cortexkernel.demo.presentation.plugins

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.cortexswarm.cortexkernel.plugins.FunctionResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginsScreen(
    viewModel: PluginsViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    val expandedPlugins = remember { mutableStateSetOf<String>() }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Plugins") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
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
                        // Plugin header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (expanded) expandedPlugins.remove(plugin.name)
                                    else expandedPlugins.add(plugin.name)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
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
                            )
                        }

                        // Function list
                        AnimatedVisibility(visible = expanded) {
                            Column {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                                plugin.functions.values.forEach { fn ->
                                    val isSelected =
                                        uiState.selectedPluginName == plugin.name &&
                                        uiState.selectedFunctionName == fn.metadata.name

                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            if (isSelected) viewModel.clearSelection()
                                            else viewModel.selectFunction(plugin.name, fn.metadata.name)
                                        },
                                        label = { Text(fn.metadata.name) },
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )

                                    if (fn.metadata.description.isNotBlank()) {
                                        Text(
                                            fn.metadata.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                                        )
                                    }

                                    // Inline invocation panel for selected function
                                    AnimatedVisibility(visible = isSelected) {
                                        InvocationPanel(
                                            uiState = uiState,
                                            onArgumentChange = { key, value ->
                                                viewModel.setArgument(key, value)
                                            },
                                            onInvoke = { viewModel.invoke() },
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
private fun InvocationPanel(
    uiState: PluginsUiState,
    onArgumentChange: (String, String) -> Unit,
    onInvoke: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        // Argument inputs
        uiState.argumentValues.forEach { (key, value) ->
            OutlinedTextField(
                value = value,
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
        ) { Text("Invoke") }

        // Result display
        uiState.lastResult?.let { result ->
            Spacer(Modifier.height(8.dp))
            val isError = result is FunctionResult.Error
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isError)
                        MaterialTheme.colorScheme.errorContainer
                    else
                        MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        "Result — ${uiState.lastInvoked}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        result.toString(),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(top = 4.dp),
                        color = if (isError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
