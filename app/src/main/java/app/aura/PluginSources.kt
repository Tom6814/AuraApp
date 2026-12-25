package app.aura

import android.content.Context
import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.CatalogProvider
import app.aura.core.domain.ComicComment
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.HomeSection
import app.aura.core.domain.PagedResult
import app.aura.core.domain.ProviderCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 脚本数据源契约（aura.sources 贡献点）：
 * 插件 manifest 声明 contributes.sources:[{id,name}] 即注册新数据源，
 * 脚本实现四个函数（第一个参数永远是 sourceKey，插件可注册多个源）：
 *   source_search(sourceKey, query, page)   → [{id,title,coverUrl,author,tags[]}]
 *   source_home(sourceKey)                  → [{id,title,comics:[同上]}]
 *   source_detail(sourceKey, id)            → {title,author,description,chapters:[{id,title}]}
 *   source_chapter(sourceKey, chapterId)    → {pages:["https://…",…]}
 * 跨进宿主的漫画/章节 id 一律加 ext:<sourceKey>: 前缀，回传脚本前剥掉。
 */
object PluginSourceIds {
    const val SLOT = "aura.sources"
    const val PREFIX = "ext:"

    fun wrap(sourceKey: String, rawId: String): String = "$PREFIX$sourceKey:$rawId"

    /** 剥前缀；不是插件源 id 返回 null。 */
    fun unwrap(id: String): Pair<String, String>? {
        if (!id.startsWith(PREFIX)) return null
        val rest = id.removePrefix(PREFIX)
        val cut = rest.indexOf(':')
        if (cut <= 0) return null
        return rest.substring(0, cut) to rest.substring(cut + 1)
    }
}

/** 当前选中的插件源 key：UI 单用户单面板，选中即写这里，路由据此分发 home/search。 */
object ActivePluginSource {
    @Volatile
    var key: String? = null
}

