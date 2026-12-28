package app.aura.core.provider.local

import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.HomeSection
import app.aura.core.domain.SourceDriver
import app.aura.core.domain.SourceInfo
import app.aura.core.domain.SourceRegistry
import app.aura.core.provider.local.bika.BikaApiClient
import app.aura.core.provider.local.bika.BikaCatalogProvider
import app.aura.core.provider.local.copy.CopyApiClient
import app.aura.core.provider.local.copy.CopyCatalogProvider
import app.aura.core.provider.local.copy.signIn
import app.aura.core.provider.local.jm.JmApiClient
import app.aura.core.provider.local.jm.JmCatalogProvider
import app.aura.core.provider.local.jm.JmNovelProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

fun builtInSources(
    credentialStore: LocalCredentialStore,
    jmApi: JmApiClient = JmApiClient(),
    bikaApi: BikaApiClient = BikaApiClient(),
    copyApi: CopyApiClient = CopyApiClient(),
): SourceRegistry = SourceRegistry(
    listOf(
        JmSource(jmApi, credentialStore),
        BikaSource(bikaApi, credentialStore),
        CopySource(copyApi, credentialStore),
    ),
)

class JmSource(
    private val api: JmApiClient,
    private val credentials: LocalCredentialStore,
) : SourceDriver {
    private val catalog = JmCatalogProvider(api)
    private val novels = JmNovelProvider(api)

    override val info = SourceInfo(ContentSource.Jm, "JM", novels = true, account = true, writeComments = true)

    override suspend fun home() = catalog.home()
    override suspend fun search(query: String, page: Int) = catalog.search(query, page)
    override suspend fun comic(id: String) = catalog.comic(id, cookies())
    override suspend fun comments(id: String, page: Int) = catalog.comments(id, page)
    override suspend fun chapter(id: String) = catalog.chapter(id)
    override suspend fun novels(page: Int) = novels.list(page)
    override suspend fun searchNovels(query: String, page: Int) = novels.search(query, page)
    override suspend fun novel(id: String) = novels.novel(id)
    override suspend fun novelChapter(id: String, language: String) = novels.chapter(id, language)
    override suspend fun favorites(page: Int) = catalog.favorites(page, requireCookies())

    // JM only offers a toggle, so read the current state first: asking twice must not undo it.
    override suspend fun setFavorite(id: String, favorite: Boolean) {
        val cookies = requireCookies()
        if (catalog.comic(id, cookies).isFavorite != favorite) catalog.toggleFavorite(id, cookies)
    }

    override suspend fun postComment(id: String, content: String, replyTo: String?) =
        catalog.postComment(id, content, replyTo, requireCookies())

    override suspend fun signIn(credentials: Credentials): String {
        val session = api.signIn(credentials.username, credentials.password)
        return buildJsonObject { session.cookies.forEach { (name, value) -> put(name, value) } }.toString()
    }

    private suspend fun cookies(): Map<String, String> {
        val token = credentials.token(ContentSource.Jm) ?: return emptyMap()
        val obj = runCatching { Json.parseToJsonElement(token) as? JsonObject }.getOrNull() ?: return emptyMap()
        return obj.entries.mapNotNull { (name, value) -> value.jsonPrimitive.contentOrNull?.let { name to it } }.toMap()
    }

    private suspend fun requireCookies(): Map<String, String> =
        cookies().ifEmpty { throw IllegalStateException("请先登录 JM 账号") }
}

class BikaSource(
    private val api: BikaApiClient,
    credentials: LocalCredentialStore,
) : SourceDriver {
    private val catalog = BikaCatalogProvider(apiClient = api, tokenProvider = { credentials.token(ContentSource.Bika) })

    override val info = SourceInfo(ContentSource.Bika, "哔咔", account = true, writeComments = true, accountRequired = true)

    override suspend fun home() = listOf(HomeSection("random", "随机 10 本", catalog.home()))
    override suspend fun search(query: String, page: Int) = catalog.search(query, page)
    override suspend fun comic(id: String) = catalog.comic(id)
    override suspend fun comments(id: String, page: Int) = catalog.comments(id, page)
    override suspend fun chapter(id: String) = catalog.chapter(id)
    override suspend fun favorites(page: Int) = catalog.favorites(page)

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        if (catalog.comic(id).isFavorite != favorite) catalog.toggleFavorite(id)
    }

    override suspend fun postComment(id: String, content: String, replyTo: String?) =
        catalog.postComment(id, content, replyTo)

    override suspend fun signIn(credentials: Credentials) = api.signIn(credentials.username, credentials.password)
}

class CopySource(
    private val api: CopyApiClient,
    credentials: LocalCredentialStore,
) : SourceDriver {
    private val catalog = CopyCatalogProvider(apiClient = api, tokenProvider = { credentials.token(ContentSource.Copy) })

    // Browsing works signed out; the upstream comment-write endpoint is still unconfirmed.
    override val info = SourceInfo(ContentSource.Copy, "拷贝", account = true)

    override suspend fun home() = catalog.home()
    override suspend fun search(query: String, page: Int) = catalog.search(query, page)
    override suspend fun comic(id: String) = catalog.comic(id)
    override suspend fun comments(id: String, page: Int) = catalog.comments(id, page)
    override suspend fun chapter(id: String) = catalog.chapter(id)
    override suspend fun favorites(page: Int) = catalog.favorites(page)
    override suspend fun setFavorite(id: String, favorite: Boolean) = catalog.setFavorite(id, favorite)
    override suspend fun signIn(credentials: Credentials) = api.signIn(credentials.username, credentials.password)
}
