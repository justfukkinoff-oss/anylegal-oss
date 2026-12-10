package ai.anylegal.prose.runtime

import android.content.Context
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs a command inside the Ubuntu rootfs with proot.
 *
 * Android 10+ blocks execve() on files in the app data directory, so the proot
 * binary must be a packaged native library: jniLibs/arm64-v8a/libproot_exec.so.
 * Gradle useLegacyPackaging extracts it to nativeLibraryDir at install time,
 * which is the one place the kernel still lets the app execute.
 *
 * The guest rootfs itself never needs execve: proot loads the guest binaries
 * with ptrace, so `/bin/sh` inside filesDir works on Android 10 and later.
 */
class ProotRuntime(
    private val context: Context,
    private val compatMode: () -> Boolean,
    private val bundled: Boolean,
) : TaskRuntime {

    override val kind: RuntimeKind = RuntimeKind.PROOT

    val filesDir: File get() = context.filesDir
    val linuxDir: File get() = File(context.filesDir, "rootfs")
    val workspaceDir: File get() = File(context.filesDir, "workspace")
    val sandboxRoot: File get() = File(context.filesDir, "sandbox")

    private val nativeLibraryDir: File get() = File(context.applicationInfo.nativeLibraryDir)

    /** Files dir of the FOSS build: proot and its libraries arrive by download. */
    private val bundleDir: File get() = File(context.filesDir, "proot")

    private fun prootBinary(): File =
        if (bundled) File(nativeLibraryDir, PROOT_EXEC) else File(bundleDir, "proot")

    private fun prootLoader(): File =
        if (bundled) File(nativeLibraryDir, PROOT_LOADER) else File(bundleDir, "loader")

    private fun libraryDir(): File = if (bundled) nativeLibraryDir else bundleDir

    fun isInstalled(): Boolean =
        File(linuxDir, "bin/sh").isFile &&
            File(linuxDir, "usr/bin/env").isFile &&
            prootBinary().isFile

    fun missingReason(): String = when {
        !prootBinary().isFile ->
            if (bundled) "proot binary is missing from the APK (libproot_exec.so)"
            else "The proot bundle is not downloaded yet"
        !prootLoader().isFile ->
            if (bundled) "proot loader is missing from the APK (libproot_loader.so)"
            else "The downloaded proot bundle has no loader"
        !File(linuxDir, "bin/sh").isFile -> "The Ubuntu rootfs is not installed"
        !File(linuxDir, "usr/bin/env").isFile -> "The Ubuntu rootfs is incomplete (no /usr/bin/env)"
        else -> "ready"
    }

    /**
     * Every call gets a fresh scratch dir with the `input` and `output`
     * subdirectories the existing SKILL.md files expect (/sandbox/input,
     * /sandbox/output). That keeps the skills unchanged after the port.
     */
    suspend fun runInSandbox(
        code: String,
        language: String,
        inputFiles: List<File> = emptyList(),
        timeoutSeconds: Int = 180,
    ): TaskResult = withContext(Dispatchers.IO) {
        val id = "run-" + System.currentTimeMillis()
        val dir = File(sandboxRoot, id)
        val inputDir = File(dir, "input").apply { mkdirs() }
        val outputDir = File(dir, "output").apply { mkdirs() }

        inputFiles.forEach { source ->
            runCatching {
                source.copyTo(File(inputDir, source.name), overwrite = true)
            }
        }

        val ext = if (language.lowercase() == "node") "js" else "py"
        val codeFile = File(dir, "code.$ext")
        codeFile.writeText(code)

        val command = buildString {
            append("mkdir -p /sandbox/input /sandbox/output && cd /tmp && ")
            append(if (ext == "js") "node /tmp/code.$ext" else "python3 /tmp/code.$ext")
            append("; status=\$?; ")
            append("for f in /tmp/*.docx /tmp/*.pdf /tmp/*.xlsx /tmp/*.md /tmp/*.txt; do ")
            append("[ -f \"\$f\" ] && cp -a \"\$f\" /sandbox/output/; done; exit \$status")
        }

        val result = try {
            runRaw(
                command = command,
                timeoutSeconds = timeoutSeconds,
                extraBinds = listOf(
                    codeFile.absolutePath to "/tmp/code.$ext",
                    inputDir.absolutePath to "/sandbox/input",
                    outputDir.absolutePath to "/sandbox/output",
                ),
            )
        } finally {
            codeFile.delete()
        }

        // Bring output files into the workspace so later turns can read them.
        val produced = outputDir.listFiles()?.filter { it.isFile }.orEmpty()
        produced.forEach { runCatching { it.copyTo(File(workspaceDir, it.name), overwrite = true) } }
        result.copy(stdout = result.stdout, note = if (produced.isEmpty()) "" else "output files: " + produced.joinToString { it.name })
    }

    override suspend fun run(request: TaskRequest): TaskResult = withContext(Dispatchers.IO) {
        runRaw(
            command = request.command,
            cwd = request.cwd,
            timeoutSeconds = request.timeoutSeconds,
            extraEnv = request.env,
        )
    }

    /** Start a shell command in the rootfs. Returns combined output and the exit code. */
    suspend fun runRaw(
        command: String,
        cwd: String = "/workspace",
        timeoutSeconds: Int = 180,
        extraEnv: Map<String, String> = emptyMap(),
        extraBinds: List<Pair<String, String>> = emptyList(),
    ): TaskResult = withContext(Dispatchers.IO) {
        if (!isInstalled()) {
            return@withContext TaskResult(
                ok = false,
                stderr = missingReason(),
                exitCode = 127,
                runtime = RuntimeKind.PROOT,
            )
        }

        workspaceDir.mkdirs()
        val tempDir = File(context.cacheDir, "proot-tmp").apply { mkdirs() }

        val cmd = mutableListOf(
            prootBinary().absolutePath,
            "--root-id",
            "--link2symlink",
            "--kill-on-exit",
            "-r", linuxDir.absolutePath,
            "-w", cwd,
            "-b", "${filesDir.absolutePath}:/workspace",
        )

        extraBinds.forEach { (source, target) ->
            if (File(source).exists()) {
                cmd += "-b"
                cmd += "$source:$target"
            }
        }

        KERNEL_FS.forEach { path ->
            if (File(path).exists()) {
                cmd += "-b"
                cmd += path
            }
        }

        cmd += listOf(
            "/usr/bin/env", "-i",
            "HOME=/root",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "TERM=xterm-256color",
            "LANG=C.UTF-8",
            "LC_ALL=C.UTF-8",
            "CI=true",
            "NO_COLOR=1",
            "PAGER=cat",
            "/bin/sh", "-l", "-c",
            "cd -- \"\$1\" && eval \"\$2\"",
            "anylegal",
            cwd,
            command,
        )

        val builder = ProcessBuilder(cmd)
            .directory(filesDir)
            .redirectErrorStream(false)
            .apply {
                environment()["PROOT_LOADER"] = prootLoader().absolutePath
                environment()["PROOT_TMP_DIR"] = tempDir.absolutePath
                environment()["TMPDIR"] = tempDir.absolutePath
                environment()["LD_LIBRARY_PATH"] = libraryDir().absolutePath
                if (compatMode()) {
                    environment()["PROOT_NO_SECCOMP"] = "1"
                }
                extraEnv.forEach { (key, value) -> environment()[key] = value }
            }

        val process = try {
            builder.start()
        } catch (e: Exception) {
            return@withContext TaskResult(
                ok = false,
                stderr = "Cannot start proot: ${e.message}" + if (bundled) "" else "\n\n$EXEC_BLOCKED_HINT",
                exitCode = 127,
                runtime = RuntimeKind.PROOT,
                note = if (bundled) "" else "downloaded binary",
            )
        }

        val out = StringBuilder()
        val err = StringBuilder()
        val outThread = Thread { process.inputStream.bufferedReader().forEachLine { out.appendLine(it) } }
        val errThread = Thread { process.errorStream.bufferedReader().forEachLine { err.appendLine(it) } }
        outThread.start()
        errThread.start()

        val finished = process.waitFor(timeoutSeconds.toLong(), TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
        }
        outThread.join(2000)
        errThread.join(2000)

        val exit = if (finished) process.exitValue() else 124
        val blocked = !bundled && (exit == 126 || exit == 127)
        TaskResult(
            ok = finished && exit == 0,
            stdout = out.toString().take(LAST_CHARS),
            stderr = err.toString().take(LAST_CHARS) + if (blocked) "\n\n$EXEC_BLOCKED_HINT" else "",
            exitCode = exit,
            runtime = RuntimeKind.PROOT,
            note = when {
                !finished -> "timed out after ${timeoutSeconds}s"
                blocked -> "the system blocked the downloaded binary"
                else -> ""
            },
        )
    }

    companion object {
        /**
         * Android 10 and later refuse execve() on a file in app data. The FOSS
         * build downloads proot to filesDir, so the system may stop it. The app
         * says that plainly instead of failing without a reason.
         */
        const val EXEC_BLOCKED_HINT =
            "The download is verified and unpacked, but Android refused to run it. " +
                "Android 10 and later block execve() on files in app storage, so a " +
                "downloaded proot can only start on Android 8 or 9. On a newer phone use " +
                "the Direct APK for the local shell, or an MCP server for code tools."

        private const val PROOT_EXEC = "libproot_exec.so"
        private const val PROOT_LOADER = "libproot_loader.so"
        private const val LAST_CHARS = 20000
        private val KERNEL_FS = listOf("/dev", "/proc", "/sys", "/dev/pts")
    }
}
