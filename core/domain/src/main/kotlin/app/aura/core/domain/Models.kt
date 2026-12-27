package app.aura.core.domain

/**
 * Identifies a content source by a stable lowercase id. Built-in and plugin sources
 * are equal: anything registered in a [SourceRegistry] can be used here.
 */
@JvmInline
value class ContentSource private constructor(val id: String) {
    override fun toString(): String = id

    companion object {
        val Jm = ContentSource("jm")
        val Bika = ContentSource("bika")
        val Copy = ContentSource("copy")

        /** Also reads the capitalised names written by versions before 0.16. */
        fun of(raw: String): ContentSource {
            val id = raw.trim().lowercase()
            require(id.isNotEmpty()) { "Source id must not be blank" }
            return ContentSource(id)
        }
    }
}

data class ComicSummary(
    val id: String,
    val source: ContentSource,
    val title: String,
    val coverUrl: String? = null,
    val author: String? = null,
    val tags: List<String> = emptyList(),
)

data class HomeSection(
    val id: String,
    val title: String,
    val comics: List<ComicSummary>,
)

data class ComicDetail(
    val summary: ComicSummary,
    val description: String? = null,
    val chapters: List<ChapterSummary> = emptyList(),
    val isFavorite: Boolean? = null,
)

data class ComicComment(
    val id: String,
    val author: String,
    val content: String,
    val createdAt: String? = null,
    val likes: Int = 0,
    val replyCount: Int = 0,
    val replies: List<ComicComment> = emptyList(),
)

data class ChapterSummary(
    val id: String,
    val title: String,
    val index: Int,
)

data class ChapterDetail(
    val id: String,
    val comicId: String,
    val title: String,
    val pages: List<ChapterPage>,
)

data class ChapterPage(
    val index: Int,
    val imageUrl: String,
    val scrambleId: Long? = null,
    val photoId: String? = null,
)

data class NovelSummary(
    val id: String,
    val source: ContentSource,
    val title: String,
    val coverUrl: String? = null,
    val author: String? = null,
    val category: String? = null,
)

data class NovelDetail(
    val summary: NovelSummary,
    val description: String? = null,
    val chapters: List<ChapterSummary> = emptyList(),
)

data class NovelChapter(
    val id: String,
    val novelId: String?,
    val title: String,
    val content: String,
)

data class PagedResult<T>(
    val items: List<T>,
    val page: Int,
    val hasMore: Boolean,
)

data class Credentials(
    val username: String,
    val password: String,
)

data class AccountSession(
    val username: String,
    val source: ContentSource,
)

data class ReadingHistory(
    val comicId: String,
    val source: ContentSource,
    val chapterId: String? = null,
    val pageIndex: Int = 0,
    val updatedAtEpochMillis: Long,
    val comicTitle: String? = null,
    val chapterTitle: String? = null,
    val chapterIndex: Int = 0,
    val coverUrl: String? = null,
    val progress: Float = 0f,
)

data class ReaderSettings(
    val brightness: Float? = null,
    val volumeKeysEnabled: Boolean = false,
    val preloadPages: Int = 3,
    /** webtoon=竖向滚动（默认）；ltr=从左到右翻页；rtl=从右到左翻页（日漫习惯）。 */
    val pageMode: String = "webtoon",
)

data class CheckinResult(
    val checkedIn: Boolean,
    val message: String? = null,
)
