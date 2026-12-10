package ai.anylegal.prose

import android.app.Application
import ai.anylegal.prose.agent.AgentCore
import ai.anylegal.prose.agent.ToolRegistry
import ai.anylegal.prose.agent.TranscriptEntry
import ai.anylegal.prose.runtime.InstallProgress
import ai.anylegal.prose.runtime.McpRuntime
import ai.anylegal.prose.runtime.ProotRuntime
import ai.anylegal.prose.runtime.RootfsInstaller
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SettingsStore(application)

    private val _settings = MutableStateFlow(store.load())
    val settings: StateFlow<AppSettings> = _settings

    private val proot = ProotRuntime(application, { _settings.value.compatMode }, BuildConfig.BUNDLED_PROOT)
    private val installer = RootfsInstaller(proot, application.cacheDir)
    private val mcp = McpRuntime { _settings.value.mcpUrl to _settings.value.mcpToken }
    private val registry = ToolRegistry(proot, mcp, proot.workspaceDir)
    private val agent = AgentCore({ _settings.value }, registry)

    private val _messages = MutableStateFlow<List<TranscriptEntry>>(emptyList())
    val messages: StateFlow<List<TranscriptEntry>> = _messages

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _installed = MutableStateFlow(proot.isInstalled())
    val installed: StateFlow<Boolean> = _installed

    private val _status = MutableStateFlow(proot.missingReason())
    val status: StateFlow<String> = _status

    private val _progress = MutableStateFlow<InstallProgress?>(null)
    val progress: StateFlow<InstallProgress?> = _progress

    private val _installing = MutableStateFlow(false)
    val installing: StateFlow<Boolean> = _installing

    private val _shellOutput = MutableStateFlow("")
    val shellOutput: StateFlow<String> = _shellOutput

    private val _shellBusy = MutableStateFlow(false)
    val shellBusy: StateFlow<Boolean> = _shellBusy

    fun saveSettings(updated: AppSettings) {
        store.save(updated)
        _settings.value = updated
        _status.value = proot.missingReason()
    }

    fun send(text: String) {
        if (text.isBlank() || _busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                agent.run(text) { entry ->
                    _messages.value = _messages.value + entry
                }
            } catch (e: Exception) {
                _messages.value = _messages.value + TranscriptEntry(
                    "error",
                    e.message ?: e.javaClass.simpleName,
                )
            } finally {
                _busy.value = false
            }
        }
    }

    fun clearChat() {
        agent.reset()
        _messages.value = emptyList()
    }

    fun installRootfs() {
        if (_installing.value) return
        _installing.value = true
        _progress.value = InstallProgress("starting")
        viewModelScope.launch {
            try {
                installer.install(_settings.value.rootfsUrl) { progress ->
                    _progress.value = progress
                    if (progress.stage == "installed") {
                        _installed.value = true
                        _status.value = proot.missingReason()
                    }
                }
            } catch (e: Exception) {
                _status.value = "Install failed: ${e.message}"
            } finally {
                _installing.value = false
                _installed.value = proot.isInstalled()
            }
        }
    }

    fun uninstallRootfs() {
        installer.uninstall()
        _installed.value = false
        _status.value = proot.missingReason()
        _progress.value = null
        _shellOutput.value = ""
    }

    fun runShell(command: String) {
        if (command.isBlank() || _shellBusy.value) return
        _shellBusy.value = true
        viewModelScope.launch {
            _shellOutput.value = _shellOutput.value + "\n$ " + command + "\n"
            val result = runCatching { proot.runRaw(command, timeoutSeconds = 300) }
            val text = result.getOrElse {
                ai.anylegal.prose.runtime.TaskResult(
                    ok = false,
                    stderr = it.message ?: "failed",
                    exitCode = 1,
                )
            }
            val rendered = buildString {
                if (text.stdout.isNotBlank()) appendLine(text.stdout)
                if (text.stderr.isNotBlank()) appendLine(text.stderr)
                if (text.stdout.isBlank() && text.stderr.isBlank()) appendLine("(no output)")
                appendLine("[exit ${text.exitCode}]")
            }
            _shellOutput.value = _shellOutput.value + rendered
            _shellBusy.value = false
        }
    }
}
