package io.github.bgaurav7.edgekernel.sample.presentation.structured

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The model fills in a fixed schema; the result is checked before it is shown. */
@Composable
fun StructuredScreen(viewModel: StructuredViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = state.text,
            onValueChange = viewModel::onTextChange,
            label = { Text("Text about a person") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = viewModel::run, enabled = !state.running) {
            Text(if (state.running) "Extracting…" else "Extract")
        }
        state.card?.let {
            Text("Name: ${it.name}\nAge: ${it.age}\nCity: ${it.city}")
        }
        if (state.error.isNotEmpty()) Text(state.error)
    }
}
