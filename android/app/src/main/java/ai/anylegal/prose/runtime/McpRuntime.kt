package ai.anylegal.prose.runtime

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class McpTool(val name: String, val description: String, val inputSchema: JSONObject)

/**
 * MCP driver, HTTP transport.
 *
 * Covers the part of the protocol an agent needs: `initialize`, `tools/list`
 * and `tools/call`. Point it at any Streamable HTTP MCP server. Servers that
 * only speak stdio are out of scope for a phone, because the app cannot fork
 * arbitrary interpreter processes outside the proot rootfs.
 */
class McpRuntime(private val config: () -> Pair<String, String>) : TaskRuntime {

    override val kind: RuntimeKind = RuntimeKind.MCP

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .build()

    private var sessionId: String? = null

    fun isConfigured(): Boolean = config().first.isNotBlank()

    suspend fun listTools(): List<McpTool> = withContext(Dispatchers.IO) {
        val response = rpc("tools/list", JSONObject())
        val tools = response.optJSONObject("result")?.optJSONArray("tools") ?: return@withContext emptyList()
        (0 until tools.length()).mapNotNull { index ->
            val tool = tools.optJSONObject(index) ?: return@mapNotNull null
            McpTool(
                name = tool.optString("name"),
                description = tool.optString("description"),
                inputSchema = tool.optJSONObject("inputSchema") ?: JSONObject().put("type", "object"),
            )
        }
    }

    suspend fun callTool(name: String, arguments: JSONObject): String = withContext(Dispatchers.IO) {
        val response = rpc(
            "tools/call",
            JSONObject().put("name", name).put("arguments", arguments),
        )
        val result = response.optJSONObject("result")
            ?: return@withContext "MCP error: " + response.optJSONObject("error")
        val content = result.optJSONArray("content") ?: return@withContext result.toString()
        (0 until content.length()).joinToString("\n") { index ->
            val item = content.optJSONObject(index)
            item?.optString("text") ?: item?.toString() ?: ""
        }
    }

    override suspend fun run(request: TaskRequest): TaskResult {
        if (!isConfigured()) {
            return TaskResult(
                ok = false,
                stderr = "No MCP server configured. Open Settings and set the MCP URL.",
                runtime = RuntimeKind.MCP,
            )
        }
        val payload = runCatching { JSONObject(request.command) }.getOrNull()
            ?: return TaskResult(ok = false, stderr = "MCP task needs JSON: {\"tool\":..,\"arguments\":..}", runtime = RuntimeKind.MCP)
        val text = callTool(payload.optString("tool"), payload.optJSONObject("arguments") ?: JSONObject())
        return TaskResult(ok = true, stdout = text, runtime = RuntimeKind.MCP)
    }

    private fun rpc(method: String, params: JSONObject): JSONObject {
        val (url, token) = config()
        require(url.isNotBlank()) { "No MCP server configured" }

        if (method != "initialize" && method != "tools/list" && method != "tools/call") {
            throw IllegalArgumentException("Unsupported MCP method: $method")
        }

        if (method == "initialize") {
            val init = send(
                url, token,
                JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", 1)
                    .put("method", "initialize")
                    .put(
                        "params",
                        JSONObject()
                            .put("protocolVersion", "2025-06-18")
                            .put("capabilities", JSONObject())
                            .put("clientInfo", JSONObject().put("name", "AnyLegal Pro Se").put("version", "0.1.0")),
                    ),
            )
            return init
        }

        if (sessionId == null) {
            rpc("initialize", JSONObject())
        }

        return send(
            url, token,
            JSONObject()
                .put("jsonrpc", "2.0")
                .put("id", System.currentTimeMillis() % 100000)
                .put("method", method)
                .put("params", params),
        )
    }

    private fun send(url: String, token: String, payload: JSONObject): JSONObject {
        // A session must be opened before any other call, and initialize itself
        // must not re-enter this block.
        if (sessionId == null && payload.optString("method") != "initialize") {
            rpc("initialize", JSONObject())
        }
        val builder = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json, text/event-stream")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        if (token.isNotBlank()) builder.addHeader("Authorization", "Bearer $token")
        sessionId?.let { builder.addHeader("Mcp-Session-Id", it) }

        client.newCall(builder.build()).execute().use { response ->
            sessionId = response.header("Mcp-Session-Id") ?: sessionId
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("MCP HTTP ${response.code}: ${body.take(300)}")
            }
            val json = body.lineSequence()
                .filter { it.startsWith("data:") }
                .map { it.removePrefix("data:").trim() }
                .firstOrNull { it.startsWith("{") }
                ?: body
            return JSONObject(json)
        }
    }
}
