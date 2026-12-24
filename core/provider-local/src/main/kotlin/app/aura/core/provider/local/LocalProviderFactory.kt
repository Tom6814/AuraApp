package app.aura.core.provider.local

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

class LocalProviderFactory {
    fun create(): ClientProviderBundle {
        return object : ClientProviderBundle {
            override val mode: ClientMode = ClientMode.Local
            override val catalog: CatalogProvider = LocalCatalogProvider()
            override val account: AccountProvider = LocalAccountProvider()
            override val library: LibraryProvider = LocalLibraryProvider()
        }
    }

    private inner class LocalCatalogProvider : CatalogProvider {
        override suspend fun capabilities(): ProviderCapabilities = ProviderCapabilities.Local

        override suspend fun search(query: String, page: Int): PagedResult<ComicSummary> {
            notImplemented("local JM/Bika search")
        }

        override suspend fun comic(id: String): ComicDetail {
            notImplemented("local comic detail")
        }

        override suspend fun chapter(id: String): ChapterDetail {
            notImplemented("local chapter")
        }
    }

    private inner class LocalAccountProvider : AccountProvider {
        override suspend fun login(credentials: Credentials): AccountSession {
            notImplemented("local direct login")
        }

        override suspend fun favorites(page: Int): PagedResult<ComicSummary> {
            notImplemented("local favorites")
        }

        override suspend fun setFavorite(id: String, favorite: Boolean) {
            notImplemented("local favorite write")
        }

        override suspend fun checkin(): CheckinResult {
            notImplemented("local check-in")
        }
    }

    private inner class LocalLibraryProvider : LibraryProvider {
        override suspend fun history(): List<ReadingHistory> = emptyList()

        override suspend fun saveHistory(entry: ReadingHistory) {
            notImplemented("local history persistence")
        }

        override suspend fun readerSettings(): ReaderSettings = ReaderSettings()

        override suspend fun saveReaderSettings(settings: ReaderSettings) {
            notImplemented("local reader settings persistence")
        }
    }

    private fun notImplemented(feature: String): Nothing {
        throw UnsupportedOperationException("$feature is not implemented yet")
    }
}
