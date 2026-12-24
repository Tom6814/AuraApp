package app.aura.core.provider.local.bika

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class BikaUpstreamException(message: String, cause: Throwable? = null) : Exception(message, cause)

class BikaBusinessException(message: String) : Exception(message)

class BikaAuthException(message: String = "哔咔登录已过期") : Exception(message)

class BikaApiClient(
    private val apiBaseUrls: List<HttpUrl> = defaultApiBaseUrls(),
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
    private val nonceFactory: () -> String = { BikaSigning.nonce() },
) {
    suspend fun get(
        path: String,
        query: List<Pair<String, String>> = emptyList(),
        token: String? = null,
    ): JsonElement = request("GET", path, query, null, token)

    suspend fun post(
        path: String,
        query: List<Pair<String, String>> = emptyList(),
        body: JsonObject,
        token: String? = null,
    ): JsonElement = request("POST", path, query, body, token)

    suspend fun signIn(email: String, password: String): String {
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
        }
        val data = post("/auth/sign-in", body = body).asObject()
            ?: throw BikaUpstreamException("哔咔登录响应格式错误")
        return data["token"]?.jsonPrimitive?.content
            ?: throw BikaBusinessException("哔咔登录未返回 token")
    }

    private suspend fun request(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        body: JsonObject?,
        token: String?,
    ): JsonElement = withContext(Dispatchers.IO) {
        var lastError: Exception = BikaUpstreamException("all Bika API routes failed")
        for (baseUrl in apiBaseUrls) {
            try {
                return@withContext execute(baseUrl, method, path, query, body, token)
            } catch (error: BikaBusinessException) {
                throw error
            } catch (error: BikaAuthException) {
                throw error
            } catch (error: Exception) {
                lastError = BikaUpstreamException("${baseUrl.host}: ${error.message}", error)
            }
        }
        throw lastError
    }

    private fun execute(
        baseUrl: HttpUrl,
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        body: JsonObject?,
        token: String?,
    ): JsonElement {
        val normalizedPath = path.trimStart('/')
        val encodedQuery = encodeQuery(query)
        val pathWithQuery = normalizedPath + if (encodedQuery.isEmpty()) "" else "?$encodedQuery"
        val epochSeconds = nowEpochSeconds()
        val nonce = nonceFactory()
        val urlBuilder = baseUrl.newBuilder().encodedPath("/$normalizedPath")
        if (encodedQuery.isNotEmpty()) {
            urlBuilder.encodedQuery(encodedQuery)
        }

        val requestBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("api-key", BikaSigning.API_KEY)
            .header("accept", "application/vnd.picacomic.com.v1+json")
            .header("app-channel", "3")
            .header("time", epochSeconds.toString())
            .header("nonce", nonce)
            .header("signature", BikaSigning.signature(pathWithQuery, epochSeconds, nonce, method))
            .header("app-version", "2.2.1.3.3.4")
            .header("app-uuid", "defaultUuid")
            .header("app-platform", "android")
            .header("app-build-version", "45")
            .header("user-agent", "okhttp/3.8.1")
            .header("image-quality", "original")

        if (!token.isNullOrBlank()) {
            requestBuilder.header("authorization", token)
        }

        when (method) {
            "GET" -> requestBuilder.get()
            "POST" -> requestBuilder.post(
                body.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()),
            )
            else -> throw IllegalArgumentException("unsupported method: $method")
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val raw = response.body?.bytes() ?: throw BikaUpstreamException("empty response")
            if (response.code >= 500) {
                throw BikaUpstreamException("HTTP ${response.code}")
            }
            val envelope = Json.parseToJsonElement(raw.decodeToString()).jsonObject
            val code = envelope["code"]?.jsonPrimitive?.intOrNull ?: 0
            if (response.code == 401 || code == 401) {
                throw BikaAuthException()
            }
            if (code != 0 && code != 200) {
                val message = envelope["message"]?.jsonPrimitive?.content ?: "哔咔上游错误"
                throw BikaBusinessException(message)
            }
            return envelope["data"] ?: JsonObject(emptyMap())
        }
    }

    private fun encodeQuery(query: List<Pair<String, String>>): String {
        return query.joinToString("&") { (name, value) ->
            URLEncoder.encode(name, StandardCharsets.UTF_8) +
                "=" +
                URLEncoder.encode(value, StandardCharsets.UTF_8)
        }
    }

    private fun JsonElement.asObject(): JsonObject? = this as? JsonObject

    companion object {
        val productionBaseUrls = listOf(
            "https://picaapi.picacomic.com/",
            "https://picaapi.go2778.com/",
        )

        fun defaultApiBaseUrls(): List<HttpUrl> = productionBaseUrls.map { it.toHttpUrl() }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }
}
