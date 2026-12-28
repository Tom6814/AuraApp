package app.aura.data

import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ChapterPage
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ComicComment
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.HomeSection
import app.aura.core.domain.NovelChapter
import app.aura.core.domain.NovelDetail
import app.aura.core.domain.NovelSummary
import app.aura.core.domain.PagedResult
import app.aura.core.domain.ReaderSettings
import app.aura.core.domain.ReadingHistory
import app.aura.core.domain.SourceInfo
import app.aura.core.domain.UpstreamAccountState
import org.json.JSONArray
import org.json.JSONObject

/** The JSON shapes shared by the UI, plugins and AI. Kept in step with js/sdk/types.ts. */
object JsonCodec {
    fun encode(value: ComicSummary): JSONObject = json(
        "id" to value.id, "source" to value.source.id, "title" to value.title,
        "coverUrl" to value.coverUrl, "author" to value.author, "tags" to JSONArray(value.tags),
    )

    fun encode(value: HomeSection): JSONObject =
        json("id" to value.id, "title" to value.title, "comics" to array(value.comics, ::encode))

    fun encode(value: ComicDetail): JSONObject = json(
        "summary" to encode(value.summary), "description" to value.description,
        "chapters" to array(value.chapters, ::encode), "isFavorite" to value.isFavorite,
    )

    fun encode(value: ChapterSummary): JSONObject =
        json("id" to value.id, "title" to value.title, "index" to value.index)

    fun encode(value: ComicComment): JSONObject = json(
        "id" to value.id, "author" to value.author, "content" to value.content, "createdAt" to value.createdAt,
        "likes" to value.likes, "replyCount" to value.replyCount, "replies" to array(value.replies, ::encode),
    )

    fun encode(value: ChapterDetail): JSONObject = json(
        "id" to value.id, "comicId" to value.comicId, "title" to value.title, "pages" to array(value.pages, ::encode),
    )

    fun encode(value: ChapterPage): JSONObject = json(
        "index" to value.index, "imageUrl" to value.imageUrl,
        "scrambleId" to value.scrambleId, "photoId" to value.photoId,
    )

    fun encode(value: NovelSummary): JSONObject = json(
        "id" to value.id, "source" to value.source.id, "title" to value.title,
        "coverUrl" to value.coverUrl, "author" to value.author, "category" to value.category,
    )

    fun encode(value: NovelDetail): JSONObject = json(
        "summary" to encode(value.summary), "description" to value.description,
        "chapters" to array(value.chapters, ::encode),
    )

    fun encode(value: NovelChapter): JSONObject =
        json("id" to value.id, "novelId" to value.novelId, "title" to value.title, "content" to value.content)

    fun <T> encode(page: PagedResult<T>, item: (T) -> JSONObject): JSONObject =
        json("items" to array(page.items, item), "page" to page.page, "hasMore" to page.hasMore)

    fun encode(value: SourceInfo): JSONObject = json(
        "id" to value.source.id, "title" to value.title, "comics" to value.comics, "novels" to value.novels,
        "account" to value.account, "writeComments" to value.writeComments, "checkin" to value.checkin,
        "accountRequired" to value.accountRequired, "owner" to value.owner,
    )

    fun encode(value: UpstreamAccountState): JSONObject = json(
        "source" to value.source.id, "state" to value.state.name.lowercase(), "username" to value.maskedUsername,
        "accountRequired" to value.accountRequired, "canFavorite" to value.canFavorite,
        "canComment" to value.canComment, "canCheckin" to value.canCheckin, "expiredReason" to value.expiredReason,
    )

    fun encode(value: ReadingHistory): JSONObject = json(
        "source" to value.source.id, "comicId" to value.comicId, "chapterId" to value.chapterId,
        "pageIndex" to value.pageIndex, "updatedAt" to value.updatedAtEpochMillis, "comicTitle" to value.comicTitle,
        "chapterTitle" to value.chapterTitle, "chapterIndex" to value.chapterIndex, "coverUrl" to value.coverUrl,
        "progress" to value.progress.toDouble(),
    )

    fun encode(value: ReaderSettings): JSONObject = json(
        "pageMode" to value.pageMode, "volumeKeys" to value.volumeKeysEnabled, "preloadPages" to value.preloadPages,
    )

