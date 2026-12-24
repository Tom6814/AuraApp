package app.aura.core.provider.local.jm

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class JmUpstreamException(message: String, cause: Throwable? = null) : Exception(message, cause)

class JmBusinessException(message: String) : Exception(message)

data class JmResponse(
    val body: ByteArray,
    val cookies: Map<String, String>,
)

data class JmLoginSession(
    val cookies: Map<String, String>,
    val user: JsonObject?,
)

class JmApiClient(
    private val apiBaseUrls: List<HttpUrl> = defaultApiBaseUrls(),
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
) {
    suspend fun get(
        path: String,
        query: List<Pair<String, String>> = emptyList(),
        cookies: Map<String, String> = emptyMap(),
    ): ByteArray = request("GET", path, query, emptyList(), cookies)

    suspend fun post(
        path: String,
        form: List<Pair<String, String>>,
        cookies: Map<String, String> = emptyMap(),
    ): ByteArray = request("POST", path, emptyList(), form, cookies)

    suspend fun signIn(username: String, password: String): JmLoginSession {
        val response = postWithMetadata(
            "/login",
            listOf("username" to username, "password" to password),
        )
        val root = Json.parseToJsonElement(response.body.decodeToString()).jsonObject
        val cookies = response.cookies.toMutableMap()
        root["s"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { cookies["AVS"] = it }
        return JmLoginSession(
            cookies = cookies.toMap(),
            user = root,
        )
    }

    private suspend fun postWithMetadata(
        path: String,
        form: List<Pair<String, String>>,
        cookies: Map<String, String> = emptyMap(),
    ): JmResponse = requestWithMetadata("POST", path, emptyList(), form, cookies)

    private suspend fun request(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        cookies: Map<String, String>,
    ): ByteArray = withContext(Dispatchers.IO) {
        var lastError: Exception = JmUpstreamException("all JM API domains failed")
        for (baseUrl in apiBaseUrls) {
            try {
                return@withContext execute(baseUrl, method, path, query, form, cookies).body
            } catch (error: JmBusinessException) {
                throw error
            } catch (error: Exception) {
                lastError = JmUpstreamException("${baseUrl.host}: ${error.message}", error)
            }
        }
        throw lastError
    }

    private suspend fun requestWithMetadata(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        cookies: Map<String, String>,
    ): JmResponse = withContext(Dispatchers.IO) {
        var lastError: Exception = JmUpstreamException("all JM API domains failed")
        for (baseUrl in apiBaseUrls) {
            try {
                return@withContext execute(baseUrl, method, path, query, form, cookies)
            } catch (error: JmBusinessException) {
                throw error
            } catch (error: Exception) {
                lastError = JmUpstreamException("${baseUrl.host}: ${error.message}", error)
            }
        }
        throw lastError
    }

    private fun execute(
        baseUrl: HttpUrl,
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        cookies: Map<String, String>,
    ): JmResponse {
        val epochSeconds = nowEpochSeconds()
        val urlBuilder = baseUrl.newBuilder().encodedPath(path)
        query.forEach { (name, value) -> urlBuilder.addQueryParameter(name, value) }

        val requestBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("token", JmCrypto.token(epochSeconds))
            .header("tokenparam", JmCrypto.tokenParam(epochSeconds))
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)

        if (cookies.isNotEmpty()) {
            requestBuilder.header(
                "Cookie",
                cookies.entries.joinToString("; ") { (name, value) -> "$name=$value" },
            )
        }

        when (method) {
            "GET" -> requestBuilder.get()
            "POST" -> {
                val body = FormBody.Builder()
                    .apply { form.forEach { (name, value) -> add(name, value) } }
                    .build()
                requestBuilder.post(body)
            }
            else -> throw IllegalArgumentException("unsupported method: $method")
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw JmUpstreamException("HTTP ${response.code}")
            }
            val body = response.body?.bytes() ?: throw JmUpstreamException("empty response")
            val envelope = Json.parseToJsonElement(body.decodeToString()).jsonObject
            val code = envelope["code"]?.jsonPrimitive?.intOrNull ?: 0
            if (code != 200) {
                val message = envelope["errorMsg"]?.jsonPrimitive?.content ?: "JM upstream error"
                throw JmBusinessException(message)
            }
            val responseCookies = response.headers.values("Set-Cookie").mapNotNull { header ->
                val first = header.substringBefore(';')
                val name = first.substringBefore('=', "")
                val value = first.substringAfter('=', "")
                if (name.isBlank()) null else name to value
            }.toMap()
            val data = envelope["data"] ?: JsonNull
            val bytes = if (data is JsonPrimitive && data.isString) {
                JmCrypto.decryptData(data.content, epochSeconds)
            } else {
                data.toString().toByteArray(Charsets.UTF_8)
            }
            return JmResponse(bytes, responseCookies)
        }
    }

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36"

        val productionDomains = listOf(
            "www.cdnhjk.net",
            "www.cdngwc.cc",
            "www.cdngwc.net",
            "www.cdngwc.club",
        )

        fun defaultApiBaseUrls(): List<HttpUrl> = productionDomains.map { domain ->
            HttpUrl.Builder().scheme("https").host(domain).build()
        }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }
}
