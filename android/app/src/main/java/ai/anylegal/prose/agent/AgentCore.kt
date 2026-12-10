package ai.anylegal.prose.agent

import ai.anylegal.prose.AppSettings
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class TranscriptEntry(val role: String, val text: String)

/**
 * Small agent loop: ask the model, run the tools it calls, feed the results
 * back, repeat. Same shape as the server's agentic loop, without the server.
 */
class AgentCore(
    private val settings: () -> AppSettings,
    private val tools: ToolRegistry,
) {

    private val history = mutableListOf<JSONObject>()
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .callTimeout(240, TimeUnit.SECONDS)
        .build()

    fun reset() {
        history.clear()
    }

    fun historySize(): Int = history.size

    suspend fun run(userText: String, emit: (TranscriptEntry) -> Unit) {
        val config = settings()
        if (config.apiKey.isBlank()) {
            throw IllegalStateException("Add your API key in Settings first.")
        }
        if (history.isEmpty()) {
            history += JSONObject().put("role", "system").put("content", ProSePrompt.SYSTEM)
        }
        history += JSONObject().put("role", "user").put("content", userText)
        emit(TranscriptEntry("user", userText))

        repeat(MAX_STEPS) {
            val message = complete(config)
            val content = message.optString("content", "")
            val toolCalls = message.optJSONArray("tool_calls")

            if (toolCalls == null || toolCalls.length() == 0) {
                history += JSONObject().put("role", "assistant").put("content", content)
                if (content.isNotBlank()) emit(TranscriptEntry("assistant", content))
                return
            }

            history += message
            if (content.isNotBlank()) emit(TranscriptEntry("assistant", content))

            for (index in 0 until toolCalls.length()) {
                val call = toolCalls.optJSONObject(index) ?: continue
                val id = call.optString("id")
                val function = call.optJSONObject("function") ?: continue
                val name = function.optString("name")
                val arguments = runCatching {
                    JSONObject(function.optString("arguments", "{}"))
                }.getOrElse { JSONObject() }

                emit(TranscriptEntry("tool", "running $name"))
                val output = runCatching { tools.execute(name, arguments) }
                    .getOrElse { "tool error: ${it.message}" }
                emit(TranscriptEntry("tool", "$name → ${output.take(1200)}"))
                history += JSONObject()
                    .put("role", "tool")
                    .put("tool_call_id", id)
                    .put("content", output)
            }
        }

        emit(TranscriptEntry("assistant", "Stopped after $MAX_STEPS steps. Ask again to continue."))
    }

    private suspend fun complete(config: AppSettings): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("model", config.model)
            .put("messages", JSONArray(history))
            .put("tools", tools.specs())
            .put("tool_choice", "auto")
            .put("stream", false)

        val request = Request.Builder()
            .url(endpoint(config.providerBaseUrl))
            .addHeader("Authorization", "Bearer ${config.apiKey}")
            .addHeader("Content-Type", "application/json")
            .addHeader("HTTP-Referer", "https://anylegal.ai")
            .addHeader("X-Title", "AnyLegal Pro Se")
            .post(body.toString().toRequestBody(JSON))
            .build()

        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Model HTTP ${response.code}: ${text.take(400)}")
            }
            val choices = JSONObject(text).optJSONArray("choices")
                ?: throw IOException("Model response has no choices: ${text.take(300)}")
            choices.getJSONObject(0).getJSONObject("message")
        }
    }

    private fun endpoint(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.endsWith("/chat/completions")) trimmed else "$trimmed/chat/completions"
    }

    private companion object {
        const val MAX_STEPS = 8
        val JSON = "application/json".toMediaType()
    }
}