    fun history(value: JSONObject) = ReadingHistory(
        source = ContentSource.of(value.getString("source")),
        comicId = value.getString("comicId"),
        chapterId = value.text("chapterId"),
        pageIndex = value.optInt("pageIndex").coerceAtLeast(0),
        updatedAtEpochMillis = value.optLong("updatedAt").takeIf { it > 0 } ?: System.currentTimeMillis(),
        comicTitle = value.text("comicTitle"),
        chapterTitle = value.text("chapterTitle"),
        chapterIndex = value.optInt("chapterIndex").coerceAtLeast(0),
        coverUrl = value.text("coverUrl"),
        progress = value.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f),
    )

    fun comic(value: JSONObject, source: ContentSource) = ComicSummary(
        id = value.getString("id"), source = source, title = value.optString("title"),
        coverUrl = value.text("coverUrl"), author = value.text("author"), tags = value.strings("tags"),
    )

    fun chapter(value: JSONObject, position: Int = 0) = ChapterSummary(
        id = value.getString("id"), title = value.optString("title"), index = value.optInt("index", position),
    )

    fun section(value: JSONObject, source: ContentSource) = HomeSection(
        id = value.getString("id"), title = value.optString("title"),
        comics = value.objects("comics").map { comic(it, source) },
    )

    fun comicDetail(value: JSONObject, source: ContentSource) = ComicDetail(
        summary = comic(value.getJSONObject("summary"), source),
        description = value.text("description"),
        chapters = value.objects("chapters").mapIndexed { index, item -> chapter(item, index) },
        isFavorite = if (value.has("isFavorite") && !value.isNull("isFavorite")) value.getBoolean("isFavorite") else null,
    )

    fun comment(value: JSONObject): ComicComment = ComicComment(
        id = value.optString("id"), author = value.optString("author"), content = value.optString("content"),
        createdAt = value.text("createdAt"), likes = value.optInt("likes"), replyCount = value.optInt("replyCount"),
        replies = value.objects("replies").map(::comment),
    )

    fun chapterDetail(value: JSONObject) = ChapterDetail(
        id = value.getString("id"), comicId = value.optString("comicId"), title = value.optString("title"),
        pages = value.objects("pages").mapIndexed { index, page ->
            ChapterPage(
                index = page.optInt("index", index), imageUrl = page.getString("imageUrl"),
                scrambleId = if (page.has("scrambleId") && !page.isNull("scrambleId")) page.getLong("scrambleId") else null,
                photoId = page.text("photoId"),
            )
        },
    )

    fun novel(value: JSONObject, source: ContentSource) = NovelSummary(
        id = value.getString("id"), source = source, title = value.optString("title"),
        coverUrl = value.text("coverUrl"), author = value.text("author"), category = value.text("category"),
    )

    fun novelDetail(value: JSONObject, source: ContentSource) = NovelDetail(
        summary = novel(value.getJSONObject("summary"), source), description = value.text("description"),
        chapters = value.objects("chapters").mapIndexed { index, item -> chapter(item, index) },
    )

    fun novelChapter(value: JSONObject) = NovelChapter(
        id = value.getString("id"), novelId = value.text("novelId"),
        title = value.optString("title"), content = value.optString("content"),
    )

    fun <T> page(value: JSONObject, item: (JSONObject) -> T) = PagedResult(
        items = value.objects("items").map(item), page = value.optInt("page", 1), hasMore = value.optBoolean("hasMore"),
    )
}

fun json(vararg entries: Pair<String, Any?>): JSONObject =
    JSONObject().apply { entries.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) } }

fun <T> array(items: Iterable<T>, encode: (T) -> Any): JSONArray =
    JSONArray().apply { items.forEach { put(encode(it)) } }

fun JSONObject.text(name: String): String? =
    if (isNull(name)) null else optString(name).ifBlank { null }

fun JSONObject.strings(name: String): List<String> =
    optJSONArray(name)?.let { array -> List(array.length()) { array.getString(it) } }.orEmpty()

fun JSONObject.objects(name: String): List<JSONObject> =
    optJSONArray(name)?.let { array -> List(array.length()) { array.getJSONObject(it) } }.orEmpty()
