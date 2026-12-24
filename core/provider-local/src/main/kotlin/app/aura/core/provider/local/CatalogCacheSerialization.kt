package app.aura.core.provider.local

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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put


fun encodeNovelPage(result: PagedResult<NovelSummary>): String {
    return buildJsonObject {
        put("page", result.page)
        put("hasMore", result.hasMore)
        put("items", JsonArray(result.items.map(::encodeNovelSummary)))
    }.toString()
}

fun decodeNovelPage(text: String): PagedResult<NovelSummary>? {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    val items = (root["items"] as? JsonArray)?.mapNotNull(::decodeNovelSummary) ?: return null
    return PagedResult(
        items = items,
        page = root.int("page") ?: 1,
        hasMore = root.bool("hasMore") ?: false,
    )
}

fun encodeNovelDetail(detail: NovelDetail): String {
    return buildJsonObject {
        put("summary", encodeNovelSummary(detail.summary))
        put("description", detail.description.orEmpty())
        put("chapters", JsonArray(detail.chapters.map(::encodeChapterSummary)))
    }.toString()
}

fun decodeNovelDetail(text: String): NovelDetail? {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    val summary = decodeNovelSummary(root["summary"] ?: return null) ?: return null
    return NovelDetail(
        summary = summary,
        description = root.string("description").ifBlank { null },
        chapters = (root["chapters"] as? JsonArray)?.mapNotNull(::decodeChapterSummary).orEmpty(),
    )
}

fun encodeNovelChapter(chapter: NovelChapter): String {
    return buildJsonObject {
        put("id", chapter.id)
        put("novelId", chapter.novelId.orEmpty())
        put("title", chapter.title)
        put("content", chapter.content)
    }.toString()
}

fun decodeNovelChapter(text: String): NovelChapter? {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    return NovelChapter(
        id = root.string("id"),
        novelId = root.string("novelId").ifBlank { null },
        title = root.string("title"),
        content = root.string("content"),
    )
}

private fun encodeNovelSummary(novel: NovelSummary): JsonObject {
    return buildJsonObject {
        put("id", novel.id)
        put("source", novel.source.name)
        put("title", novel.title)
        novel.coverUrl?.let { put("coverUrl", it) }
        novel.author?.let { put("author", it) }
        novel.category?.let { put("category", it) }
    }
}

private fun decodeNovelSummary(element: kotlinx.serialization.json.JsonElement): NovelSummary? {
    val obj = element as? JsonObject ?: return null
    val source = runCatching { ContentSource.valueOf(obj.string("source")) }.getOrNull() ?: return null
    return NovelSummary(
        id = obj.string("id"),
        source = source,
        title = obj.string("title"),
        coverUrl = obj.string("coverUrl").ifBlank { null },
        author = obj.string("author").ifBlank { null },
        category = obj.string("category").ifBlank { null },
    )
}

fun encodeHomeSections(sections: List<HomeSection>): String {
    return JsonArray(sections.map { section ->
        buildJsonObject {
            put("id", section.id)
            put("title", section.title)
            put("comics", JsonArray(section.comics.map(::encodeComicSummary)))
        }
    }).toString()
}

fun decodeHomeSections(text: String): List<HomeSection>? {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return null
    return root.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        HomeSection(
            id = obj.string("id"),
            title = obj.string("title"),
            comics = (obj["comics"] as? JsonArray)?.mapNotNull(::decodeComicSummary).orEmpty(),
        )
    }
}

fun encodeComicPage(result: PagedResult<ComicSummary>): String {
    return buildJsonObject {
        put("page", result.page)
        put("hasMore", result.hasMore)
        put("items", JsonArray(result.items.map(::encodeComicSummary)))
    }.toString()
}

fun decodeComicPage(text: String): PagedResult<ComicSummary>? {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    val items = (root["items"] as? JsonArray)?.mapNotNull(::decodeComicSummary) ?: return null
    return PagedResult(
        items = items,
        page = root.int("page") ?: 1,
        hasMore = root.bool("hasMore") ?: false,
    )
}

fun encodeComicDetail(detail: ComicDetail): String {
    return buildJsonObject {
        put("summary", encodeComicSummary(detail.summary))
        put("description", detail.description.orEmpty())
        put("chapters", JsonArray(detail.chapters.map(::encodeChapterSummary)))
        detail.isFavorite?.let { put("isFavorite", it) }
    }.toString()
}

