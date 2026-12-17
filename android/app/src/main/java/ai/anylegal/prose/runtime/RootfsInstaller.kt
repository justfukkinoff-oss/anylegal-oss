package ai.anylegal.prose.runtime

import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstallProgress(val stage: String, val detail: String = "", val percent: Int = -1)

/** The downloaded bytes did not match the SHA-256 pinned in the app source. */
class ChecksumMismatchException(val expected: String, val actual: String) : Exception(
    "Checksum mismatch. Expected $expected but the download was $actual. " +
        "Nothing was extracted or used. Try again, or download the asset manually from the release page."
)

/**
 * Downloads a tarball and unpacks it into the app private directory.
 *
 * The archive is a plain `tar.gz` built by .github/workflows/android.yml and
 * published on the GitHub release. Every download can be verified against a
 * SHA-256 that is pinned in the source before anything is extracted.
 */
class RootfsInstaller(
    private val runtime: ProotRuntime,
    private val cacheDir: File,
) {

    suspend fun install(
        url: String,
        expectedSha256: String? = null,
        onProgress: (InstallProgress) -> Unit,
    ): Unit = withContext(Dispatchers.IO) {
        require(url.isNotBlank()) { "Rootfs URL is empty" }
        val temp = File(cacheDir, "rootfs-download").apply { mkdirs() }
        val archive = File(temp, "rootfs.tar.gz")
        val staging = File(temp, "rootfs-staging")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            fetch(url, expectedSha256, archive, onProgress)
            onProgress(InstallProgress("extracting", "unpacking Ubuntu rootfs"))
            var count = 0
            extractTar(archive, staging) { name ->
                count++
                if (count % 400 == 0) onProgress(InstallProgress("extracting", name))
            }
            onProgress(InstallProgress("patching", "writing resolv.conf and group ids"))
            patch(staging)
            runtime.linuxDir.deleteRecursively()
            if (!staging.renameTo(runtime.linuxDir)) {
                staging.copyRecursively(runtime.linuxDir, overwrite = true)
                staging.deleteRecursively()
            }
            onProgress(InstallProgress("installed", "Ubuntu rootfs ready", 100))
        } finally {
            archive.delete()
            staging.deleteRecursively()
        }
    }

    fun uninstall() {
        runtime.linuxDir.deleteRecursively()
    }

    /**
     * Download [url] to [target] and verify it against [expectedSha256] when one
     * is given. Returns the SHA-256 of what was written. Throws before anything
     * else touches the file when the digest does not match.
     */
    suspend fun fetch(
        url: String,
        expectedSha256: String?,
        target: File,
        onProgress: (InstallProgress) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 30_000
        connection.readTimeout = 120_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "AnyLegalProSe-Android")
        try {
            val code = connection.responseCode
            require(code in 200..299) { "Download failed: HTTP $code for $url" }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    var lastReport = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        read += n
                        if (read - lastReport >= 2 * 1024 * 1024 || (total > 0 && read == total)) {
                            lastReport = read
                            val percent = if (total > 0) ((read * 100) / total).toInt() else -1
                            onProgress(
                                InstallProgress(
                                    stage = "downloading",
                                    detail = "${read / 1_048_576} MB" +
                                        if (total > 0) " of ${total / 1_048_576} MB" else "",
                                    percent = percent,
                                )
                            )
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }

        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (expectedSha256 != null && !expectedSha256.equals(actual, ignoreCase = true)) {
            target.delete()
            throw ChecksumMismatchException(expectedSha256.lowercase(), actual)
        }
        onProgress(InstallProgress("verified", "sha256 $actual", 100))
        actual
    }

    /** Unpack a `.tar.gz` rootfs-style archive into [targetDir], keeping modes and links. */
    fun extractTar(archive: File, targetDir: File, onEntry: (String) -> Unit) {
        GZIPInputStream(BufferedInputStream(archive.inputStream())).use { input ->
            val header = ByteArray(512)
            var longName: String? = null
            var longLink: String? = null
            while (true) {
                val filled = readFully(input, header, header.size)
                if (filled == 0) break
                if (filled < header.size) break
                if (header.all { it == 0.toByte() }) break

                val rawName = header.string(0, 100)
                val prefix = header.string(345, 155)
                val name = longName ?: listOf(prefix, rawName).filter { it.isNotBlank() }.joinToString("/")
                longName = null
                val linkName = longLink ?: header.string(157, 100)
                longLink = null
                val size = header.octal(124, 12)
                val mode = header.octal(100, 8)
                val type = header[156].toInt().toChar()

                if (type == 'L') {
                    longName = readBlock(input, size).toString(Charsets.UTF_8).trimEnd('\u0000', '\n')
                    skipPadding(input, size)
                    continue
                }
                if (type == 'K') {
                    longLink = readBlock(input, size).toString(Charsets.UTF_8).trimEnd('\u0000', '\n')
                    skipPadding(input, size)
                    continue
                }
                if (type == 'x') {
                    val pax = parsePax(readBlock(input, size).toString(Charsets.UTF_8))
                    longName = pax["path"]
                    longLink = pax["linkpath"]
                    skipPadding(input, size)
                    continue
                }

                val clean = name.trimStart('.').trimStart('/')
                if (clean.isBlank()) {
                    skipBlock(input, size)
                    continue
                }
                val out = File(targetDir, clean)
                if (!out.canonicalPath.startsWith(targetDir.canonicalPath)) {
                    skipBlock(input, size)
                    continue
                }

                when (type) {
                    '5' -> out.mkdirs()
                    '2' -> {
                        out.parentFile?.mkdirs()
                        runCatching {
                            out.delete()
                            Files.createSymbolicLink(out.toPath(), File(linkName).toPath())
                        }
                    }
                    '3', '4' -> Unit // character and block devices are not needed
                    '1' -> {
                        out.parentFile?.mkdirs()
                        val source = File(targetDir, linkName.trimStart('.', '/'))
                        runCatching {
                            out.delete()
                            Files.createLink(out.toPath(), source.toPath())
                        }.onFailure { source.copyTo(out, overwrite = true) }
                    }
                    else -> {
                        out.parentFile?.mkdirs()
                        if (Files.isSymbolicLink(out.toPath()) || out.exists()) {
                            out.setWritable(true, true)
                            out.delete()
                        }
                        out.outputStream().use { stream ->
                            copyExactly(input, stream, size)
                        }
                        applyMode(out, mode)
                    }
                }
                if (type != '0' && type != '\u0000'.code.toChar()) {
                    skipBlock(input, size)
                } else {
                    skipPadding(input, size)
                }
                onEntry(clean)
            }
        }
    }

    private fun patch(root: File) {
        File(root, "etc").mkdirs()
        File(root, "proc").mkdirs()
        File(root, "tmp").mkdirs()
        File(root, "var/tmp").mkdirs()
        File(root, "root").mkdirs()

        writeRootFile(
            root,
            "etc/resolv.conf",
            buildString {
                appendLine("nameserver 1.1.1.1")
                appendLine("nameserver 8.8.8.8")
                appendLine("nameserver 2606:4700:4700::1111")
            },
        )
        writeRootFile(root, "etc/hostname", "localhost\n")
        writeRootFile(
            root,
            "etc/hosts",
            "127.0.0.1 localhost\n::1 localhost ip6-localhost ip6-loopback\n",
        )

        listOf("tmp", "var/tmp").forEach { path ->
            File(root, path).apply {
                mkdirs()
                setReadable(true, false)
                setWritable(true, false)
                setExecutable(true, false)
            }
        }
        File(root, "root").apply {
            setReadable(true, true)
            setWritable(true, true)
            setExecutable(true, true)
        }

        // proot maps the app uid to 0 but the app's supplementary group ids
        // still apply to files it creates. Adding them to /etc/group stops
        // "group unknown" errors from apt and python.
        val groupFile = File(root, "etc/group")
        val groups = currentGroupIds().filter { it > 0 }
        if (groups.isNotEmpty() && groupFile.isFile && !Files.isSymbolicLink(groupFile.toPath())) {
            val text = groupFile.readText()
            val missing = groups.filter { id -> text.lineSequence().none { line -> line.endsWith(":$id:") } }
            if (missing.isNotEmpty()) {
                writeRootFile(
                    root,
                    "etc/group",
                    buildString {
                        append(text)
                        if (!text.endsWith("\n")) appendLine()
                        missing.forEach { id -> appendLine("aid_$id:x:$id:") }
                    },
                )
            }
        }
    }

    /**
     * Replace a rootfs config file. The file is deleted first so a read-only
     * entry or a symlink can never send the write outside the rootfs.
     */
    private fun writeRootFile(root: File, relative: String, text: String) {
        val file = File(root, relative)
        file.parentFile?.mkdirs()
        if (Files.isSymbolicLink(file.toPath()) || file.exists()) {
            file.setWritable(true, true)
            file.delete()
        }
        file.writeText(text)
        file.setReadable(true, false)
        file.setWritable(true, true)
    }

    private fun currentGroupIds(): List<Int> {
        val status = File("/proc/self/status")
        if (!status.isFile) return emptyList()
        val line = status.readLines().firstOrNull { it.startsWith("Groups:") } ?: return emptyList()
        return line.removePrefix("Groups:").trim()
            .split(Regex("\\s+"))
            .mapNotNull { it.toIntOrNull() }
    }

    private fun applyMode(file: File, mode: Long) {
        val ownerWrite = mode and 0b010_000_000L != 0L
        val ownerExec = mode and 0b001_000_000L != 0L
        val groupExec = mode and 0b000_001_000L != 0L
        val otherExec = mode and 0b000_000_001L != 0L
        file.setReadable(true, false)
        // Owner write is 0o200. Checking the group write bit (0o020) made every
        // 0644 file read-only for the app that owns it, so writing resolv.conf
        // failed with EACCES and apt could not change config files.
        file.setWritable(ownerWrite, true)
        file.setExecutable(ownerExec || groupExec || otherExec, false)
    }

    private fun parsePax(text: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var index = 0
        while (index < text.length) {
            val space = text.indexOf(' ', index)
            if (space < 0) break
            val length = text.substring(index, space).toIntOrNull() ?: break
            if (length <= 0) break
            val record = text.substring(space + 1, (index + length - 1).coerceAtMost(text.length))
            val split = record.indexOf('=')
            if (split > 0) {
                result[record.substring(0, split)] = record.substring(split + 1).trimEnd('\n')
            }
            index += length
        }
        return result
    }

    private fun ByteArray.string(offset: Int, length: Int): String {
        val end = (offset until offset + length).firstOrNull { this[it] == 0.toByte() } ?: (offset + length)
        return String(this, offset, end - offset, Charsets.UTF_8)
    }

    private fun ByteArray.octal(offset: Int, length: Int): Long {
        val text = string(offset, length).trim().trim('\u0000')
        if (text.isEmpty()) return 0L
        return text.toLongOrNull(8) ?: 0L
    }

    private fun readFully(input: InputStream, buffer: ByteArray, size: Int): Int {
        var read = 0
        while (read < size) {
            val n = input.read(buffer, read, size - read)
            if (n < 0) break
            read += n
        }
        return read
    }

    private fun readBlock(input: InputStream, size: Long): ByteArray {
        val bytes = ByteArray(size.toInt())
        var read = 0
        while (read < bytes.size) {
            val n = input.read(bytes, read, bytes.size - read)
            if (n < 0) break
            read += n
        }
        return bytes
    }

    private fun copyExactly(input: InputStream, output: java.io.OutputStream, size: Long) {
        var remaining = size
        val buffer = ByteArray(64 * 1024)
        while (remaining > 0) {
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (n < 0) break
            output.write(buffer, 0, n)
            remaining -= n
        }
    }

    private fun skipBlock(input: InputStream, size: Long) {
        var remaining = size
        val buffer = ByteArray(8192)
        while (remaining > 0) {
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (n < 0) break
            remaining -= n
        }
        skipPadding(input, size)
    }

    private fun skipPadding(input: InputStream, size: Long) {
        val padding = ((512 - (size % 512)) % 512).toInt()
        if (padding > 0) {
            var remaining = padding
            while (remaining > 0) {
                val n = input.skip(remaining.toLong()).toInt()
                if (n <= 0) break
                remaining -= n
            }
        }
    }
}
