package app.aura.data

import android.content.Context
import app.aura.core.provider.local.CatalogCacheStore
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class AndroidCatalogCacheStore(
    context: Context,
) : CatalogCacheStore {
    private val directory = context.filesDir.resolve("catalog_cache").apply { mkdirs() }

    override suspend fun get(key: String, ttlMillis: Long, nowEpochMillis: Long): String? = withContext(Dispatchers.IO) {
        val file = fileFor(key)
        if (!file.exists()) {
            return@withContext null
        }
        val root = runCatching { JSONObject(file.readText()) }.getOrNull() ?: run {
            file.delete()
            return@withContext null
        }
        val writtenAt = root.optLong("writtenAt", 0L)
        if (writtenAt <= 0L || nowEpochMillis - writtenAt > ttlMillis) {
            file.delete()
            return@withContext null
        }
        root.optString("value").takeIf { it.isNotBlank() }
    }

    override suspend fun put(key: String, value: String, nowEpochMillis: Long) = withContext(Dispatchers.IO) {
        val file = fileFor(key)
        val temp = file.parentFile?.resolve(file.name + ".tmp") ?: return@withContext
        val payload = JSONObject()
            .put("writtenAt", nowEpochMillis)
            .put("key", key)
            .put("value", value)
            .toString()
        runCatching {
            temp.writeText(payload)
            if (!temp.renameTo(file)) {
                file.writeText(payload)
                temp.delete()
            }
        }
        pruneIfNeeded()
    }

    private fun fileFor(key: String) = directory.resolve(sha256(key) + ".json")

    override suspend fun invalidatePrefix(prefix: String) = withContext(Dispatchers.IO) {
        directory.listFiles { file -> file.extension == "json" }.orEmpty().forEach { file ->
            val key = runCatching { JSONObject(file.readText()).optString("key") }.getOrDefault("")
            if (key.isBlank() || key.startsWith(prefix)) {
                file.delete()
            }
        }
    }

    private fun pruneIfNeeded() {
        val files = directory.listFiles { file -> file.extension == "json" } ?: return
        val totalBytes = files.sumOf { it.length() }
        if (totalBytes <= MAX_CACHE_BYTES) {
            return
        }
        var remainingBytes = totalBytes
        for (file in files.sortedBy { it.lastModified() }) {
            if (remainingBytes <= MAX_CACHE_BYTES) {
                break
            }
            val length = file.length()
            if (file.delete()) {
                remainingBytes -= length
            }
        }
    }

    private fun sha256(value: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    }

    private companion object {
        const val MAX_CACHE_BYTES = 24L * 1024L * 1024L
    }
}
