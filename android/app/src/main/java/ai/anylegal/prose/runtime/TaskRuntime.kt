package ai.anylegal.prose.runtime

/**
 * Which driver runs a task. Docker is gone: the four drivers below replace the
 * single `run_code` container of the server build.
 */
enum class RuntimeKind {
    /** Kotlin tools that run inside the app process (deadline math, checklists). */
    NATIVE,

    /** Command inside the downloaded Ubuntu rootfs, started with proot. */
    PROOT,

    /** OpenAI-compatible model endpoint. Used for reasoning and for tools the device cannot run. */
    REMOTE_API,

    /** Model Context Protocol server, HTTP transport. */
    MCP,
}

/** What the task needs, independent of which driver serves it. */
enum class TaskClass {
    /** Statutory deadline math, gate checks, document review. Always offline and native. */
    LEGAL_ANALYSIS,

    /** Python or Node code, DOCX build, file conversion. */
    CODE_EXECUTION,

    /** A tool exposed by a remote MCP server. */
    MCP_TOOL,

    /** Plain model reasoning. */
    CHAT,
}

data class TaskRequest(
    val task: TaskClass,
    val command: String = "",
    val cwd: String = "/workspace",
    val timeoutSeconds: Int = 180,
    val env: Map<String, String> = emptyMap(),
)

data class TaskResult(
    val ok: Boolean,
    val stdout: String = "",
    val stderr: String = "",
    val exitCode: Int = 0,
    val runtime: RuntimeKind = RuntimeKind.NATIVE,
    val note: String = "",
) {
    fun summary(): String = buildString {
        append("runtime=").append(runtime.name.lowercase())
        append(" exit=").append(exitCode)
        if (stdout.isNotBlank()) {
            append("\n--- stdout ---\n").append(stdout.takeLast(6000))
        }
        if (stderr.isNotBlank()) {
            append("\n--- stderr ---\n").append(stderr.takeLast(3000))
        }
        if (note.isNotBlank()) {
            append("\n--- note ---\n").append(note)
        }
    }
}

interface TaskRuntime {
    val kind: RuntimeKind
    suspend fun run(request: TaskRequest): TaskResult
}
