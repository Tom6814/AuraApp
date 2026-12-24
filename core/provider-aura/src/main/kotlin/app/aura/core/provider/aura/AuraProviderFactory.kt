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
) {
    init {
        require(serverBaseUrl.isNotBlank()) { "Aura server URL must not be blank" }
    }

    private val apiClient: AuraApiClient by lazy {
        AuraApiClient(serverBaseUrl, sessionStore)
    }

    fun create(): ClientProviderBundle {
        val dataPlane = localDataPlaneFactory.create()
        return object : ClientProviderBundle {
            override val mode: ClientMode = ClientMode.Aura
            override val catalog: CatalogProvider = AuraCatalogProvider(dataPlane.catalog)
            override val novel: NovelProvider = dataPlane.novel
            override val account: AccountProvider = AuraAccountProvider()
            override val library: LibraryProvider = AuraLibraryProvider()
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

    private inner class AuraAccountProvider : AccountProvider {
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

        override suspend fun favorites(source: ContentSource, page: Int): PagedResult<ComicSummary> {
            notImplemented("server-proxied upstream favorites")
        }

        override suspend fun setFavorite(source: ContentSource, id: String, favorite: Boolean) {
            notImplemented("server-proxied upstream favorite write")
        }

        override suspend fun postComment(source: ContentSource, id: String, content: String, replyTo: String?) {
            notImplemented("server-proxied upstream comment write")
        }

        override suspend fun checkin(source: ContentSource): CheckinResult {
            notImplemented("server-proxied upstream check-in")
        }
    }

    private inner class AuraLibraryProvider : LibraryProvider {
        override suspend fun history(): List<ReadingHistory> = apiClient.historySince(0)

        override suspend fun saveHistory(entry: ReadingHistory) {
            apiClient.pushHistory(
                listOf(
                    HistorySyncItem(
                        clientMutationId = "manual-${entry.source.name.lowercase()}-${entry.comicId}-${entry.updatedAtEpochMillis}",
                        source = entry.source,
                        comicId = entry.comicId,
                        chapterId = entry.chapterId,
                        pageIndex = entry.pageIndex,
                        progress = entry.progress,
                        updatedAtEpochMillis = entry.updatedAtEpochMillis,
                        comicTitle = entry.comicTitle,
                        chapterTitle = entry.chapterTitle,
                    ),
                ),
            )
        }

        override suspend fun readerSettings(): ReaderSettings = apiClient.readerSettings()

        override suspend fun saveReaderSettings(settings: ReaderSettings) {
            apiClient.saveReaderSettings(settings)
        }
    }

    private inner class NetworkAuraControlPlane : AuraControlPlane {
        override val sync: AuraSyncProvider = NetworkAuraSyncProvider()
        override val serverDownloads: ServerDownloadProvider = NetworkServerDownloadProvider()

        override suspend fun manifest(): ClientManifest = apiClient.manifest()

        override suspend fun login(credentials: Credentials, device: DeviceInfo): AuraSession {
            return apiClient.login(credentials, device)
        }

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

        override suspend fun readerSettings(): ReaderSettings = apiClient.readerSettings()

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

    private fun notImplemented(feature: String): Nothing {
        throw UnsupportedOperationException("$feature is not implemented yet; baseUrl=$serverBaseUrl")
    }
}
