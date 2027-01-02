package app.aura

import android.content.Context
import android.os.Build
import app.aura.core.domain.ClientMode
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.DeviceInfo
import app.aura.core.domain.UpstreamAccountState
import app.aura.core.provider.aura.AuraApiException
import app.aura.core.provider.aura.AuraProviderFactory
import app.aura.core.provider.local.LocalProviderFactory
import app.aura.data.AndroidAuraSessionStore
import app.aura.data.AndroidCatalogCacheStore
import app.aura.data.AndroidLocalCredentialStore
import app.aura.data.AndroidLocalLibraryStore
import app.aura.data.FileHistoryOutboxStore
import app.aura.data.StateStore
import app.aura.download.ChapterDownloader
import app.aura.download.DownloadStore
import app.aura.image.downloadImage
import app.aura.host.ActionRegistry
import app.aura.host.AuraEvents
import app.aura.host.registerNativeActions
import java.util.UUID

/**
 * Everything that must keep working whatever happens to the UI: sources, accounts,
 * history, downloads. It has no reference to React, so workers can use it alone.
 */
class AuraCore(val context: Context) {
    private val launch = context.getSharedPreferences("aura_launch", Context.MODE_PRIVATE)
    private val sessions = AndroidAuraSessionStore(context)

    val events = AuraEvents()
    val state = StateStore(context.filesDir.resolve("state"))
    val library = AndroidLocalLibraryStore(context)
    val catalogCache = AndroidCatalogCacheStore(context)
    val local = LocalProviderFactory(
        credentialStore = AndroidLocalCredentialStore(context),
        catalogCacheStore = catalogCache,
        libraryStore = library,
    )
    private val localProviders = local.create()
    private val auraFactory = AuraProviderFactory(
        serverBaseUrl = AURA_SERVER,
        localDataPlaneFactory = local,
        sessionStore = sessions,
        outboxStore = FileHistoryOutboxStore(context.filesDir.resolve("history_outbox.json")),
    )
    private val auraProviders = auraFactory.create()

    val downloads = DownloadStore(context.filesDir.resolve("downloads")) { entry ->
        events.emit("download.changed", entry.toJson())
    }
    val downloader = ChapterDownloader(
        store = downloads,
        loadChapter = { providers.catalog.chapter(it.source, it.chapterId) },
        fetch = ::downloadImage,
    )

    var ageConfirmed: Boolean
        get() = launch.getBoolean("age_confirmed", false)
        set(value) = launch.edit().putBoolean("age_confirmed", value).apply()

    var mode: ClientMode?
        get() = launch.getString("selected_mode", null)?.let { name -> ClientMode.entries.find { it.name == name } }
        set(value) = launch.edit().putString("selected_mode", value?.name).apply()

    var removeWatermark: Boolean
        get() = launch.getBoolean("watermark_removal_enabled", false)
        set(value) = launch.edit().putBoolean("watermark_removal_enabled", value).apply()

    val providers: ClientProviderBundle
        get() = if (mode == ClientMode.Aura) auraProviders else localProviders

    val version: String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "dev"

    val actions = ActionRegistry().also { registerNativeActions(it, this) }

    suspend fun flushHistory(): Boolean = mode != ClientMode.Aura || auraFactory.flushHistory()

    /** PKCE verifier/state survive process death while the browser is in front. */
    fun beginOAuth(): String {
        val verifier = randomUrlSafe(48)
        val state = randomUrlSafe(24)
        launch.edit()
            .putString("oauth_verifier", verifier)
            .putString("oauth_state", state)
            .apply()
        val challenge = sha256Url(verifier)
        return "https://web2.jmco.cc/api/mcp/oauth/authorize" +
            "?response_type=code" +
            "&client_id=auraapp-official" +
            "&redirect_uri=auraapp%3A%2F%2Foauth%2Fcallback" +
            "&scope=app" +
            "&state=" + state +
            "&code_challenge=" + challenge +
            "&code_challenge_method=S256"
    }

    val hasPendingOAuth: Boolean
        get() = launch.contains("oauth_verifier")

    /**
     * Finishes the browser authorization: validates state, exchanges the code, then pulls the
     * upstream credentials the server already holds and signs the sources in locally.
     */
    suspend fun finishOAuth(uri: android.net.Uri): String {
        val verifier = launch.getString("oauth_verifier", null) ?: throw IllegalStateException("授权已过期，请重新发起登录")
        val expectedState = launch.getString("oauth_state", null)
        if (uri.getQueryParameter("state") != expectedState) throw IllegalStateException("授权状态不匹配，请重试")
        val code = uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("授权没有返回凭证")
        launch.edit().remove("oauth_verifier").remove("oauth_state").apply()
        val session = checkNotNull(auraProviders.aura).loginWithOAuthCode(code, verifier, device())
        bindServerCredentials()
        return session.user.username
    }

    /** Auto re-login of the upstream sources using the credentials the Aura server already stores. */
    suspend fun bindServerCredentials(): Int {
        val credentials = runCatching { checkNotNull(auraProviders.aura).upstreamCredentials() }.getOrNull() ?: return 0
        var bound = 0
        for ((source, credential) in credentials) {
            if (runCatching { localProviders.account.bind(source, credential) }.isSuccess) bound += 1
        }
        events.emit("accounts.changed")
        return bound
    }

    /** Signs in to Aura. JM shares the same account, so the direct connection is linked too when possible. */
    suspend fun login(credentials: Credentials): String {
        val session = checkNotNull(auraProviders.aura).login(credentials, device())
        runCatching { localProviders.account.bind(ContentSource.Jm, credentials) }
        return session.user.username
    }

    /**
     * Browsing always connects to the source directly, so the device needs the login in both modes.
     * Aura mode also binds it on the server.
     */
    suspend fun link(source: ContentSource, credentials: Credentials): UpstreamAccountState {
        val state = localProviders.account.bind(source, credentials)
        return if (mode == ClientMode.Aura && local.sources[source].info.owner == null) {
            auraProviders.account.bind(source, credentials)
        } else {
            state
        }
    }

    suspend fun unlink(source: ContentSource) {
        if (mode == ClientMode.Aura && local.sources[source].info.owner == null) auraProviders.account.unbind(source)
        localProviders.account.unbind(source)
    }

    suspend fun logout() = checkNotNull(auraProviders.aura).logout()

    /** The signed-in user, or null when a new login is needed. Being offline does not sign anyone out. */
    suspend fun auraUser(): String? {
        val stored = sessions.load() ?: return null
        return try {
            checkNotNull(auraProviders.aura).me().username
        } catch (error: AuraApiException) {
            stored.user.username.takeUnless { error.unauthorized }
        } catch (_: java.io.IOException) {
            stored.user.username
        }
    }

    private fun device(): DeviceInfo {
        val preferences = context.getSharedPreferences("aura_device", Context.MODE_PRIVATE)
        val id = preferences.getString("device_id", null)
            ?: UUID.randomUUID().toString().also { preferences.edit().putString("device_id", it).apply() }
        return DeviceInfo(deviceId = id, name = Build.MODEL ?: "Android", appVersion = version)
    }

    private companion object {
        const val AURA_SERVER = "https://web2.jmco.cc"
    }
}

private fun randomUrlSafe(bytes: Int): String {
    val data = ByteArray(bytes)
    java.security.SecureRandom().nextBytes(data)
    return android.util.Base64.encodeToString(data, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)
}

private fun sha256Url(text: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.US_ASCII))
    return android.util.Base64.encodeToString(digest, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)
}

val Context.aura: AuraCore get() = (applicationContext as AuraApplication).core
