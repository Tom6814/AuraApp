package app.aura.core.provider.local.jm

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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
    apiBaseUrls: List<HttpUrl>? = null,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
) {
    private val configuredApiBaseUrls = apiBaseUrls
    private val apiDomainFailureCounts = ConcurrentHashMap<String, Int>()
    private val sessionCookies = ConcurrentHashMap<String, String>()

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

    /** Some mobile endpoints return HTML rather than the usual encrypted JSON envelope. */
    suspend fun getRaw(
        path: String,
        query: List<Pair<String, String>> = emptyList(),
        cookies: Map<String, String> = emptyMap(),
        secret: String = JmCrypto.APP_SECRET,
    ): ByteArray = requestRaw("GET", path, query, emptyList(), cookies, secret)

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
    ): ByteArray {
        ensureLatestApiDomains()
        return withContext(Dispatchers.IO) {
            var lastError: Exception = JmUpstreamException("all JM API domains failed")
            for (baseUrl in currentApiBaseUrls()) {
                try {
                    apiDomainFailureCounts.remove(baseUrl.host)
                    return@withContext execute(baseUrl, method, path, query, form, cookies).body
                } catch (error: JmBusinessException) {
                    throw error
                } catch (error: Exception) {
                    apiDomainFailureCounts.merge(baseUrl.host, 1, Int::plus)
                    lastError = JmUpstreamException("${baseUrl.host}: ${error.message}", error)
                }
            }
            throw lastError
        }
    }

    private suspend fun requestRaw(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        cookies: Map<String, String>,
        secret: String,
    ): ByteArray {
        ensureLatestApiDomains()
        return withContext(Dispatchers.IO) {
            var lastError: Exception = JmUpstreamException("all JM API domains failed")
            for (baseUrl in currentApiBaseUrls()) {
                try {
                    apiDomainFailureCounts.remove(baseUrl.host)
                    return@withContext executeRaw(baseUrl, method, path, query, form, cookies, secret).body
                } catch (error: Exception) {
                    apiDomainFailureCounts.merge(baseUrl.host, 1, Int::plus)
                    lastError = JmUpstreamException("${baseUrl.host}: ${error.message}", error)
                }
            }
            throw lastError
        }
    }

    private suspend fun requestWithMetadata(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        cookies: Map<String, String>,
    ): JmResponse {
        ensureLatestApiDomains()
        return withContext(Dispatchers.IO) {
            var lastError: Exception = JmUpstreamException("all JM API domains failed")
            for (baseUrl in currentApiBaseUrls()) {
                try {
                    apiDomainFailureCounts.remove(baseUrl.host)
                    return@withContext execute(baseUrl, method, path, query, form, cookies)
                } catch (error: JmBusinessException) {
                    throw error
                } catch (error: Exception) {
                    apiDomainFailureCounts.merge(baseUrl.host, 1, Int::plus)
                    lastError = JmUpstreamException("${baseUrl.host}: ${error.message}", error)
                }
            }
            throw lastError
        }
    }

    private fun currentApiBaseUrls(): List<HttpUrl> =
        (configuredApiBaseUrls ?: defaultApiBaseUrls()).sortedBy { apiDomainFailureCounts[it.host] ?: 0 }

    private suspend fun ensureLatestApiDomains() {
        if (configuredApiBaseUrls != null || apiDomainsLoaded) return
        apiDomainMutex.withLock {
            if (apiDomainsLoaded) return
            for (endpoint in API_DOMAIN_SERVER_URLS) {
                val domains = withContext(Dispatchers.IO) { fetchDomainServer(endpoint) }
                if (!domains.isNullOrEmpty()) {
                    updateProductionDomains(domains)
                    break
                }
            }
            apiDomainsLoaded = true
        }
    }

    private fun fetchDomainServer(endpoint: String): List<String>? = runCatching {
        httpClient.newCall(Request.Builder().url(endpoint).get().build()).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            var text = response.body?.string().orEmpty()
            while (text.isNotEmpty() && text.first().code > 127) {
                text = text.substring(1)
            }
            val decrypted = JmCrypto.decryptDomainServerData(text).decodeToString()
            val root = Json.parseToJsonElement(decrypted).jsonObject
            val server = root["Server"] as? JsonArray ?: return@runCatching null
            server.mapNotNull { element -> (element as? JsonPrimitive)?.content }
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .ifEmpty { null }
        }
    }.getOrNull()

    private fun execute(
        baseUrl: HttpUrl,
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        cookies: Map<String, String>,
    ): JmResponse {
        val epochSeconds = nowEpochSeconds()
        val raw = executeRaw(baseUrl, method, path, query, form, cookies, JmCrypto.APP_SECRET, epochSeconds)
        if (path == "/setting") {
            sessionCookies.putAll(raw.cookies)
        }
        val envelope = Json.parseToJsonElement(raw.body.decodeToString()).jsonObject
        val code = envelope["code"]?.jsonPrimitive?.intOrNull ?: 0
        if (code != 200) {
            val message = envelope["errorMsg"]?.jsonPrimitive?.content ?: "JM upstream error"
            throw JmBusinessException(message)
        }
        val data = envelope["data"] ?: JsonNull
        val bytes = if (data is JsonPrimitive && data.isString) {
            JmCrypto.decryptData(data.content, epochSeconds)
        } else {
            data.toString().toByteArray(Charsets.UTF_8)
        }
        if (path == "/chapter") {
            val chapter = runCatching { Json.parseToJsonElement(bytes.decodeToString()).jsonObject }.getOrNull()
            val images = chapter?.get("images") as? JsonArray
            if (chapter?.get("name") != null && (images == null || images.isEmpty())) {
                throw JmUpstreamException("incomplete chapter response")
            }
        }
        return JmResponse(bytes, raw.cookies)
    }

    private fun executeRaw(
        baseUrl: HttpUrl,
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        cookies: Map<String, String>,
        secret: String,
        epochSeconds: Long = nowEpochSeconds(),
    ): JmResponse {
        val urlBuilder = baseUrl.newBuilder().encodedPath(path)
        query.forEach { (name, value) -> urlBuilder.addQueryParameter(name, value) }

        val requestBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("token", JmCrypto.token(epochSeconds, secret))
            .header("tokenparam", JmCrypto.tokenParam(epochSeconds))
            .header("User-Agent", USER_AGENT)

        val requestCookies = sessionCookies + cookies
        if (requestCookies.isNotEmpty()) {
            requestBuilder.header(
                "Cookie",
                requestCookies.entries.joinToString("; ") { (name, value) -> "$name=$value" },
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
            val responseCookies = response.headers.values("Set-Cookie").mapNotNull { header ->
                val first = header.substringBefore(';')
                val name = first.substringBefore('=', "")
                val value = first.substringAfter('=', "")
                if (name.isBlank()) null else name to value
            }.toMap()
            return JmResponse(body, responseCookies)
        }
    }

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36"

        private val defaultProductionDomains = listOf(
            "www.cdnbtd.net",
            "www.cdnutc.cc",
            "www.cdngwc.net",
            "www.cdngwc.club",
        )

        @Volatile
        private var updatedProductionDomains: List<String>? = null

        val productionDomains: List<String>
            get() = updatedProductionDomains ?: defaultProductionDomains

        private val API_DOMAIN_SERVER_URLS = listOf(
            "https://rup4a04-c01.tos-ap-southeast-1.bytepluses.com/newsvr-2025.txt",
            "https://rup4a04-c02.tos-cn-hongkong.bytepluses.com/newsvr-2025.txt",
            "https://rup4a04-c03.tos-cn-beijing.bytepluses.com.cn/newsvr-2025.txt",
        )

        private val apiDomainMutex = Mutex()

        @Volatile
        private var apiDomainsLoaded = false

        fun updateProductionDomains(domains: List<String>) {
            val cleaned = domains.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
            if (cleaned.isNotEmpty()) {
                updatedProductionDomains = cleaned
            }
        }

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
