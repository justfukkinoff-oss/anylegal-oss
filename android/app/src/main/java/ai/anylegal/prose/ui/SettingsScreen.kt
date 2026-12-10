package ai.anylegal.prose.ui

import ai.anylegal.prose.AppSettings
import ai.anylegal.prose.BuildInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(settings: AppSettings, onSave: (AppSettings) -> Unit) {
    var baseUrl by remember(settings) { mutableStateOf(settings.providerBaseUrl) }
    var apiKey by remember(settings) { mutableStateOf(settings.apiKey) }
    var model by remember(settings) { mutableStateOf(settings.model) }
    var mcpUrl by remember(settings) { mutableStateOf(settings.mcpUrl) }
    var mcpToken by remember(settings) { mutableStateOf(settings.mcpToken) }
    var rootfsUrl by remember(settings) { mutableStateOf(settings.rootfsUrl) }
    var compat by remember(settings) { mutableStateOf(settings.compatMode) }
    var saved by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.titleMedium)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Model", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("OpenAI-compatible base URL") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Model id") },
                    singleLine = true,
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("MCP server (optional)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "HTTP MCP endpoint for tools the phone cannot run, for example a court " +
                        "records or citation lookup server.",
                    style = MaterialTheme.typography.labelSmall,
                )
                OutlinedTextField(
                    value = mcpUrl,
                    onValueChange = { mcpUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("MCP URL") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = mcpToken,
                    onValueChange = { mcpToken = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("MCP token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ubuntu rootfs", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = rootfsUrl,
                    onValueChange = { rootfsUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Rootfs tarball URL") },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = compat, onCheckedChange = { compat = it })
                    Text(
                        "  Compatibility mode (PROOT_NO_SECCOMP) for older kernels",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Button(onClick = {
            onSave(
                settings.copy(
                    providerBaseUrl = baseUrl.trim(),
                    apiKey = apiKey.trim(),
                    model = model.trim(),
                    mcpUrl = mcpUrl.trim(),
                    mcpToken = mcpToken.trim(),
                    rootfsUrl = rootfsUrl.trim(),
                    compatMode = compat,
                )
            )
            saved = true
        }) { Text("Save") }

        if (saved) {
            Text("Saved.", style = MaterialTheme.typography.labelSmall)
        }

        Text(
            "AnyLegal Pro Se is software, not a lawyer. It stores no telemetry. Prompts and file " +
                "excerpts you send go to the model provider you configure.",
            style = MaterialTheme.typography.labelSmall,
        )
        Text(
            "MIT license with additional terms. Build: " + BuildInfo.describe(),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
