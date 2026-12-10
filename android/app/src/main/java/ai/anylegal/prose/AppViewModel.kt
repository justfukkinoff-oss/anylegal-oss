package ai.anylegal.prose

import android.app.Application
import android.net.Uri
import ai.anylegal.prose.agent.AgentCore
import ai.anylegal.prose.agent.ToolRegistry
import ai.anylegal.prose.agent.TranscriptEntry
import ai.anylegal.prose.runtime.DocumentStore
import ai.anylegal.prose.runtime.InstallProgress
import ai.anylegal.prose.runtime.McpRuntime
import ai.anylegal.prose.runtime.ProotRuntime
import ai.anylegal.prose.runtime.ReleaseAssets
import ai.anylegal.prose.runtime.RootfsInstaller
import ai.anylegal.prose.runtime.TaskResult
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the Shell tab shows. */
sealed interface ShellSetup {
    /** No rootfs yet. The tab offers the verified download. */
    data object Absent : ShellSetup

    data class Downloading(val stage: String, val percent: Int = -1) : ShellSetup

    /** A failed download or a checksum mismatch. [message] is shown as it is. */
    data class Error(val message: String) : ShellSetup

    /** The rootfs is in place. The user can run commands. */
    data object Ready : ShellSetup
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SettingsStore(application)

    private val _settings = MutableStateFlow(store.load())
    val settings: StateFlow<AppSettings> = _settings

    private val proot = ProotRuntime(application) { _settings.value.compatMode }
    private val installer = RootfsInstaller(proot, application.cacheDir)
    private val documents = DocumentStore(application, proot.workspaceDir)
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

    /** File names in the workspace: the user's documents plus what the agent writes. */
    private val _files = MutableStateFlow(documents.list().map { it.name })
    val files: StateFlow<List<String>> = _files

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing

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
     * Copies the documents the user picked into the workspace, which is the
     * folder the agent reads and the shell sees as /workspace. One code path
     * for PDF, DOCX and plain text.
     */
    fun importDocuments(uris: List<Uri>) {
        if (uris.isEmpty() || _importing.value) return
        _importing.value = true
        viewModelScope.launch {
            val report = runCatching {
                withContext(Dispatchers.IO) { documents.import(uris) }
            }.getOrElse { error ->
                ai.anylegal.prose.runtime.ImportReport(emptyList(), listOf(error.message ?: "import failed"))
            }
            _files.value = documents.list().map { it.name }
            _messages.value = _messages.value + TranscriptEntry("tool", report.summary)
            _importing.value = false
        }
    }

    /**
     * User-initiated, verified download of the Ubuntu rootfs. The bytes are
     * hashed while they arrive and nothing is unpacked unless the digest equals
     * the SHA-256 pinned in ReleaseAssets.
     */
    fun downloadShell() {
        if (_installing.value) return
        _installing.value = true
        viewModelScope.launch {
            try {
                _shellSetup.value = ShellSetup.Downloading("rootfs", -1)
                installer.install(
                    url = _settings.value.rootfsUrl.ifBlank { ReleaseAssets.rootfsUrl },
                    expectedSha256 = ReleaseAssets.ROOTFS_SHA256,
                ) { progress ->
                    _shellSetup.value = ShellSetup.Downloading(
                        stage = downloadLabel(progress),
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

    private fun downloadLabel(progress: InstallProgress): String {
        val detail = progress.detail.ifBlank { ReleaseAssets.megabytes(ReleaseAssets.ROOTFS_SIZE_BYTES) }
        val percent = if (progress.percent >= 0) " ${progress.percent}%" else ""
        return "rootfs: ${progress.stage}$percent ($detail)"
    }

    fun uninstallShell() {
        installer.uninstall()
        _installed.value = false
        _status.value = proot.missingReason()
        _shellSetup.value = ShellSetup.Absent
        _shellOutput.value = ""
    }

    /** One tap: install the packages the legal document work needs. Safe to repeat. */
    fun bootstrapPackages() {
        runShell(BOOTSTRAP_COMMAND)
    }

    fun runShell(command: String) {
        if (command.isBlank() || _shellBusy.value) return
        _shellBusy.value = true
        viewModelScope.launch {
            _shellOutput.value = _shellOutput.value + "\n$ " + command.take(400) + "\n"
            val result = runCatching { proot.runRaw(command, timeoutSeconds = 900) }
            val text = result.getOrElse {
                TaskResult(ok = false, stderr = it.message ?: "failed", exitCode = 1)
            }
            val rendered = buildString {
                if (text.stdout.isNotBlank()) appendLine(text.stdout.takeLast(8000))
                if (text.stderr.isNotBlank()) appendLine(text.stderr.takeLast(8000))
                if (text.stdout.isBlank() && text.stderr.isBlank()) appendLine("(no output)")
                appendLine("[exit ${text.exitCode}]")
                if (text.note.isNotBlank()) appendLine(text.note)
            }
            _shellOutput.value = _shellOutput.value + rendered
            _shellBusy.value = false
        }
    }

    companion object {
        /**
         * Installs what the skills call: python3 with python-docx and lxml,
         * poppler-utils for PDF text, pandoc for markdown to DOCX. Idempotent,
         * so it is also the repair command when a package is missing.
         */
        const val BOOTSTRAP_COMMAND =
            "export DEBIAN_FRONTEND=noninteractive; " +
                "apt-get update && " +
                "apt-get install -y --no-install-recommends " +
                "python3 python3-pip python3-docx python3-lxml poppler-utils pandoc ca-certificates; " +
                "python3 -c \"import docx, lxml; print('python-docx and lxml ok')\"; " +
                "pandoc --version | head -1"
    }
}
