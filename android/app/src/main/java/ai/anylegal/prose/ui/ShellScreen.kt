package ai.anylegal.prose.ui

import ai.anylegal.prose.ShellSetup
import ai.anylegal.prose.runtime.ProotAssets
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
    setup: ShellSetup,
    installed: Boolean,
    status: String,
    installing: Boolean,
    output: String,
    busy: Boolean,
    onDownload: () -> Unit,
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
            if (bundled) {
                "proot is inside this APK. Download the Ubuntu arm64 rootfs once, then run " +
                    "Python, pandoc and python-docx inside it. No root, no Docker."
            } else {
                "This F-Droid build carries no binaries. Download the proot bundle and the " +
                    "Ubuntu arm64 rootfs here: the app checks each file against a SHA-256 that is " +
                    "pinned in the source before it unpacks anything."
            },
            style = MaterialTheme.typography.bodySmall,
        )

        when (setup) {
            is ShellSetup.Downloading -> DownloadCard(setup)
            is ShellSetup.Error -> ErrorCard(setup, onDownload)
            ShellSetup.Ready -> ReadyCard(bundled, onRemove)
            ShellSetup.Absent -> AbsentCard(
                bundled = bundled,
                status = status,
                installed = installed,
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
                Button(
                    onClick = { onRun(command) },
                    enabled = !busy && command.isNotBlank(),
                ) { Text("Run") }
                TextButton(onClick = { command = "apt-get update && apt-get install -y pandoc" }) {
                    Text("pandoc")
                }
                TextButton(onClick = { command = "python3 -c \"import docx, lxml; print('docx ok')\"" }) {
                    Text("check libs")
                }
            }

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
                "The shell has no sandbox beyond the app's own storage. Do not run code you do not trust: " +
                    "it can read the app's files and reach the network.",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun AbsentCard(
    bundled: Boolean,
    status: String,
    installed: Boolean,
    installing: Boolean,
    onDownload: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (installed) "Status: installed" else "Status: $status",
                style = MaterialTheme.typography.titleSmall,
            )
            if (!bundled) {
                Text(
                    "proot bundle " + ProotAssets.megabytes(ProotAssets.PROOT_SIZE_BYTES) +
                        ", Ubuntu rootfs " + ProotAssets.megabytes(ProotAssets.ROOTFS_SIZE_BYTES) +
                        ". Both are arm64 only.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Expected SHA-256: proot " + ProotAssets.PROOT_SHA256.take(16) + "…, rootfs " +
                        ProotAssets.ROOTFS_SHA256.take(16) + "… A mismatch stops the install and " +
                        "nothing is unpacked.",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Button(onClick = onDownload, enabled = !installing) {
                Text(
                    when {
                        bundled && installed -> "Reinstall rootfs"
                        bundled -> "Download Ubuntu rootfs"
                        else -> "Download proot bundle and rootfs"
                    }
                )
            }
            if (!bundled) {
                Text(
                    "Note: Android 10 and later refuse to start a binary from app storage. The " +
                        "download still verifies and unpacks, and the app reports the exact result " +
                        "if the system blocks proot. The Direct APK has proot inside the APK and works " +
                        "on every version.",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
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
                "Each file is checked against its pinned SHA-256 before it is unpacked.",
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onDownload) { Text("Try again") }
            }
            Text(
                "The legal tools, the model and MCP still work without the shell.",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun ReadyCard(bundled: Boolean, onRemove: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Status: ready", style = MaterialTheme.typography.titleSmall)
            Text(
                if (bundled) "proot (from the APK) and the Ubuntu rootfs are in place."
                else "proot bundle and Ubuntu rootfs downloaded, verified and unpacked.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = onRemove) { Text("Remove downloaded files") }
        }
    }
}
