package ai.anylegal.prose

import android.content.Context
import android.content.SharedPreferences

data class AppSettings(
    val providerBaseUrl: String = "https://openrouter.ai/api/v1",
    val apiKey: String = "",
    val model: String = "anthropic/claude-sonnet-4",
    val mcpUrl: String = "",
    val mcpToken: String = "",
    val rootfsUrl: String = BuildConfig.DEFAULT_ROOTFS_URL,
    val compatMode: Boolean = false,
)

/**
 * Settings live in SharedPreferences. The API key stays in the app private
 * directory: no cloud sync, no backup (allowBackup=false in the manifest).
 */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("anylegal_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        providerBaseUrl = prefs.getString(KEY_BASE_URL, null) ?: AppSettings().providerBaseUrl,
        apiKey = prefs.getString(KEY_API_KEY, null) ?: "",
        model = prefs.getString(KEY_MODEL, null) ?: AppSettings().model,
        mcpUrl = prefs.getString(KEY_MCP_URL, null) ?: "",
        mcpToken = prefs.getString(KEY_MCP_TOKEN, null) ?: "",
        rootfsUrl = prefs.getString(KEY_ROOTFS_URL, null) ?: BuildConfig.DEFAULT_ROOTFS_URL,
        compatMode = prefs.getBoolean(KEY_COMPAT, false),
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_BASE_URL, settings.providerBaseUrl)
            .putString(KEY_API_KEY, settings.apiKey)
            .putString(KEY_MODEL, settings.model)
            .putString(KEY_MCP_URL, settings.mcpUrl)
            .putString(KEY_MCP_TOKEN, settings.mcpToken)
            .putString(KEY_ROOTFS_URL, settings.rootfsUrl)
            .putBoolean(KEY_COMPAT, settings.compatMode)
            .apply()
    }

    private companion object {
        const val KEY_BASE_URL = "provider_base_url"
        const val KEY_API_KEY = "api_key"
        const val KEY_MODEL = "model"
        const val KEY_MCP_URL = "mcp_url"
        const val KEY_MCP_TOKEN = "mcp_token"
        const val KEY_ROOTFS_URL = "rootfs_url"
        const val KEY_COMPAT = "compat_mode"
    }
}
