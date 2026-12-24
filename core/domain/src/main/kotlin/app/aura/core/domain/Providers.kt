package app.aura.core.domain

interface CatalogProvider {
    suspend fun capabilities(): ProviderCapabilities
    suspend fun home(source: ContentSource): List<HomeSection>
    suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<ComicSummary>
    suspend fun comic(source: ContentSource, id: String): ComicDetail
    suspend fun comments(source: ContentSource, id: String, page: Int): PagedResult<ComicComment>
    suspend fun chapter(source: ContentSource, id: String): ChapterDetail
}

interface NovelProvider {
    suspend fun list(source: ContentSource, page: Int): PagedResult<NovelSummary>
    suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<NovelSummary>
    suspend fun novel(source: ContentSource, id: String): NovelDetail
    suspend fun chapter(source: ContentSource, id: String, language: String = "tw"): NovelChapter
}

/**
 * Personalized upstream operations such as favorites, comments and check-in.
 *
 * In local mode [bind] means direct JM/Bika login with credentials stored only
 * on the device. In Aura mode the first implementation is expected to use the
 * server's aggregated identity model: JM is linked through the Aura login,
 * while Bika uses the existing server-side binding and only needs explicit
 * repair when unlinked or expired.
 */
interface AccountProvider {
    suspend fun state(source: ContentSource): UpstreamAccountState
    suspend fun bind(source: ContentSource, credentials: Credentials): UpstreamAccountState
    suspend fun unbind(source: ContentSource)
    suspend fun favorites(source: ContentSource, page: Int): PagedResult<ComicSummary>
    suspend fun setFavorite(source: ContentSource, id: String, favorite: Boolean)
    suspend fun postComment(source: ContentSource, id: String, content: String, replyTo: String? = null)
    suspend fun checkin(source: ContentSource): CheckinResult
}

interface LibraryProvider {
    suspend fun history(): List<ReadingHistory>
    suspend fun saveHistory(entry: ReadingHistory)
    suspend fun readerSettings(): ReaderSettings
    suspend fun saveReaderSettings(settings: ReaderSettings)
}

interface ClientProviderBundle {
    val mode: ClientMode

    /** Shared direct-upstream data plane: catalog, details, chapters and images. */
    val catalog: CatalogProvider

    /** Shared direct-upstream novel data plane. Bika may legitimately be unsupported. */
    val novel: NovelProvider

    /** Personalized upstream operations; implementation depends on mode. */
    val account: AccountProvider

    /** Local library facade; Aura implementations may synchronize it to the server. */
    val library: LibraryProvider

    /** Official Aura control plane. Null in local mode. */
    val aura: AuraControlPlane?
}
