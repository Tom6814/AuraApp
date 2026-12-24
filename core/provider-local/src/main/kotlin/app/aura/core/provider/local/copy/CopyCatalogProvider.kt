package app.aura.core.provider.local.copy

import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ChapterPage
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.HomeSection
import app.aura.core.domain.PagedResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

class CopyCatalogProvider(
    private val apiClient: CopyApiClient = CopyApiClient(),
) {
    suspend fun home(): List<HomeSection> {
        val root = apiClient.get("/h5/homeIndex", listOf("platform" to "1"))
        val sections = mutableListOf<HomeSection>()
        fun add(id: String, title: String, values: List<JsonElement>) {
            val comics = values.mapNotNull(::homeComicSummary).distinctBy { it.id }
            if (comics.isNotEmpty()) {
                sections += HomeSection(id = id, title = title, comics = comics)
            }
        }
        add("recommended", "推荐", root.array("recComics"))
        add("rank-day", "今日热门", root.array("rankDayComics"))
        add("hot", "热门漫画", (root["hotComics"] as? JsonArray)?.toList().orEmpty())
        add("new", "最新更新", (root["newComics"] as? JsonArray)?.toList().orEmpty())
        add("finished", "完结精选", root.array("finishComics"))
        return sections
    }

    suspend fun search(query: String, page: Int): PagedResult<ComicSummary> {
        val safePage = page.coerceAtLeast(1)
        val root = apiClient.get(
            "/search/comic",
            listOf(
                "limit" to PAGE_SIZE.toString(),
                "offset" to ((safePage - 1) * PAGE_SIZE).toString(),
                "q" to query,
                "q_type" to "",
                "platform" to "1",
            ),
        )
        val items = root.array("list").mapNotNull(::comicSummary)
        return PagedResult(items = items, page = safePage, hasMore = items.size >= PAGE_SIZE)
    }

    suspend fun comic(id: String): ComicDetail {
        val raw = apiClient.get("/comic2/$id", listOf("platform" to "1"))
        val comicObject = raw.obj("comic") ?: raw
        val groups = groups(raw["groups"] ?: comicObject["groups"])
        val chapters = mutableListOf<ChapterSummary>()
        val seen = mutableSetOf<String>()
        for ((groupName, groupPath) in groups) {
            val list = runCatching {
                apiClient.get(
                    "/comic/$id/group/$groupPath/chapters",
                    listOf("limit" to "500", "offset" to "0"),
                ).array("list")
            }.getOrDefault(emptyList())
            for (chapter in list) {
                val uuid = chapter.string("uuid")
                if (uuid.isBlank() || !seen.add(uuid)) {
                    continue
                }
                val index = chapters.size
                val plainTitle = chapter.string("name").ifBlank { "第 ${index + 1} 话" }
                val title = if (groupName.isBlank() || groupName in setOf("default", "默认", "默認")) {
                    plainTitle
                } else {
                    "$groupName · $plainTitle"
                }
                chapters += ChapterSummary(
                    id = "$id:$uuid",
                    title = title,
                    index = index,
                )
            }
        }
        if (chapters.isEmpty()) {
            throw CopyUpstreamException("拷贝漫画章节列表暂时取不到")
        }
        val summary = comicSummary(comicObject) ?: ComicSummary(
            id = id,
            source = ContentSource.Copy,
            title = comicObject.string("name"),
            coverUrl = comicObject.string("cover").ifBlank { null },
        )
        return ComicDetail(
            summary = summary,
            description = comicObject.string("brief").ifBlank { null },
            chapters = chapters,
        )
    }

    suspend fun chapter(id: String): ChapterDetail {
        val comicId = id.substringBefore(':', "")
        val uuid = id.substringAfter(':', "")
        if (comicId.isBlank() || uuid.isBlank()) {
            throw CopyUpstreamException("拷贝漫画章节 id 无效")
        }
        val raw = runCatching {
            apiClient.get("/comic/$comicId/chapter2/$uuid", listOf("platform" to "1"))
        }.getOrElse { firstError ->
            if (firstError.message?.contains("HTTP 404") == true) {
                apiClient.get("/comic/$comicId/chapter/$uuid", listOf("platform" to "1"))
            } else {
                throw firstError
            }
        }
        val chapterObject = raw.obj("chapter") ?: raw
        val contents = chapterObject.array("contents")
        val words = chapterObject.array("words")
        val rows = contents.mapIndexedNotNull { index, element ->
            val url = element.string("url")
            if (url.isBlank()) {
                null
            } else {
                Triple(index, words.getOrNull(index)?.intOrNull() ?: index, url)
            }
        }.sortedWith(compareBy<Triple<Int, Int, String>> { it.second }.thenBy { it.first })
        if (rows.isEmpty()) {
            throw CopyUpstreamException("本章图片暂时取不到")
        }
        return ChapterDetail(
            id = id,
            comicId = comicId,
            title = chapterObject.string("name"),
            pages = rows.mapIndexed { index, (_, _, url) ->
                ChapterPage(index = index, imageUrl = url)
            },
        )
    }

    private fun comicSummary(element: JsonElement): ComicSummary? {
        val obj = element.asObject() ?: return null
        val id = obj.string("path_word")
        if (id.isBlank()) {
            return null
        }
        return ComicSummary(
            id = id,
            source = ContentSource.Copy,
            title = obj.string("name"),
            coverUrl = obj.string("cover").ifBlank { null },
            author = obj.array("author").mapNotNull { it.stringOrNull("name") }.joinToString(", ").ifBlank { null },
            tags = obj.array("theme").mapNotNull { it.stringOrNull("name") }.distinct(),
        )
    }

    private fun groups(element: JsonElement?): List<Pair<String, String>> {
        return when (element) {
            is JsonArray -> element.mapNotNull { item ->
                val path = item.string("path_word")
                if (path.isBlank()) null else item.string("name") to path
            }
            is JsonObject -> element.values.mapNotNull { item ->
                val path = item.string("path_word")
                if (path.isBlank()) null else item.string("name") to path
            }
            else -> emptyList()
        }
    }

    private fun homeComicSummary(element: JsonElement): ComicSummary? {
        val obj = element.asObject() ?: return null
        return comicSummary((obj["comic"] as? JsonObject) ?: obj)
    }

    private fun JsonElement.array(name: String): List<JsonElement> {
        return when (val value = asObject()?.get(name)) {
            is JsonArray -> value.toList()
            is JsonObject -> (value["list"] as? JsonArray)?.toList().orEmpty()
            else -> emptyList()
        }
    }

    private fun JsonElement.obj(name: String): JsonObject? = asObject()?.get(name) as? JsonObject

    private fun JsonElement.string(name: String): String {
        return ((asObject()?.get(name)) as? JsonPrimitive)?.contentOrNull.orEmpty()
    }

    private fun JsonElement.stringOrNull(name: String): String? {
        return ((asObject()?.get(name)) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun JsonElement.asObject(): JsonObject? = this as? JsonObject

    private fun JsonElement.intOrNull(): Int? = (this as? JsonPrimitive)?.intOrNull

    companion object {
        private const val PAGE_SIZE = 18
    }
}
