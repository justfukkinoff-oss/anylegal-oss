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
    bundled: Boolean,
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

    if (!bundled) {
        FossShellNotice()
        return
    }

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

/**
 * Shown by the F-Droid flavor, which carries no proot binary and no rootfs.
 * It says what is missing, why, and what still works, so the app degrades in
 * an explainable way instead of failing silently.
 */
@Composable
private fun FossShellNotice() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Ubuntu shell", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Not available in this build", style = MaterialTheme.typography.titleSmall)
                Text(
                    "This is the F-Droid build. It contains no proot binary and no Ubuntu " +
                        "rootfs, because F-Droid does not accept prebuilt binaries in the APK. " +
                        "Android also blocks a downloaded binary from running, so fetching proot " +
                        "at run time cannot work on Android 10 or later.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "For a local Python and pandoc shell, install the Direct APK from the same " +
                        "release page. Both builds share every other feature.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("What works here", style = MaterialTheme.typography.titleSmall)
                Text("• Habeas deadline and gate screen, offline, no key needed", style = MaterialTheme.typography.bodySmall)
                Text("• Model chat for criminal defense and § 2254 / § 2255 work", style = MaterialTheme.typography.bodySmall)
                Text("• Workspace notes and drafts saved on the device", style = MaterialTheme.typography.bodySmall)
                Text(
                    "• Code and document tools through an MCP server set in Settings",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Text(
            "Nothing leaves this device except the model and MCP calls you configure.",
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
