package app.aura.core.provider.local

import app.aura.core.domain.ReaderSettings
import app.aura.core.domain.ReadingHistory

interface LocalLibraryStore {
    suspend fun history(): List<ReadingHistory>
    suspend fun saveHistory(entry: ReadingHistory)
    suspend fun readerSettings(): ReaderSettings
    suspend fun saveReaderSettings(settings: ReaderSettings)
}

class InMemoryLocalLibraryStore : LocalLibraryStore {
    private val entries = linkedMapOf<String, ReadingHistory>()
    private var settings = ReaderSettings()

    override suspend fun history(): List<ReadingHistory> {
        return entries.values.sortedByDescending { it.updatedAtEpochMillis }
    }

    override suspend fun saveHistory(entry: ReadingHistory) {
        entries["${entry.source}:${entry.comicId}"] = entry
    }

    override suspend fun readerSettings(): ReaderSettings = settings

    override suspend fun saveReaderSettings(settings: ReaderSettings) {
        this.settings = settings
    }
}
