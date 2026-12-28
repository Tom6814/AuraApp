package app.aura.data

import android.content.Context
import app.aura.core.domain.ContentSource
import app.aura.core.domain.ReaderSettings
import app.aura.core.domain.ReadingHistory
import app.aura.core.provider.local.LocalLibraryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class AndroidLocalLibraryStore(
    context: Context,
) : LocalLibraryStore {
    private val preferences = context.getSharedPreferences("aura_library", Context.MODE_PRIVATE)

    private val writeLock = Mutex()

    override suspend fun history(): List<ReadingHistory> = withContext(Dispatchers.IO) {
        val text = preferences.getString("history", "[]") ?: "[]"
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return@withContext emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val source = runCatching { ContentSource.of(obj.optString("source")) }.getOrNull() ?: continue
                val comicId = obj.optString("comicId")
                if (comicId.isBlank()) continue
                add(
                    ReadingHistory(
                        comicId = comicId,
                        source = source,
                        chapterId = obj.optString("chapterId").ifBlank { null },
                        pageIndex = obj.optInt("pageIndex", 0).coerceAtLeast(0),
                        updatedAtEpochMillis = obj.optLong("updatedAt", 0L),
                        comicTitle = obj.optString("comicTitle").ifBlank { null },
                        chapterTitle = obj.optString("chapterTitle").ifBlank { null },
                        chapterIndex = obj.optInt("chapterIndex", 0).coerceAtLeast(0),
                        coverUrl = obj.optString("coverUrl").ifBlank { null },
                        progress = obj.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f),
                    ),
                )
            }
        }.sortedByDescending { it.updatedAtEpochMillis }
    }

    override suspend fun saveHistory(entry: ReadingHistory) = edit { entries ->
        entries.removeAll { it.source == entry.source && it.comicId == entry.comicId }
        entries.add(0, entry)
    }

    suspend fun removeHistory(source: ContentSource, comicId: String) = edit { entries ->
        entries.removeAll { it.source == source && it.comicId == comicId }
    }

    private suspend fun edit(change: (MutableList<ReadingHistory>) -> Unit) = withContext(Dispatchers.IO) {
        writeLock.withLock { write(history().toMutableList().also(change)) }
    }

    private fun write(entries: List<ReadingHistory>) {
        val array = JSONArray()
        entries.take(MAX_HISTORY_ITEMS).forEach { item ->
            array.put(
                JSONObject()
                    .put("comicId", item.comicId)
                    .put("source", item.source.id)
                    .put("chapterId", item.chapterId.orEmpty())
                    .put("pageIndex", item.pageIndex)
                    .put("updatedAt", item.updatedAtEpochMillis)
                    .put("comicTitle", item.comicTitle.orEmpty())
                    .put("chapterTitle", item.chapterTitle.orEmpty())
                    .put("chapterIndex", item.chapterIndex)
                    .put("coverUrl", item.coverUrl.orEmpty())
                    .put("progress", item.progress.toDouble()),
            )
        }
        preferences.edit().putString("history", array.toString()).apply()
    }

    override suspend fun readerSettings(): ReaderSettings = withContext(Dispatchers.IO) {
        ReaderSettings(
            volumeKeysEnabled = preferences.getBoolean("reader_volume_keys", false),
            preloadPages = preferences.getInt("reader_preload_pages", 3).coerceIn(1, 12),
            pageMode = preferences.getString("reader_page_mode", "webtoon") ?: "webtoon",
        )
    }

    override suspend fun saveReaderSettings(settings: ReaderSettings) = withContext(Dispatchers.IO) {
        preferences.edit()
            .putBoolean("reader_volume_keys", settings.volumeKeysEnabled)
            .putInt("reader_preload_pages", settings.preloadPages.coerceIn(1, 12))
            .putString("reader_page_mode", settings.pageMode)
            .apply()
    }

    private companion object {
        const val MAX_HISTORY_ITEMS = 300
    }
}
