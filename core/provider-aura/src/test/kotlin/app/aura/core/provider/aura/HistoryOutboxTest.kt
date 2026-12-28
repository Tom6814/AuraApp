package app.aura.core.provider.aura

import app.aura.core.domain.ContentSource
import app.aura.core.domain.HistorySyncItem
import app.aura.core.domain.HistorySyncResult
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryOutboxTest {
    private val store = InMemoryHistoryOutboxStore()
    private val sent = mutableListOf<List<HistorySyncItem>>()

    private fun item(comic: String, at: Long) =
        HistorySyncItem("m-$comic-$at", ContentSource.Jm, comic, "c", 1, 0.5f, at)

    private fun accept(items: List<HistorySyncItem>): List<HistorySyncResult> {
        sent += items
        return items.map { HistorySyncResult(it.clientMutationId, true, null, false) }
    }

    @Test
    fun `offline progress is sent by a later process`() = runBlocking<Unit> {
        val offline = HistoryOutbox(store) { throw IOException("offline") }
        offline.add("a", item("1", 10))
        offline.add("a", item("2", 11))
        assertFalse(offline.flush("a"))

        assertTrue(HistoryOutbox(store, ::accept).flush("a"))
        assertEquals(listOf("1", "2"), sent.single().map { it.comicId })
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `only the newest progress of a comic is kept`() = runBlocking<Unit> {
        val outbox = HistoryOutbox(store, ::accept)
        outbox.add("a", item("1", 20))
        outbox.add("a", item("1", 10))
        assertEquals(listOf(20L), outbox.pending("a").map { it.updatedAtEpochMillis })
    }

    @Test
    fun `progress saved during a push is not lost`() = runBlocking<Unit> {
        lateinit var outbox: HistoryOutbox
        outbox = HistoryOutbox(store) { items ->
            if (sent.isEmpty()) outbox.add("a", item("1", 30))
            accept(items)
        }
        outbox.add("a", item("1", 10))
        assertFalse(outbox.flush("a"))
        assertEquals(listOf(30L), outbox.pending("a").map { it.updatedAtEpochMillis })
    }

    @Test
    fun `one account never sends the progress of another`() = runBlocking<Unit> {
        val outbox = HistoryOutbox(store, ::accept)
        outbox.add("a", item("1", 10))
        assertTrue(outbox.flush("b"))
        assertTrue(sent.isEmpty())
        assertEquals(1, outbox.pending("a").size)
    }

    @Test
    fun `unanswered items stay queued`() = runBlocking<Unit> {
        val outbox = HistoryOutbox(store) { emptyList() }
        outbox.add("a", item("1", 10))
        assertFalse(outbox.flush("a"))
        assertEquals(1, outbox.pending("a").size)
    }
}
