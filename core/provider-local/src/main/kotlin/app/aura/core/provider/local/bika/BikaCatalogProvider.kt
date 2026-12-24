package app.aura.core.provider.local.bika

import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ComicComment
import app.aura.core.domain.ChapterPage
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.PagedResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

class BikaCatalogProvider(
    private val apiClient: BikaApiClient = BikaApiClient(),
    private val tokenProvider: suspend () -> String? = { null },
) {
    private suspend fun requireToken(): String {
        val token = tokenProvider()
        if (token.isNullOrBlank()) {
            throw BikaAuthException("哔咔需要登录：请先在设置里登录哔咔账号")
        }
        return token
    }

    suspend fun home(): List<ComicSummary> {
        val token = requireToken()
        val randomComics = runCatching {
            apiClient.get("/comics/random", token = token).asObject()
        }.getOrNull()
        val randomItems = randomComics
            ?.pointerArray("comics")
            .orEmpty()
            .mapNotNull(::comicSummary)
        if (randomItems.isNotEmpty()) {
            return randomItems.distinctBy { it.id }.take(10)
        }

        val page = kotlin.random.Random.nextInt(1, 7)
        val sort = listOf("dd", "da", "ld", "vd").random()
        val fallback = apiClient.get(
            "/comics",
            query = listOf(
                "page" to page.toString(),
                "s" to sort,
            ),
            token = token,
        ).asObject() ?: throw BikaUpstreamException("哔咔随机推荐响应格式错误")
        return fallback.pointerArray("comics", "docs")
            .mapNotNull(::comicSummary)
            .distinctBy { it.id }
            .take(10)
    }

    suspend fun search(query: String, page: Int): PagedResult<ComicSummary> {
        val data = apiClient.post(
            "/comics/advanced-search",
            query = listOf("page" to page.toString()),
            body = buildJsonObject {
                put("sort", "dd")
                put("keyword", query)
                put("categories", JsonArray(emptyList()))
            },
            token = tokenProvider(),
        ).asObject() ?: throw BikaUpstreamException("哔咔搜索响应格式错误")
        val docs = data.pointerArray("comics", "docs")
        val items = docs.mapNotNull(::comicSummary)
        val totalPages = data.pointer("comics", "pages")?.intValue()
        return PagedResult(
            items = items,
            page = page,
            hasMore = totalPages?.let { page < it } ?: items.isNotEmpty(),
        )
    }

    suspend fun comic(id: String): ComicDetail {
        val data = apiClient.get("/comics/$id", token = tokenProvider()).asObject()
            ?: throw BikaUpstreamException("哔咔详情响应格式错误")
        val comic = (data["comic"] as? JsonObject) ?: data
        val summary = comicSummary(comic) ?: ComicSummary(
            id = id,
            source = ContentSource.Bika,
            title = comic.string("title"),
        )
        val episodeCount = comic.int("epsCount") ?: 0
        val episodeListPages = (episodeCount / 40 + 1).coerceAtLeast(1)
        val episodes = mutableListOf<JsonElement>()
        for (page in 1..episodeListPages) {
            val epsData = apiClient.get(
                "/comics/$id/eps",
                query = listOf("page" to page.toString()),
                token = tokenProvider(),
            ).asObject() ?: continue
            episodes += epsData.pointerArray("eps", "docs")
        }
        val chapters = episodes
            .sortedBy { it.int("order") ?: 0 }
            .mapNotNull { episode ->
                val order = episode.int("order") ?: return@mapNotNull null
                if (order <= 0) {
                    return@mapNotNull null
                }
                ChapterSummary(
                    id = "$id:$order",
                    title = episode.string("title"),
                    index = order,
                )
            }
        return ComicDetail(
            summary = summary,
            description = comic.string("description").ifBlank { null },
            chapters = chapters,
            isFavorite = comic.boolean("isFavourite"),
        )
    }

    suspend fun favorites(page: Int): PagedResult<ComicSummary> {
        val data = apiClient.get(
            "/users/favourite",
            query = listOf("s" to "dd", "page" to page.coerceAtLeast(1).toString()),
            token = tokenProvider(),
        ).asObject() ?: throw BikaUpstreamException("哔咔收藏响应格式错误")
        val items = data.pointerArray("comics", "docs").mapNotNull(::comicSummary)
        val totalPages = data.pointer("comics", "pages")?.intValue() ?: 1
        return PagedResult(items = items, page = page, hasMore = page < totalPages)
    }

    suspend fun toggleFavorite(id: String): Boolean {
        val token = tokenProvider()
        if (token.isNullOrBlank()) {
            throw BikaAuthException("请先登录哔咔账号")
        }
        val result = apiClient.post("/comics/$id/favourite", body = buildJsonObject {}, token = token).asObject()
        val inferred = result?.string("action")?.let { it == "favourite" } ?: true
        return runCatching {
            val data = apiClient.get("/comics/$id", token = token).asObject()
            val comic = (data?.get("comic") as? JsonObject) ?: data
            comic?.boolean("isFavourite")
        }.getOrNull() ?: inferred
    }

    suspend fun comments(id: String, page: Int): PagedResult<ComicComment> {
        val data = apiClient.get(
            "/comics/$id/comments",
            query = listOf("page" to page.coerceAtLeast(1).toString()),
            token = tokenProvider(),
        ).asObject() ?: throw BikaUpstreamException("哔咔评论响应格式错误")
        val items = data.pointerArray("comments", "docs").mapNotNull { element ->
            val obj = element.asObject() ?: return@mapNotNull null
            val user = obj["user"] as? JsonObject ?: obj["_user"] as? JsonObject ?: JsonObject(emptyMap())
            val idValue = obj.string("_id").ifBlank { obj.string("id") }
            if (idValue.isBlank()) {
                return@mapNotNull null
            }
            ComicComment(
                id = idValue,
                author = user.string("name").ifBlank { "哔咔用户" },
                content = obj.string("content"),
                createdAt = obj.string("created_at").ifBlank { null },
                likes = obj.intValue("likesCount") ?: 0,
                replyCount = obj.intValue("commentsCount") ?: obj.intValue("totalComments") ?: 0,
            )
        }
        val total = data.pointer("comments", "total")?.intValue() ?: 0
        return PagedResult(
            items = items,
            page = page,
            hasMore = items.isNotEmpty() && (total <= 0 || page * items.size < total),
        )
    }

    suspend fun postComment(id: String, content: String, replyTo: String?) {
        val token = tokenProvider()
        if (token.isNullOrBlank()) {
            throw BikaAuthException("请先登录哔咔账号")
        }
        val body = buildJsonObject { put("content", content) }
        if (replyTo.isNullOrBlank()) {
            apiClient.post("/comics/$id/comments", body = body, token = token)
        } else {
            apiClient.post("/comments/$replyTo", body = body, token = token)
        }
    }

    suspend fun chapter(id: String): ChapterDetail {
        val comicId = id.substringBeforeLast(':', missingDelimiterValue = "")
        val orderText = id.substringAfterLast(':', missingDelimiterValue = "")
        val order = orderText.toIntOrNull()
        if (comicId.isBlank() || order == null) {
            throw IllegalArgumentException("无效的哔咔章节标识")
        }

        val pages = mutableListOf<ChapterPage>()
        var title = ""
        for (page in 1..50) {
            val data = try {
                apiClient.get(
                    "/comics/$comicId/order/$order/pages",
                    query = listOf("page" to page.toString()),
                    token = tokenProvider(),
                ).asObject()
            } catch (error: Exception) {
                if (page == 1) throw error
                break
            } ?: break

            if (title.isBlank()) {
                title = data.pointer("ep", "title")?.stringValue().orEmpty()
            }
            val docs = data.pointerArray("pages", "docs")
            docs.forEach { document ->
                val media = (document as? JsonObject)?.get("media") as? JsonObject ?: JsonObject(emptyMap())
                val imageUrl = bikaImageUrl(
                    fileServer = media.string("fileServer"),
                    path = media.string("path"),
                    kind = "else",
                )
                val name = media.string("originalName").ifBlank {
                    media.string("path").substringAfterLast('/')
                }
                if (imageUrl.isNotBlank() && name.isNotBlank()) {
                    pages += ChapterPage(
                        index = pages.size,
                        imageUrl = imageUrl,
                        scrambleId = null,
                    )
                }
            }
            val totalPages = data.pointer("pages", "pages")?.intValue() ?: 1
            if (page >= totalPages || totalPages <= 1) {
                break
            }
        }

        if (pages.isEmpty()) {
            throw BikaUpstreamException("本章图片暂时取不到（上游可能临时故障）")
        }
        return ChapterDetail(
            id = id,
            comicId = comicId,
            title = title,
            pages = pages,
        )
    }

    private fun comicSummary(element: JsonElement): ComicSummary? {
        val obj = element.asObject() ?: return null
        val id = obj.string("_id").ifBlank { obj.string("id") }
        if (id.isBlank()) {
            return null
        }
        val thumb = obj["thumb"] as? JsonObject ?: JsonObject(emptyMap())
        return ComicSummary(
            id = id,
            source = ContentSource.Bika,
            title = obj.string("title"),
            coverUrl = bikaImageUrl(thumb.string("fileServer"), thumb.string("path"), "cover"),
            author = obj.author("author").ifBlank { null },
            tags = obj.strings("tags"),
        )
    }

    private fun bikaImageUrl(fileServer: String, path: String, kind: String): String {
        var server = fileServer.trim()
        var imagePath = path.trim()
        if (server.isEmpty() || imagePath.isEmpty()) {
            return ""
        }
        if (server == "https://storage1.picacomic.com") {
            server = if (kind == "cover") "https://img.picacomic.com" else "https://s3.picacomic.com"
        } else if (server == "https://storage-b.picacomic.com") {
            server = when (kind) {
                "creator" -> "https://storage-b.picacomic.com"
                "cover" -> "https://img.picacomic.com"
                else -> "https://storage-b.diwodiwo.xyz"
            }
        }
        if (imagePath.contains("picacomic-paint.jpg") || imagePath.contains("picacomic-gift.jpg")) {
            server = "https://s3.picacomic.com/static"
        } else if (imagePath.contains("tobeimg/")) {
            imagePath = imagePath.replaceFirst("tobeimg/", "")
        } else if (imagePath.contains("tobs/")) {
            imagePath = "static/" + imagePath.replaceFirst("tobs/", "")
        } else if (!imagePath.contains('/') && !server.contains("static")) {
            imagePath = "static/$imagePath"
        }
        return "$server/$imagePath"
    }

    private fun JsonElement.asObject(): JsonObject? = this as? JsonObject

    private fun JsonElement.string(name: String): String {
        return (asObject()?.get(name) as? JsonPrimitive).stringValue().orEmpty()
    }

    private fun JsonElement?.stringValue(): String? {
        val primitive = this as? JsonPrimitive ?: return null
        return primitive.contentOrNull ?: primitive.content
    }

    private fun JsonElement.int(name: String): Int? {
        return (asObject()?.get(name) as? JsonPrimitive)?.intOrNull
    }

    private fun JsonElement?.intValue(): Int? {
        return (this as? JsonPrimitive)?.intOrNull
    }

    private fun JsonElement.pointer(vararg names: String): JsonElement? {
        var current: JsonElement? = this
        for (name in names) {
            current = (current as? JsonObject)?.get(name)
        }
        return current
    }

    private fun JsonElement.pointerArray(vararg names: String): List<JsonElement> {
        return (pointer(*names) as? JsonArray)?.toList().orEmpty()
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
            is JsonArray -> value.mapNotNull { it.stringValue() }
                .filter { it.isNotBlank() }
                .joinToString(", ")
            is JsonPrimitive -> value.contentOrNull.orEmpty()
            else -> ""
        }
    }

    private fun JsonElement.strings(name: String): List<String> {
        return (asObject()?.get(name) as? JsonArray)
            ?.mapNotNull { it.stringValue()?.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            .orEmpty()
    }
}
