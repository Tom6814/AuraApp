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
import app.aura.core.domain.SourceRegistry
import app.aura.core.domain.UpstreamAccountState

class LocalProviderFactory(
    private val credentialStore: LocalCredentialStore = InMemoryLocalCredentialStore(),
    val sources: SourceRegistry = builtInSources(credentialStore),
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
            val key = "home:${source.id}"
            cacheGet(key, HOME_CACHE_TTL_MILLIS)?.let(::decodeHomeSections)?.let { return it }
            val result = sources[source].home().filter { it.comics.isNotEmpty() }
            cachePut(key, encodeHomeSections(result))
            return result
        }

        override suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<ComicSummary> {
            val normalizedQuery = query.trim().lowercase()
            val key = "search:${source.id}:$normalizedQuery:${page.coerceAtLeast(1)}"
            cacheGet(key, SEARCH_CACHE_TTL_MILLIS)?.let(::decodeComicPage)?.let { return it }
            val result = sources[source].search(query, page)
            cachePut(key, encodeComicPage(result))
            return result
        }

        override suspend fun comic(source: ContentSource, id: String): ComicDetail {
            val authScope = if (credentialStore.token(source).isNullOrBlank()) "guest" else "auth"
            val key = "comic:$authScope:${source.id}:$id"
            cacheGet(key, DETAIL_CACHE_TTL_MILLIS)?.let(::decodeComicDetail)?.let { return it }
            val result = sources[source].comic(id)
            cachePut(key, encodeComicDetail(result))
            return result
        }

        override suspend fun comments(source: ContentSource, id: String, page: Int): PagedResult<ComicComment> {
            val safePage = page.coerceAtLeast(1)
            val key = "comments:${source.id}:$id:$safePage"
            cacheGet(key, COMMENT_CACHE_TTL_MILLIS)?.let(::decodeCommentPage)?.let { return it }
            val result = sources[source].comments(id, safePage)
            cachePut(key, encodeCommentPage(result))
            return result
        }

        override suspend fun chapter(source: ContentSource, id: String): ChapterDetail {
            val key = "chapter:v2:${source.id}:$id"
            cacheGet(key, CHAPTER_CACHE_TTL_MILLIS)?.let(::decodeChapterDetail)?.let { return it }
            val result = sources[source].chapter(id)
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
            val key = "novel-list:${source.id}:$safePage"
            cacheGet(key, HOME_CACHE_TTL_MILLIS)?.let(::decodeNovelPage)?.let { return it }
            val result = sources[source].novels(safePage)
            cachePut(key, encodeNovelPage(result))
            return result
        }

        override suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<NovelSummary> {
            val safePage = page.coerceAtLeast(1)
            val normalizedQuery = query.trim().lowercase()
            val key = "novel-search:${source.id}:$normalizedQuery:$safePage"
            cacheGet(key, SEARCH_CACHE_TTL_MILLIS)?.let(::decodeNovelPage)?.let { return it }
            val result = sources[source].searchNovels(query, safePage)
            cachePut(key, encodeNovelPage(result))
            return result
        }

        override suspend fun novel(source: ContentSource, id: String): NovelDetail {
            val key = "novel:${source.id}:$id"
            cacheGet(key, DETAIL_CACHE_TTL_MILLIS)?.let(::decodeNovelDetail)?.let { return it }
            val result = sources[source].novel(id)
            cachePut(key, encodeNovelDetail(result))
            return result
        }

        override suspend fun chapter(source: ContentSource, id: String, language: String): NovelChapter {
            val key = "novel-chapter:${source.id}:$id:$language"
            cacheGet(key, CHAPTER_CACHE_TTL_MILLIS)?.let(::decodeNovelChapter)?.let { return it }
            val result = sources[source].novelChapter(id, language)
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
            val info = sources[source].info
            val linked = !credentialStore.token(source).isNullOrBlank()
            return UpstreamAccountState(
                source = source,
                state = if (linked) app.aura.core.domain.UpstreamLinkState.Linked else app.aura.core.domain.UpstreamLinkState.Unlinked,
                maskedUsername = username?.let { name ->
                    if (name.length <= 2) "${name.first()}*" else "${name.first()}***${name.last()}"
                },
                accountRequired = info.accountRequired,
                canFavorite = linked && info.account,
                canComment = linked && info.writeComments,
                canCheckin = linked && info.checkin,
            )
        }

        override suspend fun bind(source: ContentSource, credentials: Credentials): UpstreamAccountState {
            val token = sources[source].signIn(credentials)
            credentialStore.saveSession(source, credentials.username, token)
            return state(source)
        }

        override suspend fun unbind(source: ContentSource) {
            credentialStore.clear(source)
        }

        override suspend fun favorites(source: ContentSource, page: Int): PagedResult<ComicSummary> {
            val safePage = page.coerceAtLeast(1)
            return sources[source].favorites(safePage)
        }

        override suspend fun setFavorite(source: ContentSource, id: String, favorite: Boolean) {
            sources[source].setFavorite(id, favorite)
            catalogCacheStore.invalidatePrefix("comic:guest:${source.id}:$id")
            catalogCacheStore.invalidatePrefix("comic:auth:${source.id}:$id")
        }

        override suspend fun postComment(source: ContentSource, id: String, content: String, replyTo: String?) {
            val normalized = content.trim()
            require(normalized.isNotEmpty()) { "评论内容不能为空" }
            sources[source].postComment(id, normalized, replyTo)
            catalogCacheStore.invalidatePrefix("comments:${source.id}:$id:")
        }

        override suspend fun checkin(source: ContentSource): CheckinResult {
            return sources[source].checkin()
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

    private companion object {
        const val HOME_CACHE_TTL_MILLIS = 15L * 60L * 1000L
        const val SEARCH_CACHE_TTL_MILLIS = 10L * 60L * 1000L
        const val DETAIL_CACHE_TTL_MILLIS = 12L * 60L * 60L * 1000L
        const val CHAPTER_CACHE_TTL_MILLIS = 24L * 60L * 60L * 1000L
        const val COMMENT_CACHE_TTL_MILLIS = 5L * 60L * 1000L
    }
}
