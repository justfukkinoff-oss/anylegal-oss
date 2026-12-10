package ai.anylegal.prose.ui

import ai.anylegal.prose.runtime.InstallProgress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
fun ShellScreen(
    installed: Boolean,
    status: String,
    progress: InstallProgress?,
    installing: Boolean,
    output: String,
    busy: Boolean,
    onInstall: () -> Unit,
    onRemove: () -> Unit,
    onRun: (String) -> Unit,
) {
    var command by remember { mutableStateOf("python3 -V && uname -m") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Ubuntu shell (proot)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Optional download. Gives the agent Python, Node, python-docx, pandoc and lxml " +
                "inside an Ubuntu arm64 rootfs. No root, no Docker. About 400 MB on disk.",
            style = MaterialTheme.typography.bodySmall,
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (installed) "Status: installed" else "Status: $status")
                if (installing) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        progress?.let { "${it.stage} ${it.detail}".trim() } ?: "starting",
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (progress != null && progress.percent >= 0) {
                        Text("${progress.percent}%", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onInstall, enabled = !installing) {
                        Text(if (installed) "Reinstall" else "Download Ubuntu rootfs")
                    }
                    OutlinedButton(onClick = onRemove, enabled = installed && !installing) {
                        Text("Remove")
                    }
                }
            }
        }

        Text("Run a command", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = command,
            onValueChange = { command = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("command") },
            maxLines = 3,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onRun(command) },
                enabled = installed && !busy && command.isNotBlank(),
            ) { Text("Run") }
            TextButton(onClick = { command = "apt-get update && apt-get install -y pandoc" }) {
                Text("pandoc")
            }
            TextButton(onClick = { command = "python3 -c \"import docx, lxml; print('docx ok')\"" }) {
                Text("check libs")
            }
        }

        Text("Output", style = MaterialTheme.typography.titleSmall)
        Card(Modifier.fillMaxWidth().height(280.dp)) {
            Text(
                output.ifBlank { "(no output yet)" },
                modifier = Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(8.dp),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }

        Text(
            "The shell has no sandbox beyond the app's own storage. Do not run code you do not trust: " +
                "it can read the app's files and reach the network.",
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
