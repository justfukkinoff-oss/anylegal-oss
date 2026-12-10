package ai.anylegal.prose.agent

import ai.anylegal.prose.legal.LegalTools
import ai.anylegal.prose.runtime.DocumentText
import ai.anylegal.prose.runtime.McpRuntime
import ai.anylegal.prose.runtime.ProotRuntime
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tools the model can call. Each one picks its own runtime:
 *  - legal arithmetic   -> NATIVE (offline, instant, no token cost)
 *  - files and drafts   -> NATIVE (app private storage)
 *  - python / node      -> PROOT (the optional Ubuntu rootfs)
 *  - remote tools       -> MCP
 */
class ToolRegistry(
    private val proot: ProotRuntime,
    private val mcp: McpRuntime,
    private val workspaceDir: File,
) {

    fun specs(): JSONArray {
        val tools = JSONArray()

        tools.put(
            function(
                name = "run_code",
                description = "Run Python or Node inside the Ubuntu rootfs. Use it to build DOCX " +
                    "files with python-docx, parse PDFs with pandoc or poppler, or do data work. " +
                    "Read inputs from /sandbox/input and write new files to /sandbox/output.",
                parameters = objectOf(
                    "type" to "object",
                    "properties" to objectOf(
                        "code" to objectOf("type" to "string", "description" to "Source code to run"),
                        "language" to objectOf(
                            "type" to "string",
                            "enum" to arrayOfValues("python", "node"),
                        ),
                    ),
                    "required" to arrayOfValues("code"),
                ),
            )
        )

        tools.put(
            function(
                name = "shell",
                description = "Run one shell command inside the Ubuntu rootfs, for example " +
                    "apt-get install -y pandoc or ls /workspace.",
                parameters = objectOf(
                    "type" to "object",
                    "properties" to objectOf("command" to objectOf("type" to "string")),
                    "required" to arrayOfValues("command"),
                ),
            )
        )

        tools.put(
            function(
                name = "legal_deadline",
                description = "AEDPA one-year deadline under 28 U.S.C. § 2244(d)(1) or § 2255(f). " +
                    "Returns the finality date, the one-year date, tolling and the filing date. " +
                    "Use it for every habeas deadline instead of doing the arithmetic yourself.",
                parameters = objectOf(
                    "type" to "object",
                    "properties" to objectOf(
                        "path" to objectOf("type" to "string", "enum" to arrayOfValues("2254", "2255")),
                        "trigger" to objectOf(
                            "type" to "string",
                            "enum" to arrayOfValues("A", "B", "C", "D"),
                            "description" to "A judgment final, B impediment removed, C new retroactive right, D facts discovered",
                        ),
                        "judgment_date" to objectOf("type" to "string", "description" to "End of direct review, yyyy-MM-dd"),
                        "impediment_removed_date" to objectOf("type" to "string"),
                        "right_recognized_date" to objectOf("type" to "string"),
                        "facts_discovered_date" to objectOf("type" to "string"),
                        "cert_days" to objectOf("type" to "integer", "description" to "Days to seek certiorari, default 90"),
                        "tolling_days" to objectOf("type" to "integer", "description" to "Days a state post-conviction motion was pending"),
                    ),
                    "required" to JSONArray(),
                ),
            )
        )

        tools.put(
            function(
                name = "appeal_deadline",
                description = "Notice of appeal deadline for a federal criminal judgment, " +
                    "Fed. R. App. P. 4(b): 14 days plus a 30-day extension window.",
                parameters = objectOf(
                    "type" to "object",
                    "properties" to objectOf("judgment_date" to objectOf("type" to "string")),
                    "required" to arrayOfValues("judgment_date"),
                ),
            )
        )

        tools.put(
            function(
                name = "habeas_screen",
                description = "Gate checklist before filing a § 2254 or § 2255 petition: custody, " +
                    "exhaustion, timeliness, procedural default, second or successive bar, " +
                    "certificate of appealability, § 2254(d) standard, evidentiary hearing.",
                parameters = objectOf(
                    "type" to "object",
                    "properties" to objectOf(
                        "path" to objectOf("type" to "string", "enum" to arrayOfValues("2254", "2255")),
                        "in_custody" to objectOf("type" to "boolean"),
                        "deadline_ok" to objectOf("type" to "boolean"),
                        "state_remedy_available" to objectOf("type" to "boolean"),
                        "claim_presented_state" to objectOf("type" to "boolean"),
                        "cause_and_prejudice" to objectOf("type" to "boolean"),
                        "prior_petition" to objectOf("type" to "boolean"),
                        "new_evidence" to objectOf("type" to "boolean"),
                        "new_rule_retroactive" to objectOf("type" to "boolean"),
                        "district_court_denied" to objectOf("type" to "boolean"),
                        "claims" to objectOf("type" to "array", "items" to objectOf("type" to "object")),
                    ),
                    "required" to JSONArray(),
                ),
            )
        )

        tools.put(
            function(
                name = "workspace_write",
                description = "Save a document or note into the app workspace so the user can export it.",
                parameters = objectOf(
                    "type" to "object",
                    "properties" to objectOf(
                        "filename" to objectOf("type" to "string"),
                        "content" to objectOf("type" to "string"),
                    ),
                    "required" to arrayOfValues("filename", "content"),
                ),
            )
        )

        tools.put(
            function(
                name = "workspace_list",
                description = "List the documents in the workspace, including the ones the user " +
                    "added from the phone. Call it before you answer a question about a document.",
                parameters = objectOf("type" to "object", "properties" to JSONObject()),
            )
        )

        tools.put(
            function(
                name = "workspace_read",
                description = "Read a document in the workspace and return its text. Works for " +
                    ".txt, .md, .csv, .json and .docx. A .pdf needs the Ubuntu shell (poppler-utils); " +
                    "if the shell is missing, say so and ask for a .docx or .txt.",
                parameters = objectOf(
                    "type" to "object",
                    "properties" to objectOf(
                        "filename" to objectOf("type" to "string", "description" to "Exact name from workspace_list"),
                        "max_chars" to objectOf("type" to "integer", "description" to "Default 40000"),
                    ),
                    "required" to arrayOfValues("filename"),
                ),
            )
        )

        tools.put(
            function(
                name = "mcp_call",
                description = "Call a tool on the configured MCP server. Use it for work the phone " +
                    "cannot do, such as a court records or citation lookup server.",
                parameters = objectOf(
                    "type" to "object",
                    "properties" to objectOf(
                        "tool" to objectOf("type" to "string"),
                        "arguments" to objectOf("type" to "object"),
                    ),
                    "required" to arrayOfValues("tool"),
                ),
            )
        )

        return tools
    }

    suspend fun execute(name: String, args: JSONObject): String {
        return when (name) {
            "run_code" -> runCode(args)
            "shell" -> {
                if (!proot.isInstalled()) {
                    NOT_INSTALLED
                } else {
                    proot.runRaw(args.optString("command"), timeoutSeconds = 300).summary()
                }
            }
            "legal_deadline" -> LegalTools.aedpaDeadline(args).toString(2)
            "appeal_deadline" -> LegalTools.appealDeadline(args).toString(2)
            "habeas_screen" -> LegalTools.habeasScreen(args).toString(2)
            "workspace_write" -> writeFile(args)
            "workspace_list" -> workspaceDir.listFiles()
                ?.joinToString("\n") { "${it.name} (${it.length()} bytes)" }
                ?: "workspace is empty"
            "workspace_read" -> readDocument(args)
            "mcp_call" -> {
                if (!mcp.isConfigured()) {
                    "No MCP server configured. Set the MCP URL in Settings."
                } else {
                    runCatching {
                        mcp.callTool(args.optString("tool"), args.optJSONObject("arguments") ?: JSONObject())
                    }.getOrElse { "MCP call failed: ${it.message}" }
                }
            }
            else -> "Unknown tool: $name"
        }
    }

    private suspend fun runCode(args: JSONObject): String {
        val code = args.optString("code")
        if (code.isBlank()) return "run_code needs code."
        if (!proot.isInstalled()) return NOT_INSTALLED
        val result = proot.runInSandbox(
            code = code,
            language = args.optString("language", "python"),
            inputFiles = workspaceDir.listFiles()?.toList().orEmpty(),
        )
        return result.summary()
    }

    private suspend fun readDocument(args: JSONObject): String {
        val name = args.optString("filename").trim()
        if (name.isBlank()) return "workspace_read needs a filename. Use workspace_list to see the files."
        val file = File(workspaceDir, name)
        if (!file.isFile) return "No file named $name. workspace_list shows what is there."
        val maxChars = args.optInt("max_chars", 40_000).coerceIn(2_000, 80_000)

        if (file.name.lowercase().endsWith(".pdf")) {
            if (!proot.isInstalled()) {
                return "PDF text needs the Ubuntu shell (poppler-utils). Ask the user to open the " +
                    "Shell tab and download the rootfs, or to add the document as .docx or .txt."
            }
            val result = proot.runRaw(
                command = "pdftotext -layout \"$name\" - 2>/dev/null | head -c $maxChars",
                timeoutSeconds = 240,
            )
            return when {
                !result.ok -> "pdftotext failed on $name: " + result.stderr.take(300) +
                    " Tap 'Install legal packages' in the Shell tab (poppler-utils), or add the " +
                    "document as .docx or .txt."
                result.stdout.isBlank() -> "$name has no text layer. It is probably a scan; OCR " +
                    "needs tesseract in the shell."
                else -> result.stdout
            }
        }
        return DocumentText.read(file, maxChars)
    }

    private fun writeFile(args: JSONObject): String {
        val filename = args.optString("filename").replace("/", "_")
        if (filename.isBlank()) return "workspace_write needs a filename."
        workspaceDir.mkdirs()
        File(workspaceDir, filename).writeText(args.optString("content"))
        return "saved $filename (${args.optString("content").length} chars) in the app workspace"
    }

    private fun function(name: String, description: String, parameters: JSONObject): JSONObject =
        objectOf(
            "type" to "function",
            "function" to objectOf(
                "name" to name,
                "description" to description,
                "parameters" to parameters,
            ),
        )

    private fun objectOf(vararg pairs: Pair<String, Any>): JSONObject {
        val json = JSONObject()
        pairs.forEach { (key, value) -> json.put(key, value) }
        return json
    }

    private fun arrayOfValues(vararg values: String): JSONArray {
        val array = JSONArray()
        values.forEach { array.put(it) }
        return array
    }

    private companion object {
        const val NOT_INSTALLED =
            "The Ubuntu shell is not ready. Ask the user to open the Shell tab and download it, " +
                "or do the task with the native legal tools. The legal tools always work."
    }
}
