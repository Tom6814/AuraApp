package app.aura.download

import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ContentSource
import app.aura.data.JsonCodec
import app.aura.data.array
import app.aura.data.json
import app.aura.data.text
import app.aura.data.writeAtomically
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

enum class DownloadStatus { Queued, Running, Paused, Done, Failed }

data class DownloadEntry(
    val source: ContentSource,
    val comicId: String,
    val comicTitle: String,
    val coverUrl: String?,
    val chapterId: String,
    val chapterTitle: String,
    val chapterIndex: Int,
    val pageCount: Int = 0,
    val doneCount: Int = 0,
    val status: DownloadStatus = DownloadStatus.Queued,
    val error: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val key get() = keyOf(source, comicId, chapterId)

    fun toJson(): JSONObject = json(
        "key" to key, "source" to source.id, "comicId" to comicId, "comicTitle" to comicTitle, "coverUrl" to coverUrl,
        "chapterId" to chapterId, "chapterTitle" to chapterTitle, "chapterIndex" to chapterIndex,
        "pageCount" to pageCount, "doneCount" to doneCount, "status" to status.name.lowercase(),
        "error" to error, "updatedAt" to updatedAt,
    )

    companion object {
        fun keyOf(source: ContentSource, comicId: String, chapterId: String) = "${source.id}:$comicId:$chapterId"
    }
}

/** What is downloaded or waiting. Pages on disk are the truth about progress, so any run can continue. */
class DownloadStore(private val root: File, private val onChange: (DownloadEntry) -> Unit = {}) {
    private val index = root.resolve("index.json")
    private val entries = LinkedHashMap<String, DownloadEntry>()

    init {
        root.mkdirs()
        runCatching { JSONArray(index.readText()) }.getOrNull()?.let { stored ->
            for (position in 0 until stored.length()) {
                runCatching { parse(stored.getJSONObject(position)) }.getOrNull()?.let { entries[it.key] = it }
            }
        }
    }

    @Synchronized
    fun all(): List<DownloadEntry> = entries.values.sortedByDescending { it.updatedAt }

    @Synchronized
    fun find(key: String): DownloadEntry? = entries[key]

    /** Takes the oldest waiting entry and marks it running. */
    @Synchronized
    fun takeNext(): DownloadEntry? =
        entries.values.filter { it.status == DownloadStatus.Queued }.minByOrNull { it.updatedAt }
            ?.let { put(it.copy(status = DownloadStatus.Running)) }

    @Synchronized
    fun enqueue(entry: DownloadEntry) {
        val known = entries[entry.key]
        if (known == null) put(entry)
        else if (known.status == DownloadStatus.Paused || known.status == DownloadStatus.Failed) resume(known.key)
    }

    @Synchronized
    fun pause(key: String) = change(key, DownloadStatus.Queued, DownloadStatus.Running) {
        it.copy(status = DownloadStatus.Paused)
    }

    @Synchronized
    fun resume(key: String) = change(key, DownloadStatus.Paused, DownloadStatus.Failed) {
        it.copy(status = DownloadStatus.Queued, error = null)
    }

    /** Returns interrupted work to the queue, for example after the process was killed. */
    @Synchronized
    fun requeueInterrupted() {
        entries.values.filter { it.status == DownloadStatus.Running }
            .forEach { put(it.copy(status = DownloadStatus.Queued)) }
    }

    /** Applies [update] only while the entry is still running: pausing or deleting always wins. */
    @Synchronized
    fun updateRunning(key: String, update: (DownloadEntry) -> DownloadEntry): Boolean =
        change(key, DownloadStatus.Running, update = update)

    @Synchronized
    fun delete(key: String) {
        val entry = entries.remove(key) ?: return
        directory(entry.source, entry.comicId, entry.chapterId).deleteRecursively()
        persist()
        onChange(entry)
    }

    fun directory(source: ContentSource, comicId: String, chapterId: String): File =
        root.resolve("${safe(source.id)}/${safe(comicId)}/${safe(chapterId)}")

    fun pageFile(entry: DownloadEntry, page: Int): File =
        directory(entry.source, entry.comicId, entry.chapterId).resolve("p$page.bin")

    fun saveChapter(entry: DownloadEntry, chapter: ChapterDetail) {
        directory(entry.source, entry.comicId, entry.chapterId).resolve("meta.json")
            .writeAtomically(JsonCodec.encode(chapter).toString())
    }

    fun savedChapter(entry: DownloadEntry): ChapterDetail? = runCatching {
        val file = directory(entry.source, entry.comicId, entry.chapterId).resolve("meta.json")
        JsonCodec.chapterDetail(JSONObject(file.readText()))
    }.getOrNull()

    fun forgetChapter(entry: DownloadEntry) {
        directory(entry.source, entry.comicId, entry.chapterId).resolve("meta.json").delete()
    }

    private fun change(key: String, vararg from: DownloadStatus, update: (DownloadEntry) -> DownloadEntry): Boolean {
        val entry = entries[key]?.takeIf { it.status in from } ?: return false
        put(update(entry))
        return true
    }

    private fun put(entry: DownloadEntry): DownloadEntry {
        entries[entry.key] = entry
        persist()
        onChange(entry)
        return entry
    }

    private fun persist() = index.writeAtomically(array(entries.values, DownloadEntry::toJson).toString())

    private fun safe(value: String) = value.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.').ifEmpty { "_" }

    private fun parse(obj: JSONObject) = DownloadEntry(
        source = ContentSource.of(obj.getString("source")),
        comicId = obj.getString("comicId"),
        comicTitle = obj.optString("comicTitle"),
        coverUrl = obj.text("coverUrl"),
        chapterId = obj.getString("chapterId"),
        chapterTitle = obj.optString("chapterTitle"),
        chapterIndex = obj.optInt("chapterIndex"),
        pageCount = obj.optInt("pageCount"),
        doneCount = obj.optInt("doneCount"),
        // "downloading" is what versions before 0.16 wrote.
        status = when (val name = obj.getString("status")) {
            "downloading" -> DownloadStatus.Queued
            else -> DownloadStatus.entries.first { it.name.equals(name, ignoreCase = true) }
        },
        error = obj.text("error"),
        updatedAt = obj.optLong("updatedAt"),
    )
}
