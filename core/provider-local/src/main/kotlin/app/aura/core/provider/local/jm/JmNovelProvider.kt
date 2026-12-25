package app.aura.core.provider.local.jm

import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.NovelChapter
import app.aura.core.domain.NovelDetail
import app.aura.core.domain.NovelSummary
import app.aura.core.domain.PagedResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

class JmNovelProvider(
    private val apiClient: JmApiClient = JmApiClient(),
) {
    suspend fun list(page: Int): PagedResult<NovelSummary> {
        val root = apiClient.get(
            "/novels",
            listOf("page" to page.toString(), "o" to "mr"),
        ).jsonObject()
        return pagedNovels(root, page)
    }

    suspend fun search(query: String, page: Int): PagedResult<NovelSummary> {
        val root = apiClient.get(
            "/search_novels",
            listOf("search_query" to query, "page" to page.toString(), "o" to "mr"),
        ).jsonObject()
        return pagedNovels(root, page)
    }

    suspend fun novel(id: String): NovelDetail {
        val root = apiClient.get("/novel", listOf("nid" to id)).jsonObject()
        val summary = novelSummary(root) ?: NovelSummary(
            id = id,
            source = ContentSource.Jm,
            title = root.string("name").ifBlank { root.string("title") },
            coverUrl = novelCover(id),
        )
        val chapters = root.array("series").mapIndexedNotNull { index, element ->
            val chapterId = element.string("id")
            if (chapterId.isBlank()) {
                return@mapIndexedNotNull null
            }
            ChapterSummary(
                id = chapterId,
                title = element.string("name").ifBlank { "第 ${index + 1} 章" },
                index = index,
            )
        }
        return NovelDetail(
            summary = summary.copy(
                title = summary.title.ifBlank { root.string("name") },
                author = summary.author ?: root.author("author").ifBlank { null },
                coverUrl = summary.coverUrl ?: novelCover(id),
            ),
            description = root.string("description").ifBlank { null }.takeUnless { it?.startsWith("RGDESCTOKEN") == true },
            chapters = chapters,
        )
    }

    suspend fun chapter(id: String, language: String = "tw"): NovelChapter {
        val root = apiClient.get(
            "/novelchapters",
            listOf("ncid" to id, "lang" to language),
        ).jsonObject()
        return NovelChapter(
            id = root.string("id").ifBlank { id },
            novelId = root.string("nid").ifBlank { null },
            title = root.string("name").ifBlank { root.string("title") },
            content = root.string("content"),
        )
    }

    private fun pagedNovels(root: JsonObject, page: Int): PagedResult<NovelSummary> {
        val items = root.array("content").ifEmpty { root.array("list") }
            .mapNotNull(::novelSummary)
        val totalPages = root.int("pages")
        return PagedResult(
            items = items,
            page = page,
            hasMore = totalPages?.let { page < it } ?: items.isNotEmpty(),
        )
    }

    private fun novelSummary(element: JsonElement): NovelSummary? {
        val obj = element as? JsonObject ?: return null
        val id = obj.string("id").ifBlank { obj.string("novel_id") }
        if (id.isBlank()) {
            return null
        }
        val cover = obj.string("image").ifBlank { novelCover(id) }
        return NovelSummary(
            id = id,
            source = ContentSource.Jm,
            title = obj.string("name").ifBlank { obj.string("title") },
            coverUrl = cover,
            author = obj.author("author").ifBlank { null },
            category = obj.category("category").ifBlank { null },
        )
    }

    private fun novelCover(id: String): String = "https://cdn-msp.jmapiproxy1.cc/media/novels/$id.jpg"

    private fun ByteArray.jsonObject(): JsonObject = Json.parseToJsonElement(decodeToString()).asObject()
        ?: throw JmUpstreamException("JM 小说响应格式错误")

    private fun JsonElement.asObject(): JsonObject? = this as? JsonObject

    private fun JsonElement.string(name: String): String {
        val primitive = (asObject()?.get(name) as? JsonPrimitive) ?: return ""
        return primitive.contentOrNull ?: primitive.content
    }

    private fun JsonElement.int(name: String): Int? {
        return (asObject()?.get(name) as? JsonPrimitive)?.intOrNull
    }

    private fun JsonElement.array(name: String): List<JsonElement> {
        return ((asObject()?.get(name)) as? JsonArray)?.toList().orEmpty()
    }

    private fun JsonElement.author(name: String): String {
        return when (val value = asObject()?.get(name)) {
            is JsonArray -> value.mapNotNull { entry ->
                when (entry) {
                    is JsonPrimitive -> entry.contentOrNull ?: entry.content
                    is JsonObject -> entry.string("name").ifBlank { entry.string("title") }
                    else -> ""
                }
            }.filter { it.isNotBlank() }.joinToString(", ")
            is JsonPrimitive -> value.contentOrNull ?: value.content
            else -> ""
        }
    }

    private fun JsonElement.category(name: String): String {
        return when (val value = asObject()?.get(name)) {
            is JsonObject -> value.string("title").ifBlank { value.string("name") }
            is JsonPrimitive -> value.contentOrNull ?: value.content
            else -> ""
        }
    }
}
