package ai.anylegal.prose.ui

import ai.anylegal.prose.AppViewModel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

private enum class Tab(val label: String, val icon: ImageVector) {
    Chat("Chat", Icons.Filled.Home),
    Shell("Shell", Icons.Filled.Build),
    Legal("Legal", Icons.Filled.Star),
    Settings("Settings", Icons.Filled.Settings),
}

@Composable
fun AppRoot(viewModel: AppViewModel) {
    var tab by remember { mutableStateOf(Tab.Chat) }

    val messages by viewModel.messages.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val installed by viewModel.installed.collectAsState()
    val status by viewModel.status.collectAsState()
    val shellSetup by viewModel.shellSetup.collectAsState()
    val installing by viewModel.installing.collectAsState()
    val shellOutput by viewModel.shellOutput.collectAsState()
    val shellBusy by viewModel.shellBusy.collectAsState()
    val files by viewModel.files.collectAsState()
    val importing by viewModel.importing.collectAsState()
    val settings by viewModel.settings.collectAsState()

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry,
                        onClick = { tab = entry },
                        icon = { Icon(entry.icon, contentDescription = entry.label) },
                        label = { Text(entry.label) },
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                Tab.Chat -> ChatScreen(
                    messages = messages,
                    busy = busy,
                    hasApiKey = settings.apiKey.isNotBlank(),
                    files = files,
                    importing = importing,
                    onSend = viewModel::send,
                    onClear = viewModel::clearChat,
                    onOpenSettings = { tab = Tab.Settings },
                    onImport = viewModel::importDocuments,
                )
                Tab.Shell -> ShellScreen(
                    setup = shellSetup,
                    installed = installed,
                    status = status,
                    installing = installing,
                    output = shellOutput,
                    busy = shellBusy,
                    onDownload = viewModel::downloadShell,
                    onRemove = viewModel::uninstallShell,
                    onBootstrap = viewModel::bootstrapPackages,
                    onRun = viewModel::runShell,
                )
                Tab.Legal -> LegalScreen()
                Tab.Settings -> SettingsScreen(
                    settings = settings,
                    onSave = viewModel::saveSettings,
                )
            }
        }
    }
}
