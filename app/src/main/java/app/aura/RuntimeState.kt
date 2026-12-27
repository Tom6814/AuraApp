package app.aura

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject

/**
 * 运行时状态中心：插件脚本与 AI 共享的"当前正在发生什么"真相源。
 * 阅读器/详情/下载各界面在进入与交互时写入，aura.runtime() 读出。
 * 设计红线：只暴露状态与语义化动作，不暴露 UI 内部结构。
 */
object RuntimeState {

    // ---- 阅读器运行时（进入阅读器写入，退出清空） ----
    data class ReaderSnapshot(
        val inReader: Boolean = false,
        val source: String = "",
        val comicId: String = "",
        val comicTitle: String = "",
        val chapterId: String = "",
        val chapterTitle: String = "",
        val chapterIndex: Int = -1,
        val chapterCount: Int = 0,
        val pageIndex: Int = -1,
        val pageCount: Int = 0,
        val pageMode: String = "webtoon",
    )

    val reader = mutableStateOf(ReaderSnapshot())

    fun updateReader(snapshot: ReaderSnapshot) {
        reader.value = snapshot
    }

    fun clearReader() {
        // 保留最后阅读快照但标记离开：退出阅读器后 AI/插件仍能回答"你刚才在读什么"——
        // 用户在阅读器里没法聊天，真正的活跃窗口其实就是"退出后那一阵"
        reader.value = reader.value.copy(inReader = false)
    }

    fun readerJson(): JSONObject = JSONObject().apply {
        val r = reader.value
        put("active", r.comicId.isNotBlank())
        put("inReader", r.inReader)
        if (r.comicId.isNotBlank()) {
            put("source", r.source)
            put("comicId", r.comicId)
            put("comicTitle", r.comicTitle)
            put("chapterId", r.chapterId)
            put("chapterTitle", r.chapterTitle)
            put("chapterIndex", r.chapterIndex)
            put("chapterCount", r.chapterCount)
            put("pageIndex", r.pageIndex)
            put("pageCount", r.pageCount)
            put("pageMode", r.pageMode)
        }
    }

    // ---- 详情页运行时（进入详情写入，退出清空——详情页不需要快照因为不会"接着看"） ----
    data class DetailSnapshot(
        val source: String = "",
        val comicId: String = "",
        val comicTitle: String = "",
    )

    val detail = mutableStateOf(DetailSnapshot())

    fun updateDetail(snapshot: DetailSnapshot) {
        detail.value = snapshot
    }

    fun clearDetail() {
        detail.value = DetailSnapshot()
    }

    fun detailJson(): JSONObject = JSONObject().apply {
        val d = detail.value
        put("active", d.comicId.isNotBlank())
        if (d.comicId.isNotBlank()) {
            put("source", d.source)
            put("comicId", d.comicId)
            put("comicTitle", d.comicTitle)
        }
    }

    // ---- 章节标记（持久化：用户在阅读时对当前话打的标记/笔记） ----
    data class ChapterMark(
        val pageIndex: Int,
        val note: String,
        val createdAt: Long,
    )

    private fun marksPrefs(context: Context) =
        context.applicationContext.getSharedPreferences("aura_chapter_marks", Context.MODE_PRIVATE)

    private fun marksKey(source: String, comicId: String, chapterId: String) = "$source|$comicId|$chapterId"

    fun addMark(context: Context, note: String): JSONObject {
        val r = reader.value
        require(r.comicId.isNotBlank()) { "当前没有打开的阅读器" }
        val key = marksKey(r.source, r.comicId, r.chapterId)
        val list = loadMarks(context, r.source, r.comicId, r.chapterId).toMutableList()
        val mark = ChapterMark(pageIndex = r.pageIndex.coerceAtLeast(0), note = note, createdAt = System.currentTimeMillis())
        list.add(mark)
        val array = JSONArray()
        list.forEach { m ->
            array.put(JSONObject().put("page", m.pageIndex).put("note", m.note).put("at", m.createdAt))
        }
        marksPrefs(context).edit().putString(key, array.toString()).apply()
        return JSONObject()
            .put("ok", true)
            .put("comicTitle", r.comicTitle)
            .put("chapterTitle", r.chapterTitle)
            .put("pageIndex", mark.pageIndex)
            .put("note", note)
    }

    fun loadMarks(context: Context, source: String, comicId: String, chapterId: String): List<ChapterMark> {
        val raw = marksPrefs(context).getString(marksKey(source, comicId, chapterId), null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                ChapterMark(obj.optInt("page"), obj.optString("note"), obj.optLong("at"))
            }
        }.getOrDefault(emptyList())
    }

    fun marksJson(context: Context): JSONArray {
        val r = reader.value
        if (r.comicId.isBlank()) return JSONArray()
        val array = JSONArray()
        loadMarks(context, r.source, r.comicId, r.chapterId).forEach { m ->
            array.put(JSONObject().put("page", m.pageIndex).put("note", m.note).put("at", m.createdAt))
        }
        return array
    }

    /** 完整运行时快照：aura.runtime() 的返回值。 */
    fun snapshotJson(context: Context): String {
        return JSONObject()
            .put("reader", readerJson())
            .put("detail", detailJson())
            .put("marks", marksJson(context))
            .toString()
    }
}
