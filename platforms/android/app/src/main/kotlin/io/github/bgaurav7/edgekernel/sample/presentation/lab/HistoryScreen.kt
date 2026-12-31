package io.github.bgaurav7.edgekernel.sample.presentation.lab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import io.github.bgaurav7.edgekernel.lab.RunHistory
import io.github.bgaurav7.edgekernel.lab.SavedRun
import java.text.DateFormat
import java.util.Date

/** Past Lab runs on this device. Tap one to read its JSON, share it or delete it. */
@Composable
fun HistoryScreen(history: RunHistory) {
    val context = LocalContext.current
    var runs by remember { mutableStateOf(history.list()) }
    var open by remember { mutableStateOf<SavedRun?>(null) }
    val current = open
    LabColumn {
        if (current != null) {
            Text("${current.kind}: ${current.headline}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { share(context, current.json) }) { Text("Share report (JSON)") }
                OutlinedButton(onClick = { history.delete(current.name); runs = history.list(); open = null }) { Text("Delete") }
                OutlinedButton(onClick = { open = null }) { Text("Close") }
            }
            Mono(current.json)
        } else if (runs.isEmpty()) {
            Text("No runs yet. Run Performance, Backends, Accuracy or EdgeMMEval and it appears here.")
        } else {
            runs.forEach { r ->
                ListItem(
                    headlineContent = { Text("${r.kind}: ${r.headline}") },
                    supportingContent = { Text(DateFormat.getDateTimeInstance().format(Date(r.timestamp))) },
                    modifier = Modifier.clickable { open = r },
                )
            }
        }
    }
}
