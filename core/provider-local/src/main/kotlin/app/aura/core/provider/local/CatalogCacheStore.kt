package app.aura.core.provider.local

interface CatalogCacheStore {
    suspend fun get(key: String, ttlMillis: Long, nowEpochMillis: Long): String?
    suspend fun put(key: String, value: String, nowEpochMillis: Long)
    suspend fun invalidatePrefix(prefix: String) {}
}

class InMemoryCatalogCacheStore : CatalogCacheStore {
    private data class Entry(val value: String, val writtenAt: Long)

    private val entries = mutableMapOf<String, Entry>()

    override suspend fun get(key: String, ttlMillis: Long, nowEpochMillis: Long): String? {
        val entry = entries[key] ?: return null
        if (nowEpochMillis - entry.writtenAt > ttlMillis) {
            entries.remove(key)
            return null
        }
        return entry.value
    }

    override suspend fun put(key: String, value: String, nowEpochMillis: Long) {
        entries[key] = Entry(value, nowEpochMillis)
    }

    override suspend fun invalidatePrefix(prefix: String) {
        entries.keys.filter { it.startsWith(prefix) }.forEach(entries::remove)
    }
}
