package app.aura.core.provider.aura

import app.aura.core.domain.AccountProvider
import app.aura.core.domain.AuraControlPlane
import app.aura.core.domain.AuraSession
import app.aura.core.domain.AuraSyncProvider
import app.aura.core.domain.AuraUser
import app.aura.core.domain.CatalogProvider
import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.CheckinResult
import app.aura.core.domain.ClientManifest
import app.aura.core.domain.ClientMode
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ComicComment
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.DeviceInfo
import app.aura.core.domain.HistorySyncItem
import app.aura.core.domain.HomeSection
import app.aura.core.domain.HistorySyncResult
import app.aura.core.domain.LibraryProvider
import app.aura.core.domain.NovelProvider
import app.aura.core.domain.PagedResult
import app.aura.core.domain.ProviderCapabilities
import app.aura.core.domain.ReaderSettings
import app.aura.core.domain.ReadingHistory
import app.aura.core.domain.ServerDownloadProvider
import app.aura.core.domain.ServerDownloadStatus
import app.aura.core.domain.ServerDownloadTask
import app.aura.core.domain.ServerDownloadType
import app.aura.core.domain.UpstreamAccountState
import app.aura.core.domain.UpstreamLinkState
import app.aura.core.provider.local.LocalProviderFactory

class AuraProviderFactory(
    private val serverBaseUrl: String,
    private val localDataPlaneFactory: LocalProviderFactory = LocalProviderFactory(),
    private val sessionStore: AuraSessionStore = InMemoryAuraSessionStore(),
    outboxStore: HistoryOutboxStore = InMemoryHistoryOutboxStore(),
) {
    init {
        require(serverBaseUrl.isNotBlank()) { "Aura server URL must not be blank" }
    }

    private val apiClient: AuraApiClient by lazy {
        AuraApiClient(serverBaseUrl, sessionStore)
    }

    private val outbox = HistoryOutbox(outboxStore) { apiClient.pushHistory(it) }

    /** Sends queued reading progress. Returns false if some is still waiting. */
    suspend fun flushHistory(): Boolean {
        val owner = apiClient.currentUsername() ?: return true
        return outbox.flush(owner)
    }

    fun create(): ClientProviderBundle {
        val dataPlane = localDataPlaneFactory.create()
        return object : ClientProviderBundle {
            override val mode: ClientMode = ClientMode.Aura
            override val catalog: CatalogProvider = AuraCatalogProvider(dataPlane.catalog)
            override val novel: NovelProvider = dataPlane.novel
            override val account: AccountProvider = AuraAccountProvider(dataPlane.account)
            override val library: LibraryProvider = AuraLibraryProvider(dataPlane.library)
            override val aura: AuraControlPlane = NetworkAuraControlPlane()
        }
    }

    /** Aura uses the same direct-upstream catalog implementation as local mode. */
    private inner class AuraCatalogProvider(
        private val delegate: CatalogProvider,
    ) : CatalogProvider {
        override suspend fun capabilities(): ProviderCapabilities = ProviderCapabilities.Aura

        override suspend fun home(source: ContentSource): List<HomeSection> {
            return delegate.home(source)
        }

        override suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<ComicSummary> {
            return delegate.search(source, query, page)
        }

        override suspend fun comic(source: ContentSource, id: String): ComicDetail {
            return delegate.comic(source, id)
        }

        override suspend fun comments(source: ContentSource, id: String, page: Int): PagedResult<ComicComment> {
            return delegate.comments(source, id, page)
        }

        override suspend fun chapter(source: ContentSource, id: String): ChapterDetail {
            return delegate.chapter(source, id)
        }
    }

    private inner class AuraAccountProvider(
        private val local: AccountProvider,
    ) : AccountProvider {
        override suspend fun state(source: ContentSource): UpstreamAccountState {
            return apiClient.upstreamAccounts().firstOrNull { it.source == source }
                ?: UpstreamAccountState(source = source, state = UpstreamLinkState.Unlinked)
        }

        override suspend fun bind(source: ContentSource, credentials: Credentials): UpstreamAccountState {
            return apiClient.bindUpstreamAccount(source, credentials)
        }

        override suspend fun unbind(source: ContentSource) {
            apiClient.deleteUpstreamAccount(source)
        }

        // 服务端暂无上游互动代理接口；直连上游数据面执行。
        // Aura 登录成功后客户端会用同一组 JM 凭据在本地直连登录，因此通常可用。
        override suspend fun favorites(source: ContentSource, page: Int): PagedResult<ComicSummary> {
            return local.favorites(source, page)
        }

        override suspend fun setFavorite(source: ContentSource, id: String, favorite: Boolean) {
            local.setFavorite(source, id, favorite)
        }

        override suspend fun postComment(source: ContentSource, id: String, content: String, replyTo: String?) {
            local.postComment(source, id, content, replyTo)
        }

        override suspend fun checkin(source: ContentSource): CheckinResult {
            return local.checkin(source)
        }
    }

    private inner class AuraLibraryProvider(
        private val local: LibraryProvider,
    ) : LibraryProvider {
        override suspend fun history(): List<ReadingHistory> {
            flushHistory()
            val localHistory = runCatching { local.history() }.getOrDefault(emptyList())
            val remote = runCatching { apiClient.historySince(0) }.getOrNull() ?: return localHistory
            val localByComic = localHistory.associateBy { "${it.source.id}:${it.comicId}" }
            remote.forEach { item ->
                val key = "${item.source.id}:${item.comicId}"
                val localItem = localByComic[key]
                if (localItem == null || item.updatedAtEpochMillis > localItem.updatedAtEpochMillis) {
                    runCatching { local.saveHistory(item) }
                }
            }
            return (localHistory + remote)
                .groupBy { "${it.source.id}:${it.comicId}" }
                .mapNotNull { (_, entries) -> entries.maxByOrNull { it.updatedAtEpochMillis } }
                .sortedByDescending { it.updatedAtEpochMillis }
        }

        override suspend fun saveHistory(entry: ReadingHistory) {
            local.saveHistory(entry)
            val owner = apiClient.currentUsername() ?: return
            outbox.add(
                owner,
                HistorySyncItem(
                    clientMutationId = "manual-${entry.source.id}-${entry.comicId}-${entry.updatedAtEpochMillis}",
                    source = entry.source,
                    comicId = entry.comicId,
                    chapterId = entry.chapterId,
                    pageIndex = entry.pageIndex,
                    progress = entry.progress,
                    updatedAtEpochMillis = entry.updatedAtEpochMillis,
                    comicTitle = entry.comicTitle,
                    chapterTitle = entry.chapterTitle,
                ),
            )
            outbox.flush(owner)
        }

        // The server keeps only the preload count, so the device copy is the complete one.
        override suspend fun readerSettings(): ReaderSettings = local.readerSettings()

        override suspend fun saveReaderSettings(settings: ReaderSettings) {
            local.saveReaderSettings(settings)
            runCatching { apiClient.saveReaderSettings(settings) }
        }
    }

    private inner class NetworkAuraControlPlane : AuraControlPlane {
        override val sync: AuraSyncProvider = NetworkAuraSyncProvider()
        override val serverDownloads: ServerDownloadProvider = NetworkServerDownloadProvider()

        override suspend fun manifest(): ClientManifest = apiClient.manifest()

        override suspend fun login(credentials: Credentials, device: DeviceInfo): AuraSession {
            return apiClient.login(credentials, device)
        }

        override suspend fun loginWithOAuthCode(code: String, verifier: String, device: DeviceInfo): AuraSession {
            return apiClient.loginWithOAuthCode(code, verifier, device)
        }

        override suspend fun upstreamCredentials(): Map<ContentSource, Credentials> = apiClient.upstreamCredentials()

        override suspend fun refresh(refreshToken: String): AuraSession {
            return apiClient.refresh(refreshToken)
        }

        override suspend fun logout() = apiClient.logout()

        override suspend fun me(): AuraUser = apiClient.me()

        override suspend fun upstreamAccounts(): List<UpstreamAccountState> = apiClient.upstreamAccounts()

        override suspend fun bindUpstreamAccount(
            source: ContentSource,
            credentials: Credentials,
        ): UpstreamAccountState = apiClient.bindUpstreamAccount(source, credentials)

        override suspend fun deleteUpstreamAccount(source: ContentSource) {
            apiClient.deleteUpstreamAccount(source)
        }
    }

    private inner class NetworkAuraSyncProvider : AuraSyncProvider {
        override suspend fun historySince(epochMillis: Long): List<ReadingHistory> {
            return apiClient.historySince(epochMillis)
        }

        override suspend fun pushHistory(items: List<HistorySyncItem>): List<HistorySyncResult> {
            return apiClient.pushHistory(items)
        }

        override suspend fun saveReaderSettings(settings: ReaderSettings) {
            apiClient.saveReaderSettings(settings)
        }
    }

    private inner class NetworkServerDownloadProvider : ServerDownloadProvider {
        override suspend fun tasks(
            status: ServerDownloadStatus?,
            type: ServerDownloadType?,
            page: Int,
        ): PagedResult<ServerDownloadTask> = apiClient.downloadTasks(status, type, page)

        override suspend fun task(id: String): ServerDownloadTask = apiClient.downloadTask(id)

        override suspend fun delete(id: String) = apiClient.deleteDownloadTask(id)
    }

}
