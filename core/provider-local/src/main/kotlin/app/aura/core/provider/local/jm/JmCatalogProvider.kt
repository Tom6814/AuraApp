package app.aura.core.provider.local.jm

import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ChapterPage
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ComicComment
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.HomeSection
import app.aura.core.domain.PagedResult
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

class JmCatalogProvider(
    private val apiClient: JmApiClient = JmApiClient(),
) {
    private val scrambleIds = ConcurrentHashMap<String, Long>()
    private val settingsMutex = Mutex()
    private var settingsLoaded = false

    suspend fun home(): List<HomeSection> {
        val root = getElement("/promote", listOf("page" to "0"))
        val sectionElements = when (root) {
            is JsonArray -> root.toList()
            is JsonObject -> root.values.toList()
            else -> emptyList()
        }
        val sections = sectionElements.mapIndexedNotNull { index, element ->
            val obj = element.asObject() ?: return@mapIndexedNotNull null
            if (obj.string("type") == "library") {
                return@mapIndexedNotNull null
            }
            val comics = obj.array("content")
                .filter { item ->
                    val image = item.asObject()?.string("image").orEmpty()
                    !image.contains("/media/novels/") && !image.contains("/media/library/")
                }
                .mapNotNull(::comicSummary)
                .distinctBy { it.id }
            if (comics.isEmpty()) {
                null
            } else {
                HomeSection(
                    id = obj.string("id").ifBlank { "section-$index" },
                    title = obj.string("title").ifBlank { "推荐" },
                    comics = comics,
                )
            }
        }
        if (sections.isNotEmpty()) {
            return sections
        }

        val latest = getJson("/latest", listOf("page" to "0"))
            .listContent()
            .mapNotNull(::comicSummary)
        return if (latest.isEmpty()) {
            emptyList()
        } else {
            listOf(HomeSection(id = "latest", title = "最新上架", comics = latest))
        }
    }

    suspend fun search(query: String, page: Int): PagedResult<ComicSummary> {
        val root = getJson(
            "/search",
            listOf(
                "search_query" to query,
                "o" to "mr",
                "page" to page.toString(),
            ),
        )
        val items = root.listContent().mapNotNull(::comicSummary)
        return PagedResult(items = items, page = page, hasMore = items.isNotEmpty())
    }

    suspend fun comic(id: String, cookies: Map<String, String> = emptyMap()): ComicDetail {
        val root = getJson(
            "/album",
            listOf(
                "comicName" to "",
                "id" to id,
            ),
            cookies,
        )
        val summary = comicSummary(root) ?: ComicSummary(
            id = id,
            source = ContentSource.Jm,
            title = root.string("name"),
            coverUrl = coverUrl(id),
        )
        val chapters = root.array("series").mapIndexedNotNull { index, element ->
            val chapterId = element.string("id")
            if (chapterId.isBlank()) {
                return@mapIndexedNotNull null
            }
            val fallbackTitle = "第 ${element.int("sort") ?: (index + 1)} 话"
            ChapterSummary(
                id = chapterId,
                title = element.string("name").ifBlank { fallbackTitle },
                index = index,
            )
        }.ifEmpty {
            listOf(ChapterSummary(id = id, title = "第 1 话", index = 0))
        }
        return ComicDetail(
            summary = summary,
            description = root.string("description").replace(Regex("RGDESCTOKEN\\d*"), "").trim().ifBlank { null },
            chapters = chapters,
            isFavorite = root.boolean("is_favorite"),
        )
    }

    suspend fun favorites(page: Int, cookies: Map<String, String>): PagedResult<ComicSummary> {
        val root = getJson(
            "/favorite",
            listOf(
                "page" to page.coerceAtLeast(1).toString(),
                "folder_id" to "0",
                "o" to "mr",
            ),
            cookies,
        )
        val items = root.listContent().mapNotNull(::comicSummary)
        val pages = root.intValue("pages") ?: root.intValue("page_count") ?: 1
        return PagedResult(items = items, page = page, hasMore = page < pages)
    }

    suspend fun toggleFavorite(id: String, cookies: Map<String, String>): Boolean {
        val root = getJson(
            path = "/favorite",
            query = emptyList(),
            form = listOf("aid" to id),
            cookies = cookies,
        )
        val explicit = root.boolean("is_favorite")
        if (explicit != null) {
            return explicit
        }
        return when (root.string("type").lowercase()) {
            "add", "added", "favorite", "fav", "on", "1", "true" -> true
            "del", "delete", "removed", "remove", "unfavorite", "off", "0", "false" -> false
            else -> true
        }
    }

    suspend fun comments(id: String, page: Int): PagedResult<ComicComment> {
        val root = getJson(
            "/forum",
            listOf(
                "mode" to "manhua",
                "aid" to id,
                "page" to page.coerceAtLeast(1).toString(),
            ),
        )
        fun parseComment(element: JsonElement): ComicComment? {
            val obj = element.asObject() ?: return null
            val cid = obj.string("CID")
            if (cid.isBlank()) {
                return null
            }
            val replies = obj.array("replys").mapNotNull { child -> parseComment(child) }
            return ComicComment(
                id = cid,
                author = obj.string("nickname").ifBlank { obj.string("username") },
                content = obj.string("content"),
                createdAt = obj.string("addtime").ifBlank { null },
                likes = obj.intValue("likes") ?: 0,
                replyCount = replies.size,
                replies = replies,
            )
        }
        val items = root.array("list").mapNotNull { element -> parseComment(element) }
        val total = root.intValue("total") ?: root.intValue("total_items") ?: 0
        return PagedResult(
            items = items,
            page = page,
            hasMore = items.isNotEmpty() && (total <= 0 || page * items.size < total),
        )
    }

    suspend fun postComment(id: String, content: String, replyTo: String?, cookies: Map<String, String>) {
        val form = mutableListOf(
            "comment" to content,
            "aid" to id,
        )
        if (!replyTo.isNullOrBlank()) {
            form += "comment_id" to replyTo
        }
        getJson("/comment", emptyList(), form, cookies)
    }

    suspend fun chapter(id: String): ChapterDetail {
        ensureSettings()
        val root = getJson(
            "/chapter",
            listOf(
                "comicName" to "",
                "skip" to "",
                "id" to id,
            ),
        )
        val names = root.array("images")
            .mapNotNull { element ->
                element.asString()
                    ?.substringAfterLast('/')
                    ?.takeIf { it.isNotBlank() }
            }
        if (names.isEmpty()) {
            throw JmUpstreamException("本章图片暂时取不到（上游可能临时故障）")
        }

        val scrambleId = root.long("scramble_id") ?: fetchScrambleId(id)
        val imageDomain = JmImageHosts.first()
        val comicId = root.string("series_id")
            .takeIf { it.isNotBlank() && it != "0" }
            ?: root.string("id").ifBlank { id }
        val pages = names.mapIndexed { index, name ->
            ChapterPage(
                index = index,
                imageUrl = imageUrl(id, name, imageDomain),
                scrambleId = scrambleId,
                photoId = id,
            )
        }
        return ChapterDetail(
            id = id,
            comicId = comicId,
            title = root.string("name"),
            pages = pages,
        )
    }

    private suspend fun ensureSettings() {
        if (settingsLoaded) return
        settingsMutex.withLock {
            if (settingsLoaded) return
            val loaded = runCatching {
                val root = getJson("/setting", emptyList())
                JmCrypto.updateAppVersion(root.string("jm3_version"))
                JmImageHosts.prefer(root.string("img_host"))
            }.isSuccess
            settingsLoaded = loaded
        }
    }

    /** Newer mobile chapter responses no longer carry scramble_id; JM now exposes it in this HTML template. */
    private suspend fun fetchScrambleId(photoId: String): Long {
        scrambleIds[photoId]?.let { return it }
        val resolved = runCatching {
            val html = apiClient.getRaw(
                "/chapter_view_template",
                listOf(
                    "id" to photoId,
                    "mode" to "vertical",
                    "page" to "0",
                    "app_img_shunt" to "1",
                    "express" to "off",
                    "v" to (System.currentTimeMillis() / 1000L).toString(),
                ),
                secret = JmCrypto.APP_CONTENT_SECRET,
            ).decodeToString()
            SCRAMBLE_ID_PATTERN.find(html)?.groupValues?.get(1)?.toLongOrNull()
        }.getOrNull() ?: DEFAULT_SCRAMBLE_ID
        scrambleIds[photoId] = resolved
        return resolved
    }

    private suspend fun getJson(
        path: String,
        query: List<Pair<String, String>>,
        cookies: Map<String, String> = emptyMap(),
    ): JsonObject {
        return getElement(path, query, cookies = cookies).asObject()
            ?: throw JmUpstreamException("unexpected JM response shape")
    }

    private suspend fun getJson(
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>>,
        cookies: Map<String, String>,
    ): JsonObject {
        return getElement(path, query, form, cookies).asObject()
            ?: throw JmUpstreamException("unexpected JM response shape")
    }

    private suspend fun getElement(
        path: String,
        query: List<Pair<String, String>>,
        form: List<Pair<String, String>> = emptyList(),
        cookies: Map<String, String> = emptyMap(),
    ): JsonElement {
        val bytes = if (form.isEmpty()) {
            apiClient.get(path, query, cookies)
        } else {
            apiClient.post(path, form, cookies)
        }
        return Json.parseToJsonElement(bytes.decodeToString())
    }

    private fun comicSummary(element: JsonElement): ComicSummary? {
        val obj = element.asObject() ?: return null
        val id = obj.string("id").ifBlank { obj.string("album_id") }
        if (id.isBlank()) {
            return null
        }
        return ComicSummary(
            id = id,
            source = ContentSource.Jm,
            title = obj.string("name").ifBlank { obj.string("title") },
            coverUrl = normalizeCover(obj.string("image"), id),
            author = obj.author("author").ifBlank { null },
            tags = obj.tags("tags"),
        )
    }

    private fun normalizeCover(raw: String, id: String): String {
        return when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.startsWith("/") && !raw.contains("/media/library/") -> "https://cdn-msp.jmapiproxy2.cc$raw"
            else -> coverUrl(id)
        }
    }

    private fun coverUrl(id: String): String {
        return "https://cdn-msp.jmapiproxy2.cc/media/albums/$id.jpg"
    }

    private fun imageUrl(photoId: String, imageName: String, domain: String): String {
        if (imageName.startsWith("http://") || imageName.startsWith("https://")) {
            return imageName
        }
        return "https://$domain/media/photos/$photoId/$imageName"
    }

    private fun JsonElement.listContent(): List<JsonElement> {
        return array("content").ifEmpty { array("list") }
    }

    private fun JsonElement.array(name: String): List<JsonElement> {
        val value = asObject()?.get(name) as? JsonArray ?: return emptyList()
        return value.toList()
    }

    private fun JsonElement.string(name: String): String {
        return (asObject()?.get(name) as? JsonPrimitive).asString().orEmpty()
    }

    private fun JsonElement.int(name: String): Int? {
        return (asObject()?.get(name) as? JsonPrimitive)?.intOrNull
    }

    private fun JsonElement.long(name: String): Long? {
        return (asObject()?.get(name) as? JsonPrimitive)?.longOrNull
    }

    private fun JsonElement.boolean(name: String): Boolean? {
        val primitive = (asObject()?.get(name)) as? JsonPrimitive ?: return null
        return primitive.contentOrNull?.let { value ->
            when (value.lowercase()) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }
        }
    }

    private fun JsonElement.intValue(name: String): Int? {
        val primitive = (asObject()?.get(name)) as? JsonPrimitive ?: return null
        return primitive.intOrNull ?: primitive.contentOrNull?.toIntOrNull()
    }

    private fun JsonElement.author(name: String): String {
        return when (val value = asObject()?.get(name)) {
            is JsonArray -> value.mapNotNull { it.asString() }
                .filter { it.isNotBlank() }
                .joinToString(", ")
            is JsonPrimitive -> value.contentOrNull.orEmpty()
            else -> ""
        }
    }

    private fun JsonElement.tags(name: String): List<String> {
        return when (val value = asObject()?.get(name)) {
            is JsonArray -> value.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull
                    is JsonObject -> item["title"].asString()
                        ?: item["name"].asString()
                        ?: item["tag"].asString()
                    else -> null
                }?.trim()
            }.filter { it.isNotEmpty() }.distinct()
            is JsonPrimitive -> value.contentOrNull
                ?.replace('，', ',')
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                .orEmpty()
            else -> emptyList()
        }
    }

    private fun JsonElement?.asObject(): JsonObject? = this as? JsonObject

    private fun JsonElement?.asString(): String? {
        val primitive = this as? JsonPrimitive ?: return null
        return primitive.contentOrNull ?: primitive.content
    }

    companion object {
        private const val DEFAULT_SCRAMBLE_ID = 220_980L
        private val SCRAMBLE_ID_PATTERN = Regex("var\\s+scramble_id\\s*=\\s*(\\d+)\\s*;")
    }
}
