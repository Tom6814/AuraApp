package app.aura.core.provider.local

import app.aura.core.domain.AccountProvider
import app.aura.core.domain.CatalogProvider
import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.CheckinResult
import app.aura.core.domain.ClientMode
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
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
import kotlinx.serialization.json.buildJsonObject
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
    private val copyCatalogProvider: CopyCatalogProvider = CopyCatalogProvider(copyApiClient),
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

        override suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<ComicSummary> {
            return when (source) {
                ContentSource.Jm -> jmCatalogProvider.search(query, page)
                ContentSource.Bika -> bikaCatalogProvider.search(query, page)
                ContentSource.Copy -> copyCatalogProvider.search(query, page)
            }
        }

        override suspend fun comic(source: ContentSource, id: String): ComicDetail {
            return when (source) {
                ContentSource.Jm -> jmCatalogProvider.comic(id)
                ContentSource.Bika -> bikaCatalogProvider.comic(id)
                ContentSource.Copy -> copyCatalogProvider.comic(id)
            }
        }

        override suspend fun chapter(source: ContentSource, id: String): ChapterDetail {
            return when (source) {
                ContentSource.Jm -> jmCatalogProvider.chapter(id)
                ContentSource.Bika -> bikaCatalogProvider.chapter(id)
                ContentSource.Copy -> copyCatalogProvider.chapter(id)
            }
        }
    }

    private inner class LocalNovelProvider : NovelProvider {
        override suspend fun list(source: ContentSource, page: Int): PagedResult<NovelSummary> {
            return when (source) {
                ContentSource.Jm -> jmNovelProvider.list(page)
                ContentSource.Bika -> notImplemented("Bika novels")
                ContentSource.Copy -> notImplemented("Copy novels")
            }
        }

        override suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<NovelSummary> {
            return when (source) {
                ContentSource.Jm -> jmNovelProvider.search(query, page)
                ContentSource.Bika -> notImplemented("Bika novels")
                ContentSource.Copy -> notImplemented("Copy novels")
            }
        }

        override suspend fun novel(source: ContentSource, id: String): NovelDetail {
            return when (source) {
                ContentSource.Jm -> jmNovelProvider.novel(id)
                ContentSource.Bika -> notImplemented("Bika novels")
                ContentSource.Copy -> notImplemented("Copy novels")
            }
        }

        override suspend fun chapter(source: ContentSource, id: String, language: String): NovelChapter {
            return when (source) {
                ContentSource.Jm -> jmNovelProvider.chapter(id, language)
                ContentSource.Bika -> notImplemented("Bika novels")
                ContentSource.Copy -> notImplemented("Copy novels")
            }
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
            }
            return state(source)
        }

        override suspend fun unbind(source: ContentSource) {
            credentialStore.clear(source)
        }

        override suspend fun favorites(source: ContentSource, page: Int): PagedResult<ComicSummary> {
            notImplemented("local favorites")
        }

        override suspend fun setFavorite(source: ContentSource, id: String, favorite: Boolean) {
            notImplemented("local favorite write")
        }

        override suspend fun checkin(source: ContentSource): CheckinResult {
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
