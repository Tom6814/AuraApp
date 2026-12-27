package app.aura

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ChapterPage
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

object AndroidDownloadStore {
    private const val STATUS_DOWNLOADING = "downloading"
    private const val STATUS_DONE = "done"
    private const val STATUS_FAILED = "failed"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()

    private lateinit var rootDir: File

    val entries = mutableStateMapOf<String, DownloadEntry>()
    private val jobs = mutableStateMapOf<String, Boolean>()

    data class DownloadEntry(
        val key: String,
        val source: ContentSource,
        val comicId: String,
        val comicTitle: String,
        val coverUrl: String?,
        val chapterId: String,
        val chapterTitle: String,
        val chapterIndex: Int,
        val pageCount: Int,
        val doneCount: Int,
        val status: String,
        val error: String? = null,
        val updatedAtEpochMillis: Long,
    ) {
        val progress: Float
            get() = if (pageCount <= 0) 0f else doneCount.toFloat() / pageCount.toFloat()
        val downloading: Boolean get() = status == STATUS_DOWNLOADING
        val done: Boolean get() = status == STATUS_DONE
        val failed: Boolean get() = status == STATUS_FAILED
    }

    fun initialize(context: Context) {
        rootDir = context.filesDir.resolve("downloads")
        rootDir.mkdirs()
        runCatching {
            val indexFile = rootDir.resolve("index.json")
            if (!indexFile.exists()) {
                return@runCatching
            }
            val array = JSONArray(indexFile.readText())
            for (position in 0 until array.length()) {
                val obj = array.getJSONObject(position)
                val entry = DownloadEntry(
                    key = obj.getString("key"),
                    source = ContentSource.valueOf(obj.getString("source")),
                    comicId = obj.getString("comicId"),
                    comicTitle = obj.getString("comicTitle"),
                    coverUrl = obj.optString("coverUrl").ifBlank { null },
                    chapterId = obj.getString("chapterId"),
                    chapterTitle = obj.getString("chapterTitle"),
                    chapterIndex = obj.optInt("chapterIndex"),
                    pageCount = obj.optInt("pageCount"),
                    doneCount = obj.optInt("doneCount"),
                    status = obj.getString("status"),
                    error = obj.optString("error").ifBlank { null },
                    updatedAtEpochMillis = obj.optLong("updatedAt"),
                )
                val normalized = if (entry.downloading) {
                    entry.copy(status = STATUS_FAILED, error = "应用退出导致下载中断，请删除后重新下载")
                } else {
                    entry
                }
                entries[normalized.key] = normalized
            }
        }
    }

    private fun keyOf(source: ContentSource, comicId: String, chapterId: String): String {
        return "${source.name}:$comicId:$chapterId"
    }

    private fun chapterDir(source: ContentSource, comicId: String, chapterId: String): File {
        val safeComic = comicId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val safeChapter = chapterId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return rootDir.resolve("${source.name.lowercase()}/$safeComic/$safeChapter")
    }

    fun pageFile(source: ContentSource, comicId: String, chapterId: String, index: Int): File? {
        val file = chapterDir(source, comicId, chapterId).resolve("p$index.bin")
        return if (file.exists() && file.length() > 0) file else null
    }

    fun isDownloaded(source: ContentSource, comicId: String, chapterId: String): Boolean {
        return entries[keyOf(source, comicId, chapterId)]?.done == true
    }

    fun entryFor(source: ContentSource, comicId: String, chapterId: String): DownloadEntry? {
        return entries[keyOf(source, comicId, chapterId)]
    }

    fun downloadedChapterDetail(source: ContentSource, comicId: String, chapterId: String): ChapterDetail? {
        if (!isDownloaded(source, comicId, chapterId)) {
            return null
        }
        val metaFile = chapterDir(source, comicId, chapterId).resolve("meta.json")
        return runCatching {
            val obj = JSONObject(metaFile.readText())
            val pagesArray = obj.getJSONArray("pages")
            val pages = buildList {
                for (position in 0 until pagesArray.length()) {
                    val page = pagesArray.getJSONObject(position)
                    add(
                        ChapterPage(
                            index = page.getInt("index"),
                            imageUrl = page.getString("imageUrl"),
                            scrambleId = if (page.has("scrambleId")) page.getLong("scrambleId") else null,
                            photoId = page.optString("photoId").ifBlank { null },
                        ),
                    )
                }
            }
            ChapterDetail(
                id = chapterId,
                comicId = comicId,
                title = obj.optString("title"),
                pages = pages,
            )
        }.getOrNull()
    }

