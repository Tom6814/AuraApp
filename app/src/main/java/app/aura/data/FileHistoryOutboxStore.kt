package app.aura.data

import app.aura.core.domain.HistorySyncItem
import app.aura.core.provider.aura.HistoryOutboxStore
import app.aura.core.provider.aura.PendingHistory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

class FileHistoryOutboxStore(private val file: File) : HistoryOutboxStore {
    override suspend fun load(): List<PendingHistory> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        val array = runCatching { JSONArray(file.readText()) }.getOrNull() ?: return@withContext emptyList()
        List(array.length()) { array.getJSONObject(it) }.mapNotNull { obj ->
            runCatching {
                val entry = JsonCodec.history(obj)
                PendingHistory(
                    owner = obj.getString("owner"),
                    item = HistorySyncItem(
                        clientMutationId = obj.getString("mutationId"),
                        source = entry.source,
                        comicId = entry.comicId,
                        chapterId = entry.chapterId,
                        pageIndex = entry.pageIndex,
                        progress = entry.progress,
                        updatedAtEpochMillis = entry.updatedAtEpochMillis,
                        comicTitle = entry.comicTitle,
                        chapterTitle = entry.chapterTitle,
                    ),
                )
            }.getOrNull()
        }
    }

    override suspend fun save(entries: List<PendingHistory>) = withContext(Dispatchers.IO) {
        file.writeAtomically(
            array(entries) { (owner, item) ->
                json(
                    "owner" to owner, "mutationId" to item.clientMutationId, "source" to item.source.id,
                    "comicId" to item.comicId, "chapterId" to item.chapterId, "pageIndex" to item.pageIndex,
                    "progress" to item.progress.toDouble(), "updatedAt" to item.updatedAtEpochMillis,
                    "comicTitle" to item.comicTitle, "chapterTitle" to item.chapterTitle,
                )
            }.toString(),
        )
    }
}

/** A crash mid-write leaves the previous content in place. */
fun File.writeAtomically(text: String) {
    parentFile?.mkdirs()
    val temp = File(parentFile, "$name.tmp")
    temp.writeText(text)
    check(temp.renameTo(this)) { "无法写入 $name" }
}
