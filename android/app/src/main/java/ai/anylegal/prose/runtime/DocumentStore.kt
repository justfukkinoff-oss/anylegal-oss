package ai.anylegal.prose.runtime

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.zip.ZipFile

data class ImportReport(val added: List<String>, val failed: List<String>) {
    val summary: String
        get() = buildString {
            if (added.isNotEmpty()) appendLine("Added to the workspace: " + added.joinToString(", "))
            failed.forEach { appendLine("Could not add $it") }
            if (added.isNotEmpty()) {
                append("Ask the agent to read them: \"summarize the documents I just added\".")
            }
        }.trim()
}

/**
 * Copies case documents the user picks into the app workspace.
 *
 * The workspace is `filesDir/workspace`. It is bound to `/workspace` inside the
 * Ubuntu shell and it is where `run_code` takes its input files from, so one
 * copy serves the agent, the shell and the export.
 */
class DocumentStore(
    private val context: Context,
    private val dir: File,
) {

    fun list(): List<File> =
        dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }.orEmpty()

    fun import(uris: List<Uri>): ImportReport {
        dir.mkdirs()
        val added = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (uri in uris) {
            val label = displayName(uri) ?: uri.toString()
            val result = runCatching {
                val target = uniqueFile(safeName(label))
                copyLimited(uri, target)
                added += target.name
            }
            result.onFailure { error ->
                failed += "$label (${error.message ?: "could not be read"})"
            }
        }
        return ImportReport(added, failed)
    }

    private fun copyLimited(uri: Uri, target: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("the system did not open the file")
        input.use { source ->
            target.outputStream().use { sink ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BYTES) {
                        sink.close()
                        target.delete()
                        error("larger than ${MAX_BYTES / 1_048_576} MB")
                    }
                    sink.write(buffer, 0, read)
                }
                if (total == 0L) {
                    sink.close()
                    target.delete()
                    error("the file is empty")
                }
            }
        }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
    }.getOrNull()

    private fun safeName(raw: String): String {
        val cleaned = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .trim()
            .take(80)
        return if (cleaned.isBlank() || cleaned.startsWith(".")) "document-${System.currentTimeMillis()}.txt" else cleaned
    }

    private fun uniqueFile(name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.', name)
        val ext = if (name.contains('.')) "." + name.substringAfterLast('.') else ""
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }

    companion object {
        const val MAX_BYTES = 100L * 1024 * 1024

        /** What the document picker offers. */
        val MIME_TYPES = arrayOf(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/msword",
            "application/rtf",
            "text/plain",
            "text/markdown",
            "text/csv",
            "application/json",
        )
    }
}

/** Turns a document into text the model can read, with no extra dependency. */
object DocumentText {

    fun read(file: File, maxChars: Int): String = when {
        file.name.lowercase().endsWith(".docx") -> docx(file, maxChars)
        else -> plain(file, maxChars)
    }

    /** A DOCX is a zip; the body text is word/document.xml. */
    private fun docx(file: File, maxChars: Int): String = runCatching {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml")
                ?: return@use "This DOCX has no word/document.xml. Export it again as .docx or .txt."
            val xml = zip.getInputStream(entry).bufferedReader().use { it.readText() }
            val text = xml
                .replace(Regex("</w:p>"), "\n")
                .replace(Regex("<w:tab[^>]*/>"), "\t")
                .replace(Regex("<w:br[^>]*/>"), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
            clip(text, maxChars, file.name)
        }
    }.getOrElse { "Could not read ${file.name}: ${it.message}. Turn it into .txt and add it again." }

    private fun plain(file: File, maxChars: Int): String = runCatching {
        val bytes = file.readBytes()
        val looksBinary = bytes.take(2048).any { it == 0.toByte() }
        if (looksBinary) {
            "This file is not text. PDF and DOCX have readers; other formats need the Ubuntu shell."
        } else {
            clip(String(bytes, Charsets.UTF_8), maxChars, file.name)
        }
    }.getOrElse { "Could not read ${file.name}: ${it.message}" }

    private fun clip(text: String, maxChars: Int, name: String): String {
        if (text.isBlank()) return "$name has no text to read."
        return if (text.length <= maxChars) text
        else text.take(maxChars) + "\n\n[cut at $maxChars characters of ${text.length}; ask for a later part]"
    }
}
