package app.aura.core.provider.local

import app.aura.core.domain.AccountProvider
import app.aura.core.domain.CatalogProvider
import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.CheckinResult
import app.aura.core.domain.ClientMode
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ComicComment
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.HomeSection
import app.aura.core.domain.LibraryProvider
import app.aura.core.domain.NovelChapter
import app.aura.core.domain.NovelDetail
import app.aura.core.domain.NovelProvider
import app.aura.core.domain.NovelSummary
import app.aura.core.domain.PagedResult
import app.aura.core.domain.ProviderCapabilities
import app.aura.core.domain.ReaderSettings
import app.aura.core.domain.ReadingHistory
import app.aura.core.domain.UpstreamAccountState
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

class LocalProviderFactory(
    private val credentialStore: LocalCredentialStore = InMemoryLocalCredentialStore(),
    private val jmApiClient: JmApiClient = JmApiClient(),
    private val jmCatalogProvider: JmCatalogProvider = JmCatalogProvider(jmApiClient),
    private val bikaApiClient: BikaApiClient = BikaApiClient(),
    private val bikaCatalogProvider: BikaCatalogProvider = BikaCatalogProvider(
        apiClient = bikaApiClient,
        tokenProvider = { credentialStore.token(ContentSource.Bika) },
    ),
    private val jmNovelProvider: JmNovelProvider = JmNovelProvider(jmApiClient),
    private val copyApiClient: CopyApiClient = CopyApiClient(),
    private val copyCatalogProvider: CopyCatalogProvider = CopyCatalogProvider(
        apiClient = copyApiClient,
        tokenProvider = { credentialStore.token(ContentSource.Copy) },
    ),
    private val catalogCacheStore: CatalogCacheStore = InMemoryCatalogCacheStore(),
    private val libraryStore: LocalLibraryStore = InMemoryLocalLibraryStore(),
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
) {
    fun create(): ClientProviderBundle {
        return object : ClientProviderBundle {
            override val mode: ClientMode = ClientMode.Local
            override val catalog: CatalogProvider = LocalCatalogProvider()
            override val novel: NovelProvider = LocalNovelProvider()
            override val account: AccountProvider = LocalAccountProvider()
            override val library: LibraryProvider = LocalLibraryProvider()
            override val aura: app.aura.core.domain.AuraControlPlane? = null
        }
    }

    private inner class LocalCatalogProvider : CatalogProvider {
        override suspend fun capabilities(): ProviderCapabilities = ProviderCapabilities.Local

        override suspend fun home(source: ContentSource): List<HomeSection> {
            val key = "home:${source.name}"
            cacheGet(key, HOME_CACHE_TTL_MILLIS)?.let(::decodeHomeSections)?.let { return it }
            val result = when (source) {
                ContentSource.Jm -> jmCatalogProvider.home()
                ContentSource.Bika -> listOf(
                    HomeSection(
                        id = "random",
                        title = "随机 10 本",
                        comics = bikaCatalogProvider.home(),
                    ),
                )
                ContentSource.Copy -> copyCatalogProvider.home()
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }.filter { it.comics.isNotEmpty() }
            cachePut(key, encodeHomeSections(result))
            return result
        }

        override suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<ComicSummary> {
            val normalizedQuery = query.trim().lowercase()
            val key = "search:${source.name}:$normalizedQuery:${page.coerceAtLeast(1)}"
            cacheGet(key, SEARCH_CACHE_TTL_MILLIS)?.let(::decodeComicPage)?.let { return it }
            val result = when (source) {
                ContentSource.Jm -> jmCatalogProvider.search(query, page)
                ContentSource.Bika -> bikaCatalogProvider.search(query, page)
                ContentSource.Copy -> copyCatalogProvider.search(query, page)
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            cachePut(key, encodeComicPage(result))
            return result
        }

        override suspend fun comic(source: ContentSource, id: String): ComicDetail {
            val authScope = if (credentialStore.token(source).isNullOrBlank()) "guest" else "auth"
            val key = "comic:$authScope:${source.name}:$id"
            cacheGet(key, DETAIL_CACHE_TTL_MILLIS)?.let(::decodeComicDetail)?.let { return it }
            val result = when (source) {
                ContentSource.Jm -> jmCatalogProvider.comic(id, jmCookies())
                ContentSource.Bika -> bikaCatalogProvider.comic(id)
                ContentSource.Copy -> copyCatalogProvider.comic(id)
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            cachePut(key, encodeComicDetail(result))
            return result
        }

        override suspend fun comments(source: ContentSource, id: String, page: Int): PagedResult<ComicComment> {
            val safePage = page.coerceAtLeast(1)
            val key = "comments:${source.name}:$id:$safePage"
            cacheGet(key, COMMENT_CACHE_TTL_MILLIS)?.let(::decodeCommentPage)?.let { return it }
            val result = when (source) {
                ContentSource.Jm -> jmCatalogProvider.comments(id, safePage)
                ContentSource.Bika -> bikaCatalogProvider.comments(id, safePage)
                ContentSource.Copy -> copyCatalogProvider.comments(id, safePage)
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            cachePut(key, encodeCommentPage(result))
            return result
        }

        override suspend fun chapter(source: ContentSource, id: String): ChapterDetail {
            val key = "chapter:${source.name}:$id"
            cacheGet(key, CHAPTER_CACHE_TTL_MILLIS)?.let(::decodeChapterDetail)?.let { return it }
            val result = when (source) {
                ContentSource.Jm -> jmCatalogProvider.chapter(id)
                ContentSource.Bika -> bikaCatalogProvider.chapter(id)
                ContentSource.Copy -> copyCatalogProvider.chapter(id)
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            cachePut(key, encodeChapterDetail(result))
            return result
        }

        private suspend fun cacheGet(key: String, ttlMillis: Long): String? {
            return runCatching { catalogCacheStore.get(key, ttlMillis, nowEpochMillis()) }.getOrNull()
        }

        private suspend fun cachePut(key: String, value: String) {
            runCatching { catalogCacheStore.put(key, value, nowEpochMillis()) }
        }
    }

    private inner class LocalNovelProvider : NovelProvider {
        override suspend fun list(source: ContentSource, page: Int): PagedResult<NovelSummary> {
            val safePage = page.coerceAtLeast(1)
            val key = "novel-list:${source.name}:$safePage"
            cacheGet(key, HOME_CACHE_TTL_MILLIS)?.let(::decodeNovelPage)?.let { return it }
            val result = when (source) {
                ContentSource.Jm -> jmNovelProvider.list(safePage)
                ContentSource.Bika -> notImplemented("Bika novels")
                ContentSource.Copy -> notImplemented("Copy novels")
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            cachePut(key, encodeNovelPage(result))
            return result
        }

        override suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<NovelSummary> {
            val safePage = page.coerceAtLeast(1)
            val normalizedQuery = query.trim().lowercase()
            val key = "novel-search:${source.name}:$normalizedQuery:$safePage"
            cacheGet(key, SEARCH_CACHE_TTL_MILLIS)?.let(::decodeNovelPage)?.let { return it }
            val result = when (source) {
                ContentSource.Jm -> jmNovelProvider.search(query, safePage)
                ContentSource.Bika -> notImplemented("Bika novels")
                ContentSource.Copy -> notImplemented("Copy novels")
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            cachePut(key, encodeNovelPage(result))
            return result
        }

        override suspend fun novel(source: ContentSource, id: String): NovelDetail {
            val key = "novel:${source.name}:$id"
            cacheGet(key, DETAIL_CACHE_TTL_MILLIS)?.let(::decodeNovelDetail)?.let { return it }
            val result = when (source) {
                ContentSource.Jm -> jmNovelProvider.novel(id)
                ContentSource.Bika -> notImplemented("Bika novels")
                ContentSource.Copy -> notImplemented("Copy novels")
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            cachePut(key, encodeNovelDetail(result))
            return result
        }

        override suspend fun chapter(source: ContentSource, id: String, language: String): NovelChapter {
            val key = "novel-chapter:${source.name}:$id:$language"
            cacheGet(key, CHAPTER_CACHE_TTL_MILLIS)?.let(::decodeNovelChapter)?.let { return it }
            val result = when (source) {
                ContentSource.Jm -> jmNovelProvider.chapter(id, language)
                ContentSource.Bika -> notImplemented("Bika novels")
                ContentSource.Copy -> notImplemented("Copy novels")
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            cachePut(key, encodeNovelChapter(result))
            return result
        }

        private suspend fun cacheGet(key: String, ttlMillis: Long): String? {
            return runCatching { catalogCacheStore.get(key, ttlMillis, nowEpochMillis()) }.getOrNull()
        }

        private suspend fun cachePut(key: String, value: String) {
            runCatching { catalogCacheStore.put(key, value, nowEpochMillis()) }
        }
    }

    private inner class LocalAccountProvider : AccountProvider {
        override suspend fun state(source: ContentSource): UpstreamAccountState {
            val username = credentialStore.username(source)
            val linked = !credentialStore.token(source).isNullOrBlank()
            return UpstreamAccountState(
                source = source,
                state = if (linked) app.aura.core.domain.UpstreamLinkState.Linked else app.aura.core.domain.UpstreamLinkState.Unlinked,
                maskedUsername = username?.let { name ->
                    if (name.length <= 2) "${name.first()}*" else "${name.first()}***${name.last()}"
                },
                accountRequired = source != ContentSource.Jm,
                canFavorite = linked,
                canComment = linked,
                canCheckin = linked,
            )
        }

        override suspend fun bind(source: ContentSource, credentials: Credentials): UpstreamAccountState {
            when (source) {
                ContentSource.Bika -> {
                    val token = bikaApiClient.signIn(credentials.username, credentials.password)
                    credentialStore.saveSession(source, credentials.username, token)
                }
                ContentSource.Jm -> {
                    val session = jmApiClient.signIn(credentials.username, credentials.password)
                    val encodedCookies = buildJsonObject {
                        session.cookies.forEach { (name, value) -> put(name, value) }
                    }.toString()
                    credentialStore.saveSession(source, credentials.username, encodedCookies)
                }
                ContentSource.Copy -> {
                    val token = copyApiClient.signIn(credentials.username, credentials.password)
                    credentialStore.saveSession(source, credentials.username, token)
                }
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源不支持账号绑定")
            }
            return state(source)
        }

        override suspend fun unbind(source: ContentSource) {
            credentialStore.clear(source)
        }

        override suspend fun favorites(source: ContentSource, page: Int): PagedResult<ComicSummary> {
            val safePage = page.coerceAtLeast(1)
            return when (source) {
                ContentSource.Jm -> jmCatalogProvider.favorites(safePage, requireJmCookies())
                ContentSource.Bika -> bikaCatalogProvider.favorites(safePage)
                ContentSource.Copy -> copyCatalogProvider.favorites(safePage)
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
        }

        override suspend fun setFavorite(source: ContentSource, id: String, favorite: Boolean) {
            when (source) {
                ContentSource.Jm -> jmCatalogProvider.toggleFavorite(id, requireJmCookies())
                ContentSource.Bika -> bikaCatalogProvider.toggleFavorite(id)
                ContentSource.Copy -> copyCatalogProvider.setFavorite(id, favorite)
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            catalogCacheStore.invalidatePrefix("comic:guest:${source.name}:$id")
            catalogCacheStore.invalidatePrefix("comic:auth:${source.name}:$id")
        }

        override suspend fun postComment(source: ContentSource, id: String, content: String, replyTo: String?) {
            val normalized = content.trim()
            require(normalized.isNotEmpty()) { "评论内容不能为空" }
            when (source) {
                ContentSource.Jm -> jmCatalogProvider.postComment(id, normalized, replyTo, requireJmCookies())
                ContentSource.Bika -> bikaCatalogProvider.postComment(id, normalized, replyTo)
                ContentSource.Copy -> notImplemented("Copy comment write")
                ContentSource.PluginExt -> throw IllegalStateException("插件数据源由应用层路由")
            }
            catalogCacheStore.invalidatePrefix("comments:${source.name}:$id:")
        }

        override suspend fun checkin(source: ContentSource): CheckinResult {
            notImplemented("local check-in")
        }
    }

    private inner class LocalLibraryProvider : LibraryProvider {
        override suspend fun history(): List<ReadingHistory> = libraryStore.history()

        override suspend fun saveHistory(entry: ReadingHistory) {
            libraryStore.saveHistory(entry)
        }

        override suspend fun readerSettings(): ReaderSettings = libraryStore.readerSettings()

        override suspend fun saveReaderSettings(settings: ReaderSettings) {
            libraryStore.saveReaderSettings(settings)
        }
    }

    private suspend fun jmCookies(): Map<String, String> {
        val token = credentialStore.token(ContentSource.Jm) ?: return emptyMap()
        val obj = runCatching { Json.parseToJsonElement(token) as? JsonObject }.getOrNull() ?: return emptyMap()
        return obj.entries.mapNotNull { (name, value) ->
            value.jsonPrimitive.contentOrNull?.let { name to it }
        }.toMap()
    }

    private suspend fun requireJmCookies(): Map<String, String> {
        val cookies = jmCookies()
        if (cookies.isEmpty()) {
            throw IllegalStateException("请先登录 JM 账号")
        }
        return cookies
    }

    private fun notImplemented(feature: String): Nothing {
        throw UnsupportedOperationException("$feature is not implemented yet")
    }

    private companion object {
        const val HOME_CACHE_TTL_MILLIS = 15L * 60L * 1000L
        const val SEARCH_CACHE_TTL_MILLIS = 10L * 60L * 1000L
        const val DETAIL_CACHE_TTL_MILLIS = 12L * 60L * 60L * 1000L
        const val CHAPTER_CACHE_TTL_MILLIS = 24L * 60L * 60L * 1000L
        const val COMMENT_CACHE_TTL_MILLIS = 5L * 60L * 1000L
    }
}
