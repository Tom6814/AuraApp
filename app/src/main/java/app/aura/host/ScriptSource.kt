package app.aura.host

import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.SourceDriver
import app.aura.core.domain.SourceInfo
import app.aura.data.JsonCodec
import app.aura.data.json
import app.aura.data.objects
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Asks the script side to answer for a plugin source and waits for the reply. */
class ScriptCalls(private val events: AuraEvents) {
    private val waiting = ConcurrentHashMap<String, CompletableDeferred<Any?>>()

    suspend fun call(source: String, method: String, args: JSONObject): Any? {
        // Retried by callers such as downloads once the app is open again.
        if (!events.hasListeners) throw IOException("插件数据源需要打开 Aura 才能使用")
        val id = UUID.randomUUID().toString()
        val reply = CompletableDeferred<Any?>()
        waiting[id] = reply
        try {
            events.emit("source.request", json("id" to id, "source" to source, "method" to method, "args" to args))
            val result = withTimeoutOrNull(TIMEOUT_MILLIS) { reply.await() to true }
                ?: throw IOException("数据源 $source 没有及时响应")
            return result.first
        } finally {
            waiting.remove(id)
        }
    }

    fun resolve(id: String, value: Any?, error: String?) {
        val reply = waiting[id] ?: return
        if (error == null) reply.complete(value) else reply.completeExceptionally(ActionException("source_error", error))
    }

    private companion object {
        const val TIMEOUT_MILLIS = 30_000L
    }
}

/** A plugin's source. To the rest of the app it is no different from JM or 哔咔. */
class ScriptSource(override val info: SourceInfo, private val calls: ScriptCalls) : SourceDriver {
    private val source: ContentSource = info.source

    override suspend fun home() = obj("home").objects("sections").map { JsonCodec.section(it, source) }

    override suspend fun search(query: String, page: Int) =
        JsonCodec.page(obj("search", "query" to query, "page" to page)) { JsonCodec.comic(it, source) }

    override suspend fun comic(id: String) = JsonCodec.comicDetail(obj("comic", "id" to id), source)

    override suspend fun comments(id: String, page: Int) =
        JsonCodec.page(obj("comments", "id" to id, "page" to page), JsonCodec::comment)

    override suspend fun chapter(id: String) = JsonCodec.chapterDetail(obj("chapter", "id" to id))

    override suspend fun novels(page: Int) =
        JsonCodec.page(obj("novels", "page" to page)) { JsonCodec.novel(it, source) }

    override suspend fun searchNovels(query: String, page: Int) =
        JsonCodec.page(obj("searchNovels", "query" to query, "page" to page)) { JsonCodec.novel(it, source) }

    override suspend fun novel(id: String) = JsonCodec.novelDetail(obj("novel", "id" to id), source)

    override suspend fun novelChapter(id: String, language: String) =
        JsonCodec.novelChapter(obj("novelChapter", "id" to id, "language" to language))

    override suspend fun signIn(credentials: Credentials): String =
        call("signIn", "username" to credentials.username, "password" to credentials.password)?.toString()
            ?: throw ActionException("source_error", "登录没有返回凭据")

    override suspend fun favorites(page: Int) =
        JsonCodec.page(obj("favorites", "page" to page)) { JsonCodec.comic(it, source) }

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        call("setFavorite", "id" to id, "favorite" to favorite)
    }

    override suspend fun postComment(id: String, content: String, replyTo: String?) {
        call("postComment", "id" to id, "content" to content, "replyTo" to replyTo)
    }

    private suspend fun call(method: String, vararg args: Pair<String, Any?>) = calls.call(source.id, method, json(*args))

    private suspend fun obj(method: String, vararg args: Pair<String, Any?>): JSONObject =
        call(method, *args) as? JSONObject
            ?: throw ActionException("source_error", "${info.title} 的 $method 没有返回对象")
}