fun decodeComicDetail(text: String): ComicDetail? {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    val summary = decodeComicSummary(root["summary"] ?: return null) ?: return null
    return ComicDetail(
        summary = summary,
        description = root.string("description").ifBlank { null },
        chapters = (root["chapters"] as? JsonArray)?.mapNotNull(::decodeChapterSummary).orEmpty(),
        isFavorite = root.bool("isFavorite"),
    )
}

private fun encodeComment(comment: ComicComment): JsonObject {
    return buildJsonObject {
        put("id", comment.id)
        put("author", comment.author)
        put("content", comment.content)
        comment.createdAt?.let { put("createdAt", it) }
        put("likes", comment.likes)
        put("replyCount", comment.replyCount)
        if (comment.replies.isNotEmpty()) {
            put("replies", JsonArray(comment.replies.map { reply -> encodeComment(reply) }))
        }
    }
}

private fun decodeComment(obj: JsonObject): ComicComment {
    val replies = (obj["replies"] as? JsonArray)?.mapNotNull { element ->
        (element as? JsonObject)?.let(::decodeComment)
    }.orEmpty()
    return ComicComment(
        id = obj.string("id"),
        author = obj.string("author"),
        content = obj.string("content"),
        createdAt = obj.string("createdAt").ifBlank { null },
        likes = obj.int("likes") ?: 0,
        replyCount = obj.int("replyCount") ?: replies.size,
        replies = replies,
    )
}

fun encodeCommentPage(result: PagedResult<ComicComment>): String {
    return buildJsonObject {
        put("page", result.page)
        put("hasMore", result.hasMore)
        put("items", JsonArray(result.items.map { comment -> encodeComment(comment) }))
    }.toString()
}

fun decodeCommentPage(text: String): PagedResult<ComicComment>? {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    val items = (root["items"] as? JsonArray)?.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        decodeComment(obj)
    } ?: return null
    return PagedResult(
        items = items,
        page = root.int("page") ?: 1,
        hasMore = root.bool("hasMore") ?: false,
    )
}

fun encodeChapterDetail(detail: ChapterDetail): String {
    return buildJsonObject {
        put("id", detail.id)
        put("comicId", detail.comicId)
        put("title", detail.title)
        put("pages", JsonArray(detail.pages.map { page ->
            buildJsonObject {
                put("index", page.index)
                put("imageUrl", page.imageUrl)
                page.scrambleId?.let { put("scrambleId", it) }
                page.photoId?.let { put("photoId", it) }
            }
        }))
    }.toString()
}

fun decodeChapterDetail(text: String): ChapterDetail? {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    val pages = (root["pages"] as? JsonArray)?.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        ChapterPage(
            index = obj.int("index") ?: return@mapNotNull null,
            imageUrl = obj.string("imageUrl"),
            scrambleId = obj.long("scrambleId"),
            photoId = obj.string("photoId").ifBlank { null },
        )
    } ?: return null
    return ChapterDetail(
        id = root.string("id"),
        comicId = root.string("comicId"),
        title = root.string("title"),
        pages = pages,
    )
}

private fun encodeComicSummary(comic: ComicSummary): JsonObject {
    return buildJsonObject {
        put("id", comic.id)
        put("source", comic.source.name)
        put("title", comic.title)
        comic.coverUrl?.let { put("coverUrl", it) }
        comic.author?.let { put("author", it) }
        put("tags", JsonArray(comic.tags.map(::JsonPrimitive)))
    }
}

private fun decodeComicSummary(element: kotlinx.serialization.json.JsonElement): ComicSummary? {
    val obj = element as? JsonObject ?: return null
    val source = runCatching { ContentSource.valueOf(obj.string("source")) }.getOrNull() ?: return null
    return ComicSummary(
        id = obj.string("id"),
        source = source,
        title = obj.string("title"),
        coverUrl = obj.string("coverUrl").ifBlank { null },
        author = obj.string("author").ifBlank { null },
        tags = (obj["tags"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
    )
}

private fun encodeChapterSummary(chapter: ChapterSummary): JsonObject {
    return buildJsonObject {
        put("id", chapter.id)
        put("title", chapter.title)
        put("index", chapter.index)
    }
}

private fun decodeChapterSummary(element: kotlinx.serialization.json.JsonElement): ChapterSummary? {
    val obj = element as? JsonObject ?: return null
    return ChapterSummary(
        id = obj.string("id"),
        title = obj.string("title"),
        index = obj.int("index") ?: 0,
    )
}

private fun JsonObject.string(name: String): String {
    return (this[name] as? JsonPrimitive)?.contentOrNull.orEmpty()
}

private fun JsonObject.int(name: String): Int? = (this[name] as? JsonPrimitive)?.intOrNull

private fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull

private fun JsonObject.bool(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull
