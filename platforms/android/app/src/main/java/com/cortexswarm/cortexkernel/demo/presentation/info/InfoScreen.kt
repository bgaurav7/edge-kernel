package com.cortexswarm.cortexkernel.demo.presentation.info

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoScreen(
    viewModel: InfoViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()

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
            InfoCard(title = "Connector") {
                Text("Type: ${uiState.connectorName}")
                Text("Model ID: ${uiState.modelId}", modifier = Modifier.padding(top = 4.dp))
                Text("Turns: ${uiState.turnCount}", modifier = Modifier.padding(top = 4.dp))
            }
            InfoCard(
                title = "SDK",
                modifier = Modifier.padding(top = 12.dp),
            ) {
                Text("Phase 2 — ChatCompletionAgent")
                Text(
                    "CortexKernel · ServiceRegistry · ChatHistory · ChatCompletionAgent",
                    modifier = Modifier.padding(top = 4.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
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
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
            )
            Column(modifier = Modifier.padding(top = 8.dp)) {
                content()
            }
        }
    }
}
