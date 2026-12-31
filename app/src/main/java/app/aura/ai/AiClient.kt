package app.aura.ai

import android.content.Context
import app.aura.data.CredentialCipher
import app.aura.data.json
import app.aura.host.ActionException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Talks to any OpenAI-compatible service. The key stays on this side; scripts never see it. */
class AiClient(context: Context) {
    private val preferences = context.getSharedPreferences("aura_ai_companion", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private val endpoint get() = preferences.getString("endpoint", null)?.trim()?.trimEnd('/').orEmpty().ifBlank { ENDPOINT }
    private val model get() = preferences.getString("model", null)?.trim().orEmpty().ifBlank { MODEL }
    private val key
        get() = preferences.getString("api_key", null)
            ?.let { runCatching { CredentialCipher.decrypt(it) }.getOrNull() }
            ?.ifBlank { null }

    fun settings(): JSONObject = json("endpoint" to endpoint, "model" to model, "configured" to (key != null))

    /** A null [apiKey] keeps the stored one; an empty one removes it. */
    fun save(endpoint: String, model: String, apiKey: String?) {
        val address = endpoint.trim().trimEnd('/')
        require(address.startsWith("https://") || address.startsWith("http://")) { "接口地址要以 http:// 或 https:// 开头" }
        preferences.edit().apply {
            putString("endpoint", address)
            putString("model", model.trim())
            when {
                apiKey == null -> Unit
                apiKey.isBlank() -> remove("api_key")
                else -> putString("api_key", CredentialCipher.encrypt(apiKey.trim()))
            }
        }.apply()
    }

    /** Returns the assistant message as the service sent it, tool calls included. */
    suspend fun complete(messages: JSONArray, tools: JSONArray?): JSONObject {
        val key = key ?: throw ActionException("ai_not_configured", "请先在设置里填写 AI 的 API Key")
        val body = JSONObject().put("model", model).put("messages", messages)
        if (tools != null && tools.length() > 0) body.put("tools", tools)
        val request = Request.Builder()
            .url("$endpoint/chat/completions")
            .header("Authorization", "Bearer $key")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return runInterruptible(Dispatchers.IO) {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ActionException("ai_http_${response.code}", "AI 服务返回 HTTP ${response.code}：${text.take(200)}")
                }
                runCatching { JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message") }
                    .getOrElse { throw ActionException("ai_bad_reply", "AI 服务的回复格式无法识别") }
            }
        }
    }

    private companion object {
        const val ENDPOINT = "https://api.deepseek.com/v1"
        const val MODEL = "deepseek-chat"
    }
}
