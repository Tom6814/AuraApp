package app.aura.core.provider.aura

import app.aura.core.domain.HistorySyncItem
import app.aura.core.domain.HistorySyncResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PendingHistory(val owner: String, val item: HistorySyncItem)

interface HistoryOutboxStore {
    suspend fun load(): List<PendingHistory>
    suspend fun save(entries: List<PendingHistory>)
}

class InMemoryHistoryOutboxStore : HistoryOutboxStore {
    private var entries = emptyList<PendingHistory>()
    override suspend fun load() = entries
    override suspend fun save(entries: List<PendingHistory>) {
        this.entries = entries
    }
}

/**
 * Reading progress waiting for the server. Entries survive restarts and leave only
 * once the server has answered for them, keeping just the newest one per comic.
 */
class HistoryOutbox(
    private val store: HistoryOutboxStore,
    private val push: suspend (List<HistorySyncItem>) -> List<HistorySyncResult>,
) {
    private val storeLock = Mutex()
    private val flushLock = Mutex()

    suspend fun add(owner: String, item: HistorySyncItem) = storeLock.withLock {
        val (same, others) = store.load().partition { it.owner == owner && it.item.comicKey == item.comicKey }
        val newest = (same.map { it.item } + item).maxBy { it.updatedAtEpochMillis }
        store.save(others + PendingHistory(owner, newest))
    }

    suspend fun pending(owner: String): List<HistorySyncItem> =
        storeLock.withLock { store.load() }.filter { it.owner == owner }.map { it.item }

    /** Returns true when nothing is left to send for [owner]. */
    suspend fun flush(owner: String): Boolean = flushLock.withLock {
        for (batch in pending(owner).chunked(BATCH_SIZE)) {
            val answered = try {
                push(batch).filter { it.accepted || it.conflict }.map { it.clientMutationId }.toSet()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                return@withLock false
            }
            // A newer entry queued during the push has another mutation id and stays.
            storeLock.withLock {
                store.save(store.load().filterNot { it.owner == owner && it.item.clientMutationId in answered })
            }
        }
        pending(owner).isEmpty()
    }

    private val HistorySyncItem.comicKey get() = "${source.id}:$comicId"

    private companion object {
        const val BATCH_SIZE = 50
    }
}
