package io.github.bgaurav7.edgekernel.sample.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.bgaurav7.edgekernel.connectors.supportsStructuredOutput
import io.github.bgaurav7.edgekernel.connectors.supportsToolCalling

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    var draft by rememberSaveable(uiState.instructions) { mutableStateOf(uiState.instructions) }
    var templateMenuExpanded by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Settings") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            // ── Streaming toggle ───────────────────────────────────────────
            Text("Streaming", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Token-by-token streaming response",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = uiState.isStreamingEnabled,
                    onCheckedChange = { viewModel.setStreamingEnabled(it) },
                )
            }

            // ── Advanced Inference ─────────────────────────────────────────
            Text("Advanced Inference", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            
            val supportsStructuredOutput = uiState.modelInfo?.supportsStructuredOutput() ?: true
            SettingsSwitchRow(
                label = "Structured Output (JSON Mode)",
                checked = uiState.isJsonModeEnabled && supportsStructuredOutput,
                onCheckedChange = viewModel::setJsonModeEnabled,
                enabled = supportsStructuredOutput
            )

            val supportsToolCalling = uiState.modelInfo?.supportsToolCalling() ?: true
            Text("Tool Choice", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            var toolChoiceMenuExpanded by rememberSaveable { mutableStateOf(false) }
            ExposedDropdownMenuBox(
                expanded = toolChoiceMenuExpanded && supportsToolCalling,
                onExpandedChange = { if (supportsToolCalling) toolChoiceMenuExpanded = it },
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            ) {
                OutlinedTextField(
                    value = if (supportsToolCalling) uiState.toolChoiceMode.name else "UNSUPPORTED",
                    onValueChange = {},
                    readOnly = true,
                    enabled = supportsToolCalling,
                    label = { Text("Mode") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(toolChoiceMenuExpanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = toolChoiceMenuExpanded,
                    onDismissRequest = { toolChoiceMenuExpanded = false },
                ) {
                    io.github.bgaurav7.edgekernel.connectors.ToolChoiceMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.name) },
                            onClick = {
                                viewModel.setToolChoiceMode(mode)
                                toolChoiceMenuExpanded = false
                            },
                        )
                    }
                }
            }

            Text("Max tool iterations", style = MaterialTheme.typography.bodyMedium)
            Text(
                "${uiState.maxToolIterations}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            androidx.compose.material3.Slider(
                value = uiState.maxToolIterations.toFloat(),
                onValueChange = { viewModel.setMaxToolIterations(it.toInt()) },
                valueRange = 1f..20f,
                steps = 18,
                modifier = Modifier.fillMaxWidth(),
            )

            SettingsSwitchRow(
                label = "Show thinking content in chat",
                checked = uiState.showThinking,
                onCheckedChange = viewModel::setShowThinking,
            )
            SettingsSwitchRow(
                label = "Show diagnostics on Info tab",
                checked = uiState.showDiagnostics,
                onCheckedChange = viewModel::setShowDiagnostics,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text("Plugins", style = MaterialTheme.typography.titleMedium)
            Text(
                "Disabled plugins are excluded from automatic tool calling.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            uiState.plugins.forEach { plugin ->
                SettingsSwitchRow(
                    label = plugin.name,
                    checked = plugin.isEnabled,
                    onCheckedChange = { viewModel.setPluginEnabled(plugin.name, it) },
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text("Memory (sample)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Persist a user context note and recall it into system instructions. Uses EdgeKernelMemory for a smoke greet.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
            var contextDraft by rememberSaveable(uiState.savedUserContext) {
                mutableStateOf(uiState.savedUserContext)
            }
            OutlinedTextField(
                value = contextDraft,
                onValueChange = { contextDraft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("User context") },
                minLines = 2,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { viewModel.saveUserContext(contextDraft) }) {
                    Text("Save")
                }
                OutlinedButton(onClick = { viewModel.recallUserContext() }) {
                    Text("Recall")
                }
            }
            uiState.memoryStatusMessage?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text("System Instructions", style = MaterialTheme.typography.titleMedium)
            Text(
                "Defines the assistant persona. Applying clears chat history.",
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 5,
            )
            Button(
                onClick = { viewModel.applyInstructions(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) { Text("Apply & Reset Chat") }
            if (uiState.showAppliedConfirmation) {
                Text(
                    "Applied. Chat history cleared.",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text("Prompt Templates", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pick a template, edit variables, apply for chat, or send the rendered prompt directly.",
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                style = MaterialTheme.typography.bodySmall,
            )

            uiState.activeTemplate?.let { active ->
                Text(
                    "Active for chat: ${active.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            ExposedDropdownMenuBox(
                expanded = templateMenuExpanded,
                onExpandedChange = { templateMenuExpanded = it },
            ) {
                OutlinedTextField(
                    value = uiState.selectedTemplate?.name ?: "None",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Template") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(templateMenuExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = templateMenuExpanded,
                    onDismissRequest = { templateMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("None") },
                        onClick = {
                            viewModel.onSelectTemplate(null)
                            templateMenuExpanded = false
                        },
                    )
                    uiState.templates.forEach { tmpl ->
                        DropdownMenuItem(
                            text = { Text(tmpl.name) },
                            onClick = {
                                viewModel.onSelectTemplate(tmpl)
                                templateMenuExpanded = false
                            },
                        )
                    }
                }
            }

            uiState.templateError?.let { error ->
                Text(
                    error,
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            uiState.selectedTemplate?.let { template ->
                Spacer(Modifier.height(12.dp))
                Text(
                    "Variables",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                template.variableNames.forEach { key ->
                    OutlinedTextField(
                        value = uiState.templateVariables[key] ?: "",
                        onValueChange = { viewModel.setVariable(key, it) },
                        label = { Text(key) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        singleLine = key != "text" && key != "code",
                        minLines = if (key == "text" || key == "code") 3 else 1,
                    )
                }

                if (uiState.renderedPreview.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Preview", style = MaterialTheme.typography.labelMedium)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Text(
                            uiState.renderedPreview,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = { viewModel.onSelectTemplate(null) }) {
                        Text("Clear")
                    }
                    OutlinedButton(
                        onClick = { viewModel.applyTemplate() },
                        modifier = Modifier.weight(1f),
                        enabled = uiState.renderedPreview.isNotBlank() &&
                            !uiState.previewHasUnresolvedPlaceholders,
                    ) { Text("Apply Template") }
                    Button(
                        onClick = { viewModel.sendTemplatePrompt() },
                        modifier = Modifier.weight(1f),
                        enabled = uiState.renderedPreview.isNotBlank() &&
                            !uiState.previewHasUnresolvedPlaceholders,
                    ) { Text("Send as Prompt →") }
                }
                if (uiState.showTemplateAppliedConfirmation) {
                    Text(
                        "Template applied. Chat messages will use this template.",
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label, 
            style = MaterialTheme.typography.bodySmall, 
            modifier = Modifier.weight(1f),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
