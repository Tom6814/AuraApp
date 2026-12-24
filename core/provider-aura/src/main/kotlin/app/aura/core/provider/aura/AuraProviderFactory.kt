package app.aura.core.provider.aura

import app.aura.core.domain.AccountProvider
import app.aura.core.domain.AccountSession
import app.aura.core.domain.CatalogProvider
import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.CheckinResult
import app.aura.core.domain.ClientMode
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.Credentials
import app.aura.core.domain.LibraryProvider
import app.aura.core.domain.PagedResult
import app.aura.core.domain.ProviderCapabilities
import app.aura.core.domain.ReaderSettings
import app.aura.core.domain.ReadingHistory

class AuraProviderFactory(
    private val serverBaseUrl: String,
) {
    init {
        require(serverBaseUrl.isNotBlank()) { "Aura server URL must not be blank" }
    }

    fun create(): ClientProviderBundle {
        return object : ClientProviderBundle {
            override val mode: ClientMode = ClientMode.Aura
            override val catalog: CatalogProvider = AuraCatalogProvider()
            override val account: AccountProvider = AuraAccountProvider()
            override val library: LibraryProvider = AuraLibraryProvider()
        }
    }

    private inner class AuraCatalogProvider : CatalogProvider {
        override suspend fun capabilities(): ProviderCapabilities = ProviderCapabilities.Aura

        override suspend fun search(query: String, page: Int): PagedResult<ComicSummary> {
            notImplemented("Aura search")
        }

        override suspend fun comic(id: String): ComicDetail {
            notImplemented("Aura comic detail")
        }

        override suspend fun chapter(id: String): ChapterDetail {
            notImplemented("Aura chapter")
        }
    }

    private inner class AuraAccountProvider : AccountProvider {
        override suspend fun login(credentials: Credentials): AccountSession {
            notImplemented("Aura login")
        }

        override suspend fun favorites(page: Int): PagedResult<ComicSummary> {
            notImplemented("Aura favorites")
        }

        override suspend fun setFavorite(id: String, favorite: Boolean) {
            notImplemented("Aura favorite write")
        }

        override suspend fun checkin(): CheckinResult {
            notImplemented("Aura check-in")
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

    private fun notImplemented(feature: String): Nothing {
        throw UnsupportedOperationException("$feature is not implemented yet; baseUrl=$serverBaseUrl")
    }
}
