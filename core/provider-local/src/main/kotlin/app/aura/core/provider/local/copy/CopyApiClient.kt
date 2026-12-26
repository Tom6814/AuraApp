package app.aura.core.provider.local.copy

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class CopyUpstreamException(message: String, cause: Throwable? = null) : Exception(message, cause)

class CopyApiClient(
    private val baseUrls: List<HttpUrl> = defaultBaseUrls(),
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    suspend fun get(
        path: String,
        query: List<Pair<String, String>> = emptyList(),
        token: String? = null,
    ): JsonObject {
        return request("GET", path, query, emptyList(), token)
    }

    suspend fun postForm(
        path: String,
        form: List<Pair<String, String>>,
        token: String? = null,
        query: List<Pair<String, String>> = emptyList(),
    ): JsonObject {
        return request("POST", path, query, form, token)
    }

    suspend fun deleteForm(
        path: String,
        form: List<Pair<String, String>>,
        token: String? = null,
        query: List<Pair<String, String>> = emptyList(),
    ): JsonObject {
        return request("DELETE", path, query, form, token)
    }

    private suspend fun request(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        token: String?,
    ): JsonObject = withContext(Dispatchers.IO) {
        var lastError: Exception = CopyUpstreamException("all Copy API domains failed")
        var businessError: Exception? = null
        for (baseUrl in baseUrls) {
            try {
                return@withContext execute(baseUrl, method, path, query, form, token, appFallback = false)
            } catch (error: Exception) {
                if (businessError == null && error is CopyUpstreamException) {
                    businessError = error
                }
                lastError = CopyUpstreamException("${baseUrl.host}: ${error.message}", error)
            }
        }
        throw businessError ?: lastError
    }

    private fun execute(
        baseUrl: HttpUrl,
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        token: String?,
        appFallback: Boolean,
    ): JsonObject {
        val urlBuilder = baseUrl.newBuilder().encodedPath(baseUrl.encodedPath.trimEnd('/') + path)
        query.forEach { (name, value) -> urlBuilder.addQueryParameter(name, value) }
        val requestBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
            .header("version", API_VERSION)
            .header("Origin", "https://2025copy.com")
            .header("region", "0")
            .header("webp", "0")
            .header("platform", "1")
        if (!token.isNullOrBlank()) {
            requestBuilder.header("authorization", "Token $token")
        }
        if (appFallback) {
            requestBuilder
                .header("x-requested-with", "com.manga2020.app")
                .header("User-Agent", APP_USER_AGENT)
        } else {
            requestBuilder
                .header("Accept-Language", "en-US,en;q=0.9,zh-TW;q=0.8,zh;q=0.7")
                .header("sec-fetch-dest", "document")
                .header("sec-fetch-mode", "navigate")
                .header("sec-fetch-site", "same-origin")
                .header("sec-fetch-user", "?1")
                .header("upgrade-insecure-requests", "1")
                .header("User-Agent", USER_AGENT)
        }
        when (method) {
            "GET" -> requestBuilder.get()
            "POST" -> {
                val body = FormBody.Builder()
                    .apply { form.forEach { (name, value) -> add(name, value) } }
                    .build()
                requestBuilder.post(body)
            }
            "DELETE" -> {
                val body = FormBody.Builder()
                    .apply { form.forEach { (name, value) -> add(name, value) } }
                    .build()
                requestBuilder.delete(body)
            }
            else -> throw IllegalArgumentException("unsupported method: $method")
        }
        val request = requestBuilder.build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw CopyUpstreamException("HTTP ${response.code}")
            }
            val body = response.body?.string() ?: throw CopyUpstreamException("empty response")
            val root = Json.parseToJsonElement(body).jsonObject
            val code = root["code"]?.jsonPrimitive?.intOrNull ?: 0
            if (code != 200) {
                val message = root["message"]?.jsonPrimitive?.content ?: "Copy upstream error"
                if (!appFallback && isAntiPiracy(message)) {
                    return execute(baseUrl, method, path, query, form, token, appFallback = true)
                }
                throw CopyUpstreamException(message)
            }
            return (root["results"] as? JsonObject) ?: JsonObject(emptyMap())
        }
    }

    private fun isAntiPiracy(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("破解") ||
            lower.contains("正版") ||
            lower.contains("请到官网") ||
            lower.contains("請到官網") ||
            lower.contains("download") ||
            lower.contains("更新最新app")
    }

    companion object {
        private const val API_VERSION = "2025.05.09"
        private const val USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private const val APP_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.5735.196 Mobile Safari/537.36 iDOKit/1.0.0 RSSX/1.0.0"

        val productionDomains = listOf(
            "api.copy3000.com",
            "api.copy2000.online",
            "api.mangacopy.com",
            "api.2025copy.com",
        )

        fun defaultBaseUrls(): List<HttpUrl> = productionDomains.map { domain ->
            HttpUrl.Builder().scheme("https").host(domain).encodedPath("/api/v3").build()
        }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }
}
