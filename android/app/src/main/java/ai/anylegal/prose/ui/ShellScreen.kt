package ai.anylegal.prose.ui

import ai.anylegal.prose.ShellSetup
import ai.anylegal.prose.runtime.ReleaseAssets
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
    setup: ShellSetup,
    installed: Boolean,
    status: String,
    installing: Boolean,
    output: String,
    busy: Boolean,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
    onBootstrap: () -> Unit,
    onRun: (String) -> Unit,
) {
    var command by remember { mutableStateOf("python3 -V && uname -m") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Ubuntu shell (proot)", style = MaterialTheme.typography.titleMedium)
        Text(
            "proot is inside this APK, so it can start on every Android version. Download the " +
                "Ubuntu arm64 rootfs once; the app checks its SHA-256 against the value pinned in " +
                "the source before it unpacks anything. No root, no Docker.",
            style = MaterialTheme.typography.bodySmall,
        )

        when (setup) {
            is ShellSetup.Downloading -> DownloadCard(setup)
            is ShellSetup.Error -> ErrorCard(setup, onDownload)
            ShellSetup.Ready -> ReadyCard(onRemove)
            ShellSetup.Absent -> AbsentCard(
                status = status,
                installing = installing,
                onDownload = onDownload,
            )
        }

        if (installed) {
            Text("Run a command", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("command") },
                maxLines = 3,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onRun(command) }, enabled = !busy && command.isNotBlank()) {
                    Text("Run")
                }
                TextButton(onClick = onBootstrap, enabled = !busy) {
                    Text("Install legal packages")
                }
            }
            Text(
                "Install legal packages runs apt in one step: python3, python-docx, lxml, " +
                    "poppler-utils and pandoc. It is safe to run again.",
                style = MaterialTheme.typography.labelSmall,
            )

            Text("Output", style = MaterialTheme.typography.titleSmall)
            Card(Modifier.fillMaxWidth().height(260.dp)) {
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
                "The shell has no sandbox beyond the app's own storage. Do not run code you do not " +
                    "trust: it can read the app's files and reach the network.",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun AbsentCard(status: String, installing: Boolean, onDownload: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Status: $status", style = MaterialTheme.typography.titleSmall)
            Text(
                "Ubuntu rootfs " + ReleaseAssets.megabytes(ReleaseAssets.ROOTFS_SIZE_BYTES) +
                    ", arm64 only. About 2 GB free space is needed while it unpacks.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Expected SHA-256: " + ReleaseAssets.ROOTFS_SHA256.take(16) +
                    "… A mismatch stops the install and nothing is unpacked.",
                style = MaterialTheme.typography.labelSmall,
            )
            Button(onClick = onDownload, enabled = !installing) {
                Text("Download Ubuntu rootfs")
            }
            Text(
                "The legal tools, the model and MCP work without the shell. This download only adds " +
                    "Python, pandoc and PDF tools.",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun DownloadCard(state: ShellSetup.Downloading) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Downloading", style = MaterialTheme.typography.titleSmall)
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(state.stage, style = MaterialTheme.typography.bodySmall)
            if (state.percent >= 0) {
                Text("${state.percent}%", style = MaterialTheme.typography.labelSmall)
            }
            Text(
                "The bytes are hashed while they arrive. Nothing is unpacked until the SHA-256 matches.",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun ErrorCard(state: ShellSetup.Error, onDownload: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Download stopped", style = MaterialTheme.typography.titleSmall)
            Text(state.message, style = MaterialTheme.typography.bodySmall)
            Button(onClick = onDownload) { Text("Try again") }
            Text(
                "The legal tools, the model and MCP still work without the shell.",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun ReadyCard(onRemove: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Status: ready", style = MaterialTheme.typography.titleSmall)
            Text(
                "The Ubuntu rootfs downloaded, matched its pinned SHA-256, and unpacked.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = onRemove) { Text("Remove downloaded rootfs") }
        }
    }
}
