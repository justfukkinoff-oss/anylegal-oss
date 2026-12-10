package ai.anylegal.prose

import android.app.Application
import ai.anylegal.prose.agent.AgentCore
import ai.anylegal.prose.agent.ToolRegistry
import ai.anylegal.prose.agent.TranscriptEntry
import ai.anylegal.prose.runtime.InstallProgress
import ai.anylegal.prose.runtime.McpRuntime
import ai.anylegal.prose.runtime.ProotAssets
import ai.anylegal.prose.runtime.ProotBundleInstaller
import ai.anylegal.prose.runtime.ProotRuntime
import ai.anylegal.prose.runtime.RootfsInstaller
import ai.anylegal.prose.runtime.TaskResult
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the Shell tab shows. */
sealed interface ShellSetup {
    /** No proot bundle and no rootfs yet. The tab offers the verified download. */
    data object Absent : ShellSetup

    data class Downloading(val stage: String, val percent: Int = -1) : ShellSetup

    /** A failed download or a checksum mismatch. [message] is shown as it is. */
    data class Error(val message: String) : ShellSetup

    /** Both parts are in place. The user can run commands. */
    data object Ready : ShellSetup
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SettingsStore(application)

    private val _settings = MutableStateFlow(store.load())
    val settings: StateFlow<AppSettings> = _settings

    private val proot = ProotRuntime(application, { _settings.value.compatMode }, BuildConfig.BUNDLED_PROOT)
    private val installer = RootfsInstaller(proot, application.cacheDir)
    private val bundleInstaller = ProotBundleInstaller(application, installer)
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

    private val _shellSetup = MutableStateFlow<ShellSetup>(
        if (proot.isInstalled()) ShellSetup.Ready else ShellSetup.Absent
    )
    val shellSetup: StateFlow<ShellSetup> = _shellSetup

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

    /**
     * One user action. The FOSS build first fetches the proot bundle, then the
     * Ubuntu rootfs; both are checked against the SHA-256 pinned in ProotAssets.
     * The direct build only fetches the rootfs, as before.
     */
    fun downloadShell() {
        if (_installing.value) return
        _installing.value = true
        viewModelScope.launch {
            try {
                if (!BuildConfig.BUNDLED_PROOT) {
                    _shellSetup.value = ShellSetup.Downloading("proot bundle", -1)
                    bundleInstaller.installProot { progress ->
                        _shellSetup.value = ShellSetup.Downloading(
                            stage = downloadLabel("proot bundle", progress, ProotAssets.PROOT_SIZE_BYTES),
                            percent = progress.percent,
                        )
                    }
                }
                _shellSetup.value = ShellSetup.Downloading("rootfs", -1)
                installer.install(
                    url = _settings.value.rootfsUrl,
                    expectedSha256 = if (BuildConfig.BUNDLED_PROOT) null else ProotAssets.ROOTFS_SHA256,
                ) { progress ->
                    _shellSetup.value = ShellSetup.Downloading(
                        stage = downloadLabel("rootfs", progress, ProotAssets.ROOTFS_SIZE_BYTES),
                        percent = progress.percent,
                    )
                }
                _shellSetup.value = ShellSetup.Ready
            } catch (e: Exception) {
                _shellSetup.value = ShellSetup.Error(e.message ?: e.javaClass.simpleName)
            } finally {
                _installing.value = false
                _installed.value = proot.isInstalled()
                _status.value = proot.missingReason()
            }
        }
    }

    private fun downloadLabel(part: String, progress: InstallProgress, total: Long): String {
        val detail = progress.detail.ifBlank { ProotAssets.megabytes(total) }
        val percent = if (progress.percent >= 0) " ${progress.percent}%" else ""
        return "$part: ${progress.stage}$percent ($detail)"
    }

    fun uninstallShell() {
        installer.uninstall()
        bundleInstaller.uninstall()
        _installed.value = false
        _status.value = proot.missingReason()
        _shellSetup.value = ShellSetup.Absent
        _shellOutput.value = ""
    }

    fun runShell(command: String) {
        if (command.isBlank() || _shellBusy.value) return
        _shellBusy.value = true
        viewModelScope.launch {
            _shellOutput.value = _shellOutput.value + "\n$ " + command + "\n"
            val result = runCatching { proot.runRaw(command, timeoutSeconds = 300) }
            val text = result.getOrElse {
                TaskResult(ok = false, stderr = it.message ?: "failed", exitCode = 1)
            }
            val rendered = buildString {
                if (text.stdout.isNotBlank()) appendLine(text.stdout)
                if (text.stderr.isNotBlank()) appendLine(text.stderr)
                if (text.stdout.isBlank() && text.stderr.isBlank()) appendLine("(no output)")
                appendLine("[exit ${text.exitCode}]")
                if (text.note.isNotBlank()) appendLine(text.note)
            }
            _shellOutput.value = _shellOutput.value + rendered
            _shellBusy.value = false
        }
    }
}
