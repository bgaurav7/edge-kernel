package io.github.bgaurav7.edgekernel.sample.presentation.lab

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.bgaurav7.edgekernel.lab.PerformanceReport
import io.github.bgaurav7.edgekernel.lab.Stats
import java.util.Locale

@Composable
fun PerformanceScreen(viewModel: PerformanceViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Choice("Iterations", listOf(3, 5, 10), state.iterations, state.running, viewModel::setIterations)
        Choice("Warm-ups", listOf(0, 1, 2), state.warmups, state.running, viewModel::setWarmups)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Prompt", modifier = Modifier.padding(top = 8.dp))
            FilterChip(!state.longPrompt, { viewModel.setLongPrompt(false) }, { Text("Short") }, enabled = !state.running)
            FilterChip(state.longPrompt, { viewModel.setLongPrompt(true) }, { Text("Long") }, enabled = !state.running)
        }
        if (state.running) {
            OutlinedButton(onClick = viewModel::stop) { Text("Stop") }
        } else {
            Button(onClick = viewModel::run) { Text("Run benchmark") }
        }
        if (state.status.isNotEmpty()) Text(state.status)
        if (state.error.isNotEmpty()) Text(state.error, color = MaterialTheme.colorScheme.error)
        if (state.runs.isNotEmpty()) RunTable(state)
        state.report?.let { report ->
            Summary(report)
            DeviceBlock(report.device)
            Button(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_TEXT, report.toJson())
                context.startActivity(Intent.createChooser(send, "Share report"))
            }) { Text("Share report (JSON)") }
        }
    }
}

@Composable
private fun Choice(label: String, options: List<Int>, selected: Int, locked: Boolean, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.padding(top = 8.dp))
        options.forEach { n -> FilterChip(n == selected, { onSelect(n) }, { Text("$n") }, enabled = !locked) }
    }
}

@Composable
private fun RunTable(state: PerformanceUiState) {
    Text("Runs", style = MaterialTheme.typography.titleSmall)
    Mono(" #    TTFT  Total  Tok Tok/s  MemΔ")
    var measured = 0
    state.runs.forEachIndexed { i, r ->
        val label = if (r.warmup) "W${i + 1}" else "${++measured}"
        Mono(
            String.format(
                Locale.US, "%2s %6.0f %6.0f %4d %5.1f %5.1f",
                label, r.ttftMs, r.totalMs, r.tokens, r.tokensPerSec, r.memDeltaMb,
            ),
        )
    }
}

@Composable
private fun Summary(report: PerformanceReport) {
    val s = report.summary
    Text("Summary (${report.model}, ${report.backend}, ${report.prompt} prompt)", style = MaterialTheme.typography.titleSmall)
    Mono("            min  median     p95     max    mean")
    Mono(stats("TTFT ms", s.ttft))
    Mono(stats("Total ms", s.total))
    Mono(String.format(Locale.US, "Tok/s median %.1f", s.tokensPerSecMedian))
    Mono(String.format(Locale.US, "Mem Δ max %.1f MB (%s)", s.memDeltaMaxMb, if (s.memStable) "stable" else "growing"))
}

private fun stats(label: String, s: Stats) =
    String.format(Locale.US, "%-9s %5.0f %7.0f %7.0f %7.0f %7.0f", label, s.min, s.median, s.p95, s.max, s.mean)

@Composable
private fun DeviceBlock(device: Map<String, String>) {
    Text("Device", style = MaterialTheme.typography.titleSmall)
    device.forEach { (k, v) -> Mono("$k: $v") }
}

@Composable
private fun Mono(text: String) = Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
