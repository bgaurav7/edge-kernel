package io.github.bgaurav7.edgekernel.sample.presentation.planner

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

/** The model plans tool steps as JSON; the app checks the plan, then runs the steps in order. */
@Composable
fun PlannerScreen(viewModel: PlannerViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = state.goal,
            onValueChange = viewModel::onGoalChange,
            label = { Text("Goal") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = viewModel::run, enabled = !state.running) {
            Text(if (state.running) "Planning…" else "Plan and run")
        }
        Text(state.output)
    }
}
