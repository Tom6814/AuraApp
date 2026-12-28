package app.aura.download

import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ChapterPage
import app.aura.core.domain.ContentSource
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val entry = DownloadEntry(ContentSource.Jm, "1", "漫画", null, "c1", "第一话", 1)
    private val fetched = mutableListOf<String>()

    private fun store() = DownloadStore(folder.root)

    private fun downloader(store: DownloadStore, fetch: (String, File) -> Unit = { _, _ -> }) = ChapterDownloader(
        store = store,
        loadChapter = { ChapterDetail("c1", "1", "第一话", List(5) { ChapterPage(it, "page$it") }) },
        fetch = { url, target ->
            fetch(url, target)
            fetched += url
            target.writeText(url)
        },
    )

    @Test
    fun `continues after the process is killed without repeating pages`() = runBlocking<Unit> {
        val first = store().apply { enqueue(entry) }
        runCatching {
            downloader(first) { url, _ -> if (url == "page3") throw IOException("断网") }.run(first.takeNext()!!)
        }
        val before = fetched.toSet()
        assertTrue(before.isNotEmpty() && "page3" !in before)

        fetched.clear()
        val second = store().apply { requeueInterrupted() }
        downloader(second).run(second.takeNext()!!)

        assertEquals(DownloadStatus.Done, second.find(entry.key)?.status)
        assertEquals(5, second.find(entry.key)?.doneCount)
        assertTrue(fetched.none { it in before })
    }

    @Test
    fun `an entry left running by a dead process is picked up again`() {
        store().apply { enqueue(entry) }.takeNext()
        val restarted = store()
        assertNull(restarted.takeNext())
        restarted.requeueInterrupted()
        assertEquals(entry.key, restarted.takeNext()?.key)
    }

    @Test
    fun `pausing stops the download and resuming finishes it`() = runBlocking<Unit> {
        val store = store().apply { enqueue(entry) }
        downloader(store) { _, _ -> store.pause(entry.key) }.run(store.takeNext()!!)
        assertEquals(DownloadStatus.Paused, store.find(entry.key)?.status)
        assertNull(store.takeNext())

        assertTrue(store.resume(entry.key))
        downloader(store).run(store.takeNext()!!)
        assertEquals(DownloadStatus.Done, store.find(entry.key)?.status)
    }

    @Test
    fun `deleting during a download leaves nothing behind`() = runBlocking<Unit> {
        val store = store().apply { enqueue(entry) }
        downloader(store) { _, target ->
            store.delete(entry.key)
            target.parentFile?.mkdirs()
        }.run(store.takeNext()!!)
        assertNull(store.find(entry.key))
        assertFalse(store.directory(entry.source, entry.comicId, entry.chapterId).exists())
    }

    @Test
    fun `the last attempt fails instead of retrying forever`() = runBlocking<Unit> {
        val store = store().apply { enqueue(entry) }
        downloader(store) { _, _ -> throw IOException("断网") }.run(store.takeNext()!!, lastAttempt = true)
        assertEquals(DownloadStatus.Failed, store.find(entry.key)?.status)
    }

    @Test
    fun `reads the index written by older versions`() {
        folder.root.resolve("index.json").writeText(
            """[{"key":"Jm:1:c1","source":"Jm","comicId":"1","comicTitle":"漫画","chapterId":"c1","chapterTitle":"第一话","status":"downloading"}]""",
        )
        assertEquals("jm:1:c1", store().takeNext()?.key)
    }
}
