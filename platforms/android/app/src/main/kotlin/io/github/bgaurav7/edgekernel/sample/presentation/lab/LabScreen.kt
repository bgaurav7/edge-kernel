package io.github.bgaurav7.edgekernel.sample.presentation.lab

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Device measurements. The screens listed here are not built yet. */
@Composable
fun LabScreen(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        listOf("Performance", "Backends", "Accuracy").forEach { name ->
            ListItem(
                headlineContent = { Text(name) },
                supportingContent = { Text("Not available yet") },
            )
        }
    }
}