    fun queueJson(context: android.content.Context): String {
        val array = org.json.JSONArray()
        entries.values.forEach { e ->
            array.put(org.json.JSONObject()
                .put("comicId", e.comicId)
                .put("chapterId", e.chapterId)
                .put("title", e.comicTitle)
                .put("status", e.status)
                .put("progress", if (e.pageCount > 0) e.doneCount.toDouble() / e.pageCount else 0.0))
        }
        return array.toString()
    }

    fun enqueue(
        comic: ComicSummary,
        chapter: ChapterSummary,
        loadChapter: suspend () -> ChapterDetail,
    ) {
        val key = keyOf(comic.source, comic.id, chapter.id)
        if (jobs[key] == true || entries[key]?.done == true) {
            return
        }
        jobs[key] = true
        scope.launch {
            val base = DownloadEntry(
                key = key,
                source = comic.source,
                comicId = comic.id,
                comicTitle = comic.title,
                coverUrl = comic.coverUrl,
                chapterId = chapter.id,
                chapterTitle = chapter.title,
                chapterIndex = chapter.index,
                pageCount = 0,
                doneCount = 0,
                status = STATUS_DOWNLOADING,
                updatedAtEpochMillis = System.currentTimeMillis(),
            )
            update(base)
            try {
                val detail = loadChapter()
                if (detail.pages.isEmpty()) {
                    throw IllegalStateException("章节没有可下载的页面")
                }
                val dir = chapterDir(comic.source, comic.id, chapter.id)
                dir.mkdirs()
                writeMeta(dir, detail)
                update(base.copy(pageCount = detail.pages.size))
                val semaphore = Semaphore(3)
                var completed = 0
                detail.pages.map { page ->
                    scope.async {
                        semaphore.withPermit {
                            if (jobs[key] != true) {
                                return@withPermit
                            }
                            val target = dir.resolve("p${page.index}.bin")
                            if (!target.exists() || target.length() == 0L) {
                                downloadPage(page.imageUrl, target)
                            }
                            completed++
                            update(
                                base.copy(
                                    pageCount = detail.pages.size,
                                    doneCount = completed,
                                ),
                            )
                        }
                    }
                }.awaitAll()
                if (jobs[key] == true) {
                    update(
                        base.copy(
                            pageCount = detail.pages.size,
                            doneCount = detail.pages.size,
                            status = STATUS_DONE,
                            updatedAtEpochMillis = System.currentTimeMillis(),
                        ),
                    )
                }
            } catch (error: Exception) {
                update(
                    entries[key]?.copy(
                        status = STATUS_FAILED,
                        error = error.message ?: "下载失败",
                        updatedAtEpochMillis = System.currentTimeMillis(),
                    ) ?: base.copy(status = STATUS_FAILED, error = error.message),
                )
            } finally {
                jobs.remove(key)
            }
        }
    }

    fun delete(source: ContentSource, comicId: String, chapterId: String) {
        val key = keyOf(source, comicId, chapterId)
        jobs.remove(key)
        entries.remove(key)
        chapterDir(source, comicId, chapterId).deleteRecursively()
        persist()
    }

    private fun update(entry: DownloadEntry) {
        entries[entry.key] = entry
        persist()
    }

    private fun writeMeta(dir: File, detail: ChapterDetail) {
        val pages = JSONArray()
        detail.pages.forEach { page ->
            pages.put(
                JSONObject()
                    .put("index", page.index)
                    .put("imageUrl", page.imageUrl)
                    .put("scrambleId", page.scrambleId)
                    .put("photoId", page.photoId),
            )
        }
        val meta = JSONObject()
            .put("id", detail.id)
            .put("comicId", detail.comicId)
            .put("title", detail.title)
            .put("pages", pages)
        dir.resolve("meta.json").writeText(meta.toString())
    }

    private fun downloadPage(url: String, target: File) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", JM_USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code}")
            }
            val bytes = response.body?.bytes() ?: error("empty body")
            val tmp = target.parentFile?.resolve(target.name + ".tmp") ?: target
            tmp.writeBytes(bytes)
            tmp.renameTo(target)
        }
    }

    private fun persist() {
        runCatching {
            val array = JSONArray()
            entries.values.forEach { entry ->
                array.put(
                    JSONObject()
                        .put("key", entry.key)
                        .put("source", entry.source.name)
                        .put("comicId", entry.comicId)
                        .put("comicTitle", entry.comicTitle)
                        .put("coverUrl", entry.coverUrl)
                        .put("chapterId", entry.chapterId)
                        .put("chapterTitle", entry.chapterTitle)
                        .put("chapterIndex", entry.chapterIndex)
                        .put("pageCount", entry.pageCount)
                        .put("doneCount", entry.doneCount)
                        .put("status", entry.status)
                        .put("error", entry.error)
                        .put("updatedAt", entry.updatedAtEpochMillis),
                )
            }
            rootDir.resolve("index.json").writeText(array.toString())
        }
    }
}
