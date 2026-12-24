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
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.DeviceInfo
import app.aura.core.domain.HistorySyncItem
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
import app.aura.core.provider.local.LocalProviderFactory

class AuraProviderFactory(
    private val serverBaseUrl: String,
    private val localDataPlaneFactory: LocalProviderFactory = LocalProviderFactory(),
) {
    init {
        require(serverBaseUrl.isNotBlank()) { "Aura server URL must not be blank" }
    }

    fun create(): ClientProviderBundle {
        val dataPlane = localDataPlaneFactory.create()
        return object : ClientProviderBundle {
            override val mode: ClientMode = ClientMode.Aura
            override val catalog: CatalogProvider = AuraCatalogProvider(dataPlane.catalog)
            override val novel: NovelProvider = dataPlane.novel
            override val account: AccountProvider = AuraAccountProvider()
            override val library: LibraryProvider = AuraLibraryProvider()
            override val aura: AuraControlPlane = PlaceholderAuraControlPlane()
        }
    }

    /**
     * Aura uses the same direct-upstream catalog implementation as local mode.
     * Server catalog/image proxies will later be added here only as fallback.
     */
    private inner class AuraCatalogProvider(
        private val delegate: CatalogProvider,
    ) : CatalogProvider {
        override suspend fun capabilities(): ProviderCapabilities = ProviderCapabilities.Aura

        override suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<ComicSummary> {
            return delegate.search(source, query, page)
        }

        override suspend fun comic(source: ContentSource, id: String): ComicDetail {
            return delegate.comic(source, id)
        }

        override suspend fun chapter(source: ContentSource, id: String): ChapterDetail {
            return delegate.chapter(source, id)
        }
    }

    /**
     * Personalized upstream writes in Aura mode should default to server-side
     * proxying. JM rides on the Aura/JM identity; Bika uses the existing bound
     * account and only asks the user to repair it when unlinked or expired.
     */
    private inner class AuraAccountProvider : AccountProvider {
        override suspend fun state(source: ContentSource): UpstreamAccountState {
            notImplemented("Aura upstream account state")
        }

        override suspend fun bind(source: ContentSource, credentials: Credentials): UpstreamAccountState {
            notImplemented("Aura upstream account bind repair")
        }

        override suspend fun unbind(source: ContentSource) {
            notImplemented("Aura upstream account unbind")
        }

        override suspend fun favorites(source: ContentSource, page: Int): PagedResult<ComicSummary> {
            notImplemented("server-proxied upstream favorites")
        }

        override suspend fun setFavorite(source: ContentSource, id: String, favorite: Boolean) {
            notImplemented("server-proxied upstream favorite write")
        }

        override suspend fun checkin(source: ContentSource): CheckinResult {
            notImplemented("server-proxied upstream check-in")
        }
    }

    private inner class AuraLibraryProvider : LibraryProvider {
        override suspend fun history(): List<ReadingHistory> {
            notImplemented("Aura history sync")
        }

        override suspend fun saveHistory(entry: ReadingHistory) {
            notImplemented("Aura history write")
        }

        override suspend fun readerSettings(): ReaderSettings = ReaderSettings()

        override suspend fun saveReaderSettings(settings: ReaderSettings) {
            notImplemented("Aura reader settings sync")
        }
    }

    private inner class PlaceholderAuraControlPlane : AuraControlPlane {
        override val sync: AuraSyncProvider = PlaceholderAuraSyncProvider()
        override val serverDownloads: ServerDownloadProvider = PlaceholderServerDownloadProvider()

        override suspend fun manifest(): ClientManifest {
            notImplemented("Aura client manifest")
        }

        override suspend fun login(credentials: Credentials, device: DeviceInfo): AuraSession {
            notImplemented("Aura client login")
        }

        override suspend fun refresh(refreshToken: String): AuraSession {
            notImplemented("Aura token refresh")
        }

        override suspend fun logout() {
            notImplemented("Aura logout")
        }

        override suspend fun me(): AuraUser {
            notImplemented("Aura current user")
        }

        override suspend fun upstreamAccounts(): List<UpstreamAccountState> {
            notImplemented("upstream account states")
        }

        override suspend fun bindUpstreamAccount(
            source: ContentSource,
            credentials: Credentials,
        ): UpstreamAccountState {
            notImplemented("bind upstream account")
        }

        override suspend fun deleteUpstreamAccount(source: ContentSource) {
            notImplemented("delete upstream account")
        }
    }

    private inner class PlaceholderAuraSyncProvider : AuraSyncProvider {
        override suspend fun historySince(epochMillis: Long): List<ReadingHistory> {
            notImplemented("Aura history pull")
        }

        override suspend fun pushHistory(items: List<HistorySyncItem>): List<HistorySyncResult> {
            notImplemented("Aura history batch push")
        }

        override suspend fun readerSettings(): ReaderSettings {
            notImplemented("Aura synced reader settings")
        }

        override suspend fun saveReaderSettings(settings: ReaderSettings) {
            notImplemented("Aura synced reader settings write")
        }
    }

    private inner class PlaceholderServerDownloadProvider : ServerDownloadProvider {
        override suspend fun tasks(
            status: ServerDownloadStatus?,
            type: ServerDownloadType?,
            page: Int,
        ): PagedResult<ServerDownloadTask> {
            notImplemented("server download task list")
        }

        override suspend fun task(id: String): ServerDownloadTask {
            notImplemented("server download task detail")
        }

        override suspend fun delete(id: String) {
            notImplemented("server download task delete")
        }
    }

    private fun notImplemented(feature: String): Nothing {
        throw UnsupportedOperationException("$feature is not implemented yet; baseUrl=$serverBaseUrl")
    }
}
