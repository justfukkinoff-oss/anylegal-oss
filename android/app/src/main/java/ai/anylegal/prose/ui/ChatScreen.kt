package ai.anylegal.prose.ui

import ai.anylegal.prose.agent.TranscriptEntry
import ai.anylegal.prose.runtime.DocumentStore
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
fun ChatScreen(
    messages: List<TranscriptEntry>,
    busy: Boolean,
    hasApiKey: Boolean,
    files: List<String>,
    importing: Boolean,
    onSend: (String) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit,
    onImport: (List<Uri>) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) onImport(uris)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("AnyLegal Pro Se", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Criminal defense + federal habeas corpus",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { picker.launch(DocumentStore.MIME_TYPES) },
                    enabled = !importing,
                ) {
                    Icon(Icons.Filled.AttachFile, contentDescription = null)
                    Text("  Add documents")
                }
                TextButton(onClick = onClear, enabled = !busy) { Text("Clear") }
            }
        }

        if (importing) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.width(16.dp))
                Text("  copying documents", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (files.isNotEmpty()) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Case documents (" + files.size + ")",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    files.take(8).forEach { name ->
                        Text("• " + name, style = MaterialTheme.typography.bodySmall)
                    }
                    if (files.size > 8) {
                        Text("and " + (files.size - 8) + " more", style = MaterialTheme.typography.labelSmall)
                    }
                    Text(
                        "Ask: \"read the documents and list every date and deadline\".",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        } else {
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("No case documents yet", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Add the judgment, the docket sheet, state court orders or prison mail " +
                            "receipts with Add documents. PDF, DOCX and TXT. The agent reads them " +
                            "from the workspace and quotes them.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(
                        onClick = { picker.launch(DocumentStore.MIME_TYPES) },
                        enabled = !importing,
                    ) { Text("Add case documents") }
                }
            }
        }

        if (!hasApiKey) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("No API key yet.", style = MaterialTheme.typography.titleSmall)
                    Text("Add an OpenAI-compatible key and model in Settings. The legal calculators work without it.")
                    TextButton(onClick = onOpenSettings) { Text("Open Settings") }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(messages) { entry -> MessageBubble(entry) }
        }

        if (busy) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.width(16.dp))
                Text("  working", style = MaterialTheme.typography.labelSmall)
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                label = { Text("Ask about a case, a deadline, a motion") },
                maxLines = 6,
            )
            Button(
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty()) {
                        input = ""
                        onSend(text)
                    }
                },
                enabled = !busy && input.isNotBlank(),
                modifier = Modifier.padding(start = 8.dp),
            ) { Text("Send") }
        }
    }
}

@Composable
private fun MessageBubble(entry: TranscriptEntry) {
    val (background, label) = when (entry.role) {
        "user" -> MaterialTheme.colorScheme.primary to "you"
        "assistant" -> MaterialTheme.colorScheme.surfaceVariant to "agent"
        "tool" -> MaterialTheme.colorScheme.surface to "tool"
        else -> MaterialTheme.colorScheme.errorContainer to "error"
    }
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(Modifier.background(background).padding(10.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (entry.role == "user") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                entry.text,
                style = if (entry.role == "tool") MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                fontFamily = if (entry.role == "tool") FontFamily.Monospace else FontFamily.Default,
            )
        }
    }
}
