package io.github.bgaurav7.edgekernel.sample.presentation.lab

import android.content.Context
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
import java.util.Locale

internal fun share(context: Context, json: String) {
    val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_TEXT, json)
    context.startActivity(Intent.createChooser(send, "Share report"))
}

@Composable
internal fun Mono(text: String) = Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())

@Composable
internal fun LabColumn(content: @Composable () -> Unit) = Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) { content() }

@Composable
internal fun ChoiceRow(label: String, options: List<Int>, selected: Int, locked: Boolean, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.padding(top = 8.dp))
        options.forEach { n -> FilterChip(n == selected, { onSelect(n) }, { Text("$n") }, enabled = !locked) }
    }
}

@Composable
internal fun RunControls(running: Boolean, runLabel: String, onRun: () -> Unit, onStop: () -> Unit) {
    if (running) OutlinedButton(onClick = onStop) { Text("Stop") } else Button(onClick = onRun) { Text(runLabel) }
}

@Composable
fun BackendsScreen(viewModel: BackendsViewModel) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    LabColumn {
        Text("Same short prompt, 32 tokens, on each backend. One that cannot run shows as unavailable.")
        RunControls(state.running, "Run backends", viewModel::run, viewModel::stop)
        if (state.status.isNotEmpty()) Text(state.status)
        if (state.results.isNotEmpty()) {
            Mono("Backend      TTFT ms  Tok/s  Tok")
            state.results.forEach { r ->
                Mono(
                    if (r.available) String.format(Locale.US, "%-10s %8.0f %6.1f %4d", r.backend, r.ttftMs, r.tokensPerSec, r.tokens)
                    else "${r.backend.padEnd(10)} unavailable: ${r.error.take(80)}",
                )
            }
        }
        if (state.report.isNotEmpty()) Button(onClick = { share(context, state.report) }) { Text("Share report (JSON)") }
    }
}

@Composable
fun AccuracyScreen(viewModel: AccuracyViewModel) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    LabColumn {
        ChoiceRow("Questions", listOf(10, 25, 100), state.count, state.running, viewModel::setCount)
        RunControls(state.running, "Run accuracy", viewModel::run, viewModel::stop)
        if (state.status.isNotEmpty()) Text(state.status)
        if (state.error.isNotEmpty()) Text(state.error, color = MaterialTheme.colorScheme.error)
        state.result?.let { r ->
            Text("Score", style = MaterialTheme.typography.titleSmall)
            Mono(String.format(Locale.US, "%d/%d correct (%.0f%%) in %.1f s", r.correct, r.answered, r.accuracy * 100, r.elapsedMs / 1000))
            Text("By subject", style = MaterialTheme.typography.titleSmall)
            r.bySubject.forEach { (subject, v) -> Mono(String.format(Locale.US, "%-26s %d/%d", subject.take(26), v.first, v.second)) }
        }
        if (state.report.isNotEmpty()) Button(onClick = { share(context, state.report) }) { Text("Share report (JSON)") }
    }
}

@Composable
fun EdgeEvalScreen(viewModel: EdgeEvalViewModel) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    LabColumn {
        ChoiceRow("Samples", listOf(10, 25, 100), state.limit, state.running, viewModel::setLimit)
        RunControls(state.running, "Run EdgeMMEval", viewModel::run, viewModel::stop)
        if (state.status.isNotEmpty()) Text(state.status)
        if (state.error.isNotEmpty()) Text(state.error, color = MaterialTheme.colorScheme.error)
        state.result?.let { r ->
            Text("Result", style = MaterialTheme.typography.titleSmall)
            Mono(String.format(Locale.US, "%d/%d passed (%.0f%%) in %.1f s", r.passed, r.outcomes.size, r.passRate * 100, r.elapsedMs / 1000))
            r.byModality.forEach { (m, v) -> Mono(String.format(Locale.US, "%-10s %d/%d", m, v.first, v.second)) }
            Text("Samples", style = MaterialTheme.typography.titleSmall)
            r.outcomes.forEach { o -> Mono(String.format(Locale.US, "%-8s %-5s %.2f %s", o.sample.testId, if (o.score.passed) "pass" else "FAIL", o.score.value, o.score.method)) }
        }
        if (state.report.isNotEmpty()) Button(onClick = { share(context, state.report) }) { Text("Share report (JSON)") }
    }
}
