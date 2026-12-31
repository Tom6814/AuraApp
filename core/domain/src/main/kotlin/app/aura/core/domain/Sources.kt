package app.aura.core.domain

import java.util.concurrent.ConcurrentHashMap

data class SourceInfo(
    val source: ContentSource,
    val title: String,
    val comics: Boolean = true,
    val novels: Boolean = false,
    val account: Boolean = false,
    val writeComments: Boolean = false,
    val checkin: Boolean = false,
    /** Whether browsing needs a linked account. */
    val accountRequired: Boolean = false,
    /** Plugin id for plugin sources, null for built-in ones. */
    val owner: String? = null,
)

/**
 * One content source. Drivers only implement what [info] declares; the defaults
 * report everything else as unsupported.
 */
interface SourceDriver {
    val info: SourceInfo

    suspend fun home(): List<HomeSection> = unsupported("首页")
    suspend fun search(query: String, page: Int): PagedResult<ComicSummary> = unsupported("搜索")
    suspend fun comic(id: String): ComicDetail = unsupported("漫画详情")
    suspend fun comments(id: String, page: Int): PagedResult<ComicComment> = unsupported("评论")
    suspend fun chapter(id: String): ChapterDetail = unsupported("章节")

    suspend fun novels(page: Int): PagedResult<NovelSummary> = unsupported("小说")
    suspend fun searchNovels(query: String, page: Int): PagedResult<NovelSummary> = unsupported("小说搜索")
    suspend fun novel(id: String): NovelDetail = unsupported("小说详情")
    suspend fun novelChapter(id: String, language: String): NovelChapter = unsupported("小说章节")

    /** Signs in and returns the session token to store for this source. */
    suspend fun signIn(credentials: Credentials): String = unsupported("登录")
    suspend fun favorites(page: Int): PagedResult<ComicSummary> = unsupported("收藏")
    suspend fun setFavorite(id: String, favorite: Boolean): Unit = unsupported("收藏")
    suspend fun postComment(id: String, content: String, replyTo: String?): Unit = unsupported("发表评论")
    suspend fun checkin(): CheckinResult = unsupported("签到")

    private fun unsupported(feature: String): Nothing =
        throw UnsupportedOperationException("${info.title}不支持$feature")
}

class SourceRegistry(builtIn: List<SourceDriver> = emptyList()) {
    private val drivers = ConcurrentHashMap<String, SourceDriver>()
    private val order = java.util.concurrent.CopyOnWriteArrayList<String>()

    init {
        builtIn.forEach(::register)
    }

    /** Returns a function that undoes the registration. */
    fun register(driver: SourceDriver): () -> Unit {
        val id = driver.info.source.id
        check(drivers.putIfAbsent(id, driver) == null) { "数据源 $id 已存在" }
        order.add(id)
        return {
            if (drivers.remove(id, driver)) order.remove(id)
        }
    }

    fun all(): List<SourceInfo> = order.mapNotNull { drivers[it]?.info }

    operator fun get(source: ContentSource): SourceDriver =
        drivers[source.id] ?: throw NoSuchElementException("数据源 ${source.id} 不存在或已停用")
}