class PluginSourceRouter(
    private val host: AndroidPluginHost,
    private val appContext: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    data class SourceInfo(val key: String, val name: String, val pluginId: String)

    fun sources(): List<SourceInfo> {
        return AuraKernel.contributions.contributions(PluginSourceIds.SLOT).mapNotNull { contribution ->
            val name = contribution.payload["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (name.isBlank()) null else SourceInfo(contribution.id, name, contribution.pluginId)
        }
    }

    private fun pluginFor(sourceKey: String): String? =
        sources().firstOrNull { it.key == sourceKey }?.pluginId

    private suspend fun call(sourceKey: String, fn: String, arg2: String?, arg3: String?): String? {
        val pluginId = pluginFor(sourceKey) ?: return null
        val session = PluginSessionManager.sessionFor(host, appContext, pluginId) ?: return null
        return withContext(Dispatchers.Default) {
            if (arg3 != null) {
                session.callJson3(fn, sourceKey, arg2, arg3)
            } else {
                session.callJson2(fn, sourceKey, arg2)
            }
        }
    }

    suspend fun home(sourceKey: String): List<HomeSection> {
        val text = call(sourceKey, "source_home", null, null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(text)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val comics = parseComicArray(sourceKey, obj.optJSONArray("comics"))
                if (comics.isEmpty()) null else HomeSection(
                    id = obj.optString("id").ifBlank { "s$i" },
                    title = obj.optString("title"),
                    comics = comics,
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun search(sourceKey: String, query: String, page: Int): PagedResult<ComicSummary> {
        val text = call(sourceKey, "source_search", query, page.toString()) ?: return PagedResult(emptyList(), page, false)
        val items = runCatching {
            parseComicArray(sourceKey, org.json.JSONArray(text))
        }.getOrDefault(emptyList())
        return PagedResult(items = items, page = page, hasMore = items.isNotEmpty())
    }

    suspend fun comic(sourceKey: String, rawId: String): ComicDetail {
        val text = call(sourceKey, "source_detail", rawId, null)
            ?: throw IllegalStateException("插件数据源没有响应")
        val obj = org.json.JSONObject(text)
        val chaptersArr = obj.optJSONArray("chapters")
        val chapters = (0 until (chaptersArr?.length() ?: 0)).mapNotNull { i ->
            val c = chaptersArr?.optJSONObject(i) ?: return@mapNotNull null
            val rawChapter = c.optString("id")
            if (rawChapter.isBlank()) null else app.aura.core.domain.ChapterSummary(
                id = PluginSourceIds.wrap(sourceKey, rawChapter),
                title = c.optString("title").ifBlank { "第 ${i + 1} 话" },
                index = i,
            )
        }
        val summary = ComicSummary(
            id = PluginSourceIds.wrap(sourceKey, rawId),
            source = ContentSource.PluginExt,
            title = obj.optString("title"),
            coverUrl = obj.optString("coverUrl").ifBlank { null },
            author = obj.optString("author").ifBlank { null },
            tags = parseTags(obj.optJSONArray("tags")),
        )
        return ComicDetail(
            summary = summary,
            description = obj.optString("description").ifBlank { null },
            chapters = chapters.ifEmpty {
                listOf(app.aura.core.domain.ChapterSummary(PluginSourceIds.wrap(sourceKey, rawId), "第 1 话", 0))
            },
            isFavorite = false,
        )
    }

    suspend fun chapter(sourceKey: String, rawId: String): ChapterDetail {
        val text = call(sourceKey, "source_chapter", rawId, null)
            ?: throw IllegalStateException("插件数据源没有响应")
        val obj = runCatching { org.json.JSONObject(text) }.getOrNull()
        val arr = obj?.optJSONArray("pages") ?: runCatching { org.json.JSONArray(text) }.getOrNull()
            ?: throw IllegalStateException("插件数据源章节格式错误")
        val pages = (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
        return ChapterDetail(
            id = PluginSourceIds.wrap(sourceKey, rawId),
            comicId = "",
            title = obj?.optString("title").orEmpty(),
            pages = pages.mapIndexed { index, url ->
                app.aura.core.domain.ChapterPage(index = index, imageUrl = url)
            },
        )
    }

    private fun parseComicArray(sourceKey: String, arr: org.json.JSONArray?): List<ComicSummary> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val rawId = obj.optString("id")
            if (rawId.isBlank()) return@mapNotNull null
            ComicSummary(
                id = PluginSourceIds.wrap(sourceKey, rawId),
                source = ContentSource.PluginExt,
                title = obj.optString("title"),
                coverUrl = obj.optString("coverUrl").ifBlank { null },
                author = obj.optString("author").ifBlank { null },
                tags = parseTags(obj.optJSONArray("tags")),
            )
        }
    }

    private fun parseTags(arr: org.json.JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { t -> t.isNotBlank() } }
    }
}

/** 目录装饰器：PluginExt 走插件路由，其余透传内建三源。 */
class PluginAwareCatalogProvider(
    private val delegate: CatalogProvider,
    private val router: PluginSourceRouter,
) : CatalogProvider {
    override suspend fun capabilities(): ProviderCapabilities = delegate.capabilities()

    override suspend fun home(source: ContentSource): List<HomeSection> {
        if (source != ContentSource.PluginExt) return delegate.home(source)
        val key = ActivePluginSource.key ?: return emptyList()
        return router.home(key)
    }

    override suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<ComicSummary> {
        if (source != ContentSource.PluginExt) return delegate.search(source, query, page)
        val key = ActivePluginSource.key ?: return PagedResult(emptyList(), page, false)
        return router.search(key, query, page)
    }

    override suspend fun comic(source: ContentSource, id: String): ComicDetail {
        if (source != ContentSource.PluginExt) return delegate.comic(source, id)
        val (key, raw) = PluginSourceIds.unwrap(id)
            ?: throw IllegalStateException("插件数据源 id 格式错误")
        return router.comic(key, raw)
    }

    override suspend fun comments(source: ContentSource, id: String, page: Int): PagedResult<ComicComment> {
        if (source != ContentSource.PluginExt) return delegate.comments(source, id, page)
        return PagedResult(emptyList(), page, false)
    }

    override suspend fun chapter(source: ContentSource, id: String): ChapterDetail {
        if (source != ContentSource.PluginExt) return delegate.chapter(source, id)
        val (key, raw) = PluginSourceIds.unwrap(id)
            ?: throw IllegalStateException("插件数据源 id 格式错误")
        return router.chapter(key, raw)
    }
}

/** 给现有 bundle 包上插件数据源能力。 */
fun ClientProviderBundle.withPluginSources(router: PluginSourceRouter): ClientProviderBundle {
    val original = this
    return object : ClientProviderBundle {
        override val mode = original.mode
        override val catalog: CatalogProvider = PluginAwareCatalogProvider(original.catalog, router)
        override val novel = original.novel
        override val account = original.account
        override val library = original.library
        override val aura = original.aura
    }
}
