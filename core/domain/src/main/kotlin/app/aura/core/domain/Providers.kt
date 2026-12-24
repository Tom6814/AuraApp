package app.aura.core.domain

interface CatalogProvider {
    suspend fun capabilities(): ProviderCapabilities
    suspend fun search(query: String, page: Int): PagedResult<ComicSummary>
    suspend fun comic(id: String): ComicDetail
    suspend fun chapter(id: String): ChapterDetail
}

interface AccountProvider {
    suspend fun login(credentials: Credentials): AccountSession
    suspend fun favorites(page: Int): PagedResult<ComicSummary>
    suspend fun setFavorite(id: String, favorite: Boolean)
    suspend fun checkin(): CheckinResult
}

interface LibraryProvider {
    suspend fun history(): List<ReadingHistory>
    suspend fun saveHistory(entry: ReadingHistory)
    suspend fun readerSettings(): ReaderSettings
    suspend fun saveReaderSettings(settings: ReaderSettings)
}

interface ClientProviderBundle {
    val mode: ClientMode
    val catalog: CatalogProvider
    val account: AccountProvider
    val library: LibraryProvider
}
