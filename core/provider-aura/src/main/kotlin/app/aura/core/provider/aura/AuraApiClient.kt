package app.aura.core.provider.aura

import app.aura.core.domain.AuraSession
import app.aura.core.domain.AuraUser
import app.aura.core.domain.ClientManifest
import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.DeviceInfo
import app.aura.core.domain.HistorySyncItem
import app.aura.core.domain.HistorySyncResult
import app.aura.core.domain.PagedResult
import app.aura.core.domain.ReaderSettings
import app.aura.core.domain.ReadingHistory
import app.aura.core.domain.ServerDownloadStatus
import app.aura.core.domain.ServerDownloadTask
import app.aura.core.domain.ServerDownloadType
import app.aura.core.domain.UpstreamAccountState
import app.aura.core.domain.UpstreamLinkState
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class AuraApiException(
    val code: String,
    message: String,
    val httpStatus: Int,
    val unauthorized: Boolean = false,
) : Exception(message)

class AuraApiClient(
    serverBaseUrl: String,
    private val sessionStore: AuraSessionStore = InMemoryAuraSessionStore(),
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    private val baseUrl = serverBaseUrl.trimEnd('/').toHttpUrl()
    private val sessionMutex = Mutex()
    private var cachedSession: AuraSession? = null
    private var sessionLoaded = false

    suspend fun hasStoredSession(): Boolean = currentSession() != null

    suspend fun currentUsername(): String? = currentSession()?.user?.username?.ifBlank { null }

    suspend fun manifest(): ClientManifest {
        val data = execute("/api/client/manifest", "GET", authenticated = false)
        return ClientManifest(
            serverVersion = data.string("serverVersion"),
            apiVersion = data.int("apiVersion") ?: 1,
            minClientVersion = data.string("minClientVersion"),
            sources = data.array("sources").mapNotNull(::source),
            telemetryEnabled = data.obj("features")?.boolean("telemetry") ?: false,
        )
    }

    suspend fun login(credentials: Credentials, device: DeviceInfo): AuraSession {
        val body = buildJsonObject {
            put("username", credentials.username)
            put("password", credentials.password)
            put("device", buildJsonObject {
                put("deviceId", device.deviceId)
                put("platform", device.platform)
                put("model", device.name)
                put("appVersion", device.appVersion)
            })
        }
        val data = execute("/api/client/auth/login", "POST", jsonBody = body, authenticated = false)
        val session = parseSession(data).copy(deviceId = device.deviceId)
        saveSession(session)
        return session
    }

    /**
     * Exchanges an OAuth authorization code for a full client session. Unlike the enveloped
     * `/api/client` endpoints, the token endpoint speaks plain OAuth JSON, so it needs
     * its own form-encoded request. Errors from the endpoint use `error`/`error_description`.
     */
    suspend fun loginWithOAuthCode(code: String, verifier: String, device: DeviceInfo): AuraSession = withContext(Dispatchers.IO) {
        val form = okhttp3.FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", OAUTH_REDIRECT_URI)
            .add("client_id", OAUTH_CLIENT_ID)
            .add("code_verifier", verifier)
            .build()
        val url = baseUrl.newBuilder().encodedPath("/api/mcp/oauth/token").build()
        val request = Request.Builder().url(url).post(form).header("Accept", "application/json").build()
        httpClient.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val root = runCatching { Json.parseToJsonElement(text).asObject() }.getOrNull()
                ?: throw AuraApiException("invalid_response", "Aura 授权响应不是有效的 JSON", response.code)
            if (!response.isSuccessful || root["error"] != null) {
                val description = root.string("error_description").ifBlank { "授权登录失败（HTTP ${response.code}）" }
                throw AuraApiException(
                    code = root.string("error").ifBlank { "oauth_failed" },
                    message = description,
                    httpStatus = response.code,
                    unauthorized = response.code == 401,
                )
            }
            val session = parseSession(root).copy(deviceId = device.deviceId)
            saveSession(session)
            session
        }
    }

    /** Upstream credentials bound on the server, for automatic re-login. Requires an app-scope token. */
    suspend fun upstreamCredentials(): Map<ContentSource, Credentials> {
        val data = authed("/api/client/auth/credentials", "GET")
        return listOf("jm", "bika", "copy").mapNotNull { key ->
            val obj = data.obj(key) ?: return@mapNotNull null
            val src = source(JsonPrimitive(key)) ?: return@mapNotNull null
            val username = obj.string("username")
            val password = obj.string("password")
            if (username.isBlank() || password.isBlank()) return@mapNotNull null
            src to Credentials(username, password)
        }.toMap()
    }

    suspend fun refresh(refreshToken: String): AuraSession {
        val body = buildJsonObject { put("refreshToken", refreshToken) }
        val data = execute("/api/client/auth/refresh", "POST", jsonBody = body, authenticated = false)
        val session = parseSession(data)
        saveSession(session)
        return session
    }

    suspend fun logout() {
        val session = currentSession()
        runCatching {
            execute(
                "/api/client/auth/logout",
                "POST",
                jsonBody = buildJsonObject {
                    put("refreshToken", session?.refreshToken.orEmpty())
                },
                authenticated = session != null,
                retryAuth = false,
            )
        }
        sessionMutex.withLock {
            cachedSession = null
            sessionLoaded = true
        }
        sessionStore.clear()
    }

    suspend fun me(): AuraUser {
        val data = authed("/api/client/auth/me", "GET")
        return parseUser(data.obj("user") ?: data)
    }

    suspend fun upstreamAccounts(): List<UpstreamAccountState> {
        val data = authed("/api/client/upstream-accounts", "GET")
        return listOf("jm", "bika", "copy").mapNotNull { key ->
            val obj = data.obj(key) ?: return@mapNotNull null
            val src = source(JsonPrimitive(key)) ?: return@mapNotNull null
            upstreamState(src, obj)
        }
    }

    suspend fun bindUpstreamAccount(source: ContentSource, credentials: Credentials): UpstreamAccountState {
        val data = authed(
            "/api/client/upstream-accounts/${source.id}",
            "POST",
            jsonBody = buildJsonObject {
                put("username", credentials.username)
                put("password", credentials.password)
            },
        )
        return upstreamState(source, data)
    }

    suspend fun deleteUpstreamAccount(source: ContentSource) {
        authed("/api/client/upstream-accounts/${source.id}", "DELETE")
    }

    suspend fun historySince(epochMillis: Long): List<ReadingHistory> {
        val data = authed(
            "/api/client/sync/history",
            "GET",
            query = listOf("since" to epochMillis.toString(), "limit" to "200"),
        )
        return data.array("items").mapNotNull { item ->
            val obj = item.asObject() ?: return@mapNotNull null
            val src = source(obj["source"]) ?: return@mapNotNull null
            val comicId = obj.string("comicId")
            if (comicId.isBlank()) return@mapNotNull null
            ReadingHistory(
                comicId = comicId,
                source = src,
                chapterId = obj.string("chapterId").ifBlank { null },
                pageIndex = obj.int("pageIndex") ?: 0,
                updatedAtEpochMillis = normalizeMillis(obj.long("updatedAt") ?: 0L),
                comicTitle = obj.string("comicTitle").ifBlank { null },
                chapterTitle = obj.string("chapterTitle").ifBlank { null },
                progress = (obj.double("progress") ?: 0.0).toFloat().coerceIn(0f, 1f),
            )
        }
    }

    suspend fun pushHistory(items: List<HistorySyncItem>): List<HistorySyncResult> {
        val body = buildJsonObject {
            put("items", JsonArray(items.map { item ->
                buildJsonObject {
                    put("clientMutationId", item.clientMutationId)
                    put("source", item.source.id)
                    put("comicId", item.comicId)
                    put("chapterId", item.chapterId.orEmpty())
                    put("pageIndex", item.pageIndex)
                    put("progress", item.progress)
                    item.comicTitle?.let { put("comicTitle", it) }
                    item.chapterTitle?.let { put("chapterTitle", it) }
                    put("updatedAt", item.updatedAtEpochMillis)
                }
            }))
        }
        val data = authed("/api/client/sync/history/batch", "POST", jsonBody = body)
        return data.array("results").mapNotNull { item ->
            val obj = item.asObject() ?: return@mapNotNull null
            HistorySyncResult(
                clientMutationId = obj.string("clientMutationId"),
                accepted = obj.boolean("accepted") ?: false,
                serverUpdatedAtEpochMillis = obj.long("serverUpdatedAt")?.let(::normalizeMillis),
                conflict = obj.boolean("conflict") ?: false,
            )
        }
    }

    suspend fun saveReaderSettings(settings: ReaderSettings) {
        authed(
            "/api/client/sync/reader-settings",
            "PUT",
            jsonBody = buildJsonObject {
                put("settings", buildJsonObject {
                    put("initial", settings.preloadPages.coerceIn(1, 12))
                    put("batch", 3)
                    put("width", 100)
                    put("gap", 0)
                    put("keep_pages", 2)
                })
            },
        )
    }

    suspend fun downloadTasks(
        status: ServerDownloadStatus?,
        type: ServerDownloadType?,
        page: Int,
    ): PagedResult<ServerDownloadTask> {
        val query = mutableListOf("page" to page.coerceAtLeast(1).toString(), "size" to "20")
        status?.let { query += "status" to it.name.lowercase() }
        type?.let { query += "type" to it.name.snakeCase() }
        val data = authed("/api/client/downloads/tasks", "GET", query = query)
        val items = data.array("items").mapNotNull(::downloadTask)
        val size = data.int("size") ?: 20
        val total = data.int("total") ?: items.size
        return PagedResult(items, page, hasMore = page * size < total)
    }

    suspend fun downloadTask(id: String): ServerDownloadTask {
        val data = authed("/api/client/downloads/tasks/$id", "GET")
        return downloadTask(data) ?: throw AuraApiException("not_found", "下载任务不存在", 404)
    }

    suspend fun deleteDownloadTask(id: String) {
        authed("/api/client/downloads/tasks/$id", "DELETE")
    }

    private suspend fun authed(
        path: String,
        method: String,
        query: List<Pair<String, String>> = emptyList(),
        jsonBody: JsonObject? = null,
    ): JsonObject {
        try {
            return execute(path, method, query, jsonBody, authenticated = true, retryAuth = false)
        } catch (error: AuraApiException) {
            if (!error.unauthorized) {
                throw error
            }
            val refreshToken = currentSession()?.refreshToken ?: throw error
            refresh(refreshToken)
            return execute(path, method, query, jsonBody, authenticated = true, retryAuth = false)
        }
    }

    private suspend fun execute(
        path: String,
        method: String,
        query: List<Pair<String, String>> = emptyList(),
        jsonBody: JsonObject? = null,
        authenticated: Boolean,
        retryAuth: Boolean = true,
    ): JsonObject = withContext(Dispatchers.IO) {
        val urlBuilder = baseUrl.newBuilder().encodedPath(path)
        query.forEach { (name, value) -> urlBuilder.addQueryParameter(name, value) }
        val requestBuilder = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
        if (authenticated) {
            val token = currentSession()?.accessToken
                ?: throw AuraApiException("unauthorized", "尚未登录 Aura", 401, unauthorized = true)
            requestBuilder.header("Authorization", "Bearer $token")
        }
        if (jsonBody != null) {
            requestBuilder.method(
                method,
                jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType()),
            )
        } else {
            requestBuilder.method(method, null)
        }
        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val root = runCatching { Json.parseToJsonElement(text).asObject() }.getOrNull()
            val errorObject = root?.obj("error")
            if (!response.isSuccessful || errorObject != null) {
                val code = errorObject.string("code").ifBlank { "http_${response.code}" }
                val message = errorObject.string("message").ifBlank { "Aura 服务请求失败（HTTP ${response.code}）" }
                throw AuraApiException(
                    code = code,
                    message = message,
                    httpStatus = response.code,
                    unauthorized = response.code == 401 || code in setOf("unauthorized", "token_expired"),
                )
            }
            val data = root?.get("data") as? JsonObject
            data ?: root ?: JsonObject(emptyMap())
        }
    }

    private suspend fun currentSession(): AuraSession? {
        sessionMutex.withLock {
            if (!sessionLoaded) {
                cachedSession = sessionStore.load()
                sessionLoaded = true
            }
            return cachedSession
        }
    }

    private suspend fun saveSession(session: AuraSession) {
        sessionMutex.withLock {
            cachedSession = session
            sessionLoaded = true
        }
        sessionStore.save(session)
    }

    private fun parseSession(data: JsonObject): AuraSession {
        val access = data.string("accessToken")
        if (access.isBlank()) {
            throw AuraApiException("invalid_response", "Aura 登录响应缺少 accessToken", 200)
        }
        val expiresIn = data.long("expiresIn") ?: 604800L
        return AuraSession(
            accessToken = access,
            refreshToken = data.string("refreshToken").ifBlank { null },
            expiresAtEpochMillis = System.currentTimeMillis() + expiresIn * 1000L,
            user = parseUser(data.obj("user") ?: JsonObject(emptyMap())),
            deviceId = "",
        )
    }

    private fun parseUser(obj: JsonObject): AuraUser {
        return AuraUser(
            username = obj.string("username"),
            isAdmin = obj.boolean("isAdmin") ?: false,
        )
    }

    private fun upstreamState(source: ContentSource, obj: JsonObject): UpstreamAccountState {
        val declaredCapabilities = obj.array("capabilities").mapNotNull { it.asString() }
        val capabilities = declaredCapabilities.ifEmpty {
            when (source) {
                ContentSource.Jm -> listOf("favorites", "comments", "checkin", "favoriteFolders")
                ContentSource.Bika -> listOf("favorites", "comments", "checkin")
                ContentSource.Copy -> listOf("favorites", "commentsRead")
                else -> emptyList()
            }
        }
        val status = obj.string("status").ifBlank {
            if (obj.boolean("ok") == true) "linked" else "unlinked"
        }
        return UpstreamAccountState(
            source = source,
            state = when (status) {
                "linked" -> UpstreamLinkState.Linked
                "expired" -> UpstreamLinkState.Expired
                else -> UpstreamLinkState.Unlinked
            },
            maskedUsername = obj.string("username").ifBlank { null },
            accountRequired = obj.boolean("accountRequired") ?: true,
            canFavorite = "favorites" in capabilities,
            canComment = "comments" in capabilities || "commentsRead" in capabilities,
            canCheckin = "checkin" in capabilities,
            expiredReason = obj.string("expiredReason").ifBlank { null },
        )
    }

    private fun downloadTask(element: JsonElement): ServerDownloadTask? {
        val obj = element.asObject() ?: return null
        val src = source(obj["source"]) ?: return null
        return ServerDownloadTask(
            id = obj.string("id"),
            source = src,
            type = when (obj.string("type")) {
                "novel_txt" -> ServerDownloadType.NovelTxt
                "novel_epub" -> ServerDownloadType.NovelEpub
                else -> ServerDownloadType.ComicZip
            },
            status = when (obj.string("status")) {
                "running" -> ServerDownloadStatus.Running
                "paused" -> ServerDownloadStatus.Paused
                "completed" -> ServerDownloadStatus.Completed
                "failed" -> ServerDownloadStatus.Failed
                "cancelled" -> ServerDownloadStatus.Cancelled
                else -> ServerDownloadStatus.Queued
            },
            progress = (obj.double("progress") ?: 0.0).toFloat().coerceIn(0f, 1f),
            title = obj.string("title"),
            createdAtEpochMillis = normalizeMillis(obj.long("createdAt") ?: 0L),
            updatedAtEpochMillis = normalizeMillis(obj.long("updatedAt") ?: 0L),
            fileSizeBytes = obj.long("fileSize")?.takeIf { it > 0 },
            error = obj.string("error").ifBlank { null },
        )
    }

    private fun source(element: JsonElement?): ContentSource? {
        return when ((element as? JsonPrimitive)?.contentOrNull?.lowercase()) {
            "jm" -> ContentSource.Jm
            "bika" -> ContentSource.Bika
            "copy" -> ContentSource.Copy
            else -> null
        }
    }

    private fun normalizeMillis(value: Long): Long {
        return if (value in 1 until 1_000_000_000_000L) value * 1000L else value
    }

    private fun String.snakeCase(): String {
        return replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase()
    }

    private fun JsonElement?.asObject(): JsonObject? = this as? JsonObject

    private fun JsonElement?.asString(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun JsonObject?.obj(name: String): JsonObject? = this?.get(name) as? JsonObject

    private fun JsonObject?.array(name: String): List<JsonElement> {
        return (this?.get(name) as? JsonArray)?.toList().orEmpty()
    }

    private fun JsonObject?.string(name: String): String {
        return (this?.get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()
    }

    private fun JsonObject?.int(name: String): Int? = (this?.get(name) as? JsonPrimitive)?.intOrNull

    private fun JsonObject?.long(name: String): Long? = (this?.get(name) as? JsonPrimitive)?.longOrNull

    private fun JsonObject?.double(name: String): Double? = (this?.get(name) as? JsonPrimitive)?.doubleOrNull

    private fun JsonObject?.boolean(name: String): Boolean? = (this?.get(name) as? JsonPrimitive)?.booleanOrNull

    companion object {
        const val OAUTH_CLIENT_ID = "auraapp-official"
        const val OAUTH_REDIRECT_URI = "auraapp://oauth/callback"
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }
}
