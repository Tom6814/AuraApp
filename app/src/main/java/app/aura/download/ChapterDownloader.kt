package app.aura.download

import app.aura.core.domain.ChapterDetail
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class ChapterDownloader(
    private val store: DownloadStore,
    private val loadChapter: suspend (DownloadEntry) -> ChapterDetail,
    private val fetch: suspend (url: String, target: File) -> Unit,
) {
    private class Stopped : CancellationException("下载已暂停")

    /**
     * Downloads one entry, skipping pages already on disk.
     * Network failures are rethrown as [IOException] with the entry back in the queue, so the caller can retry later.
     * On the [lastAttempt] they fail the entry instead.
     */
    suspend fun run(entry: DownloadEntry, lastAttempt: Boolean = false) {
        try {
            val chapter = store.savedChapter(entry) ?: loadChapter(entry).also {
                check(it.pages.isNotEmpty()) { "章节没有可下载的页面" }
                store.saveChapter(entry, it)
            }
            val done = AtomicInteger(chapter.pages.count { store.pageFile(entry, it.index).isComplete() })
            progress(entry, chapter.pages.size, done.get())
            val permits = Semaphore(PARALLEL_PAGES)
            coroutineScope {
                chapter.pages.filterNot { store.pageFile(entry, it.index).isComplete() }.map { page ->
                    async {
                        permits.withPermit {
                            if (store.find(entry.key)?.status != DownloadStatus.Running) throw Stopped()
                            fetch(page.imageUrl, store.pageFile(entry, page.index))
                            progress(entry, chapter.pages.size, done.incrementAndGet())
                        }
                    }
                }.awaitAll()
            }
            store.updateRunning(entry.key) {
                it.copy(status = DownloadStatus.Done, doneCount = chapter.pages.size, updatedAt = System.currentTimeMillis())
            }
        } catch (_: Stopped) {
            // Paused or deleted by the user; the store already says so.
            if (store.find(entry.key) == null) {
                store.directory(entry.source, entry.comicId, entry.chapterId).deleteRecursively()
            }
        } catch (error: CancellationException) {
            store.updateRunning(entry.key) { it.copy(status = DownloadStatus.Queued) }
            throw error
        } catch (error: IOException) {
            if (lastAttempt) return fail(entry, error)
            store.updateRunning(entry.key) { it.copy(status = DownloadStatus.Queued, error = error.message) }
            throw error
        } catch (error: Exception) {
            fail(entry, error)
        }
    }

    // Image addresses can expire, so the next try asks the source for them again. Finished pages are kept.
    private fun fail(entry: DownloadEntry, error: Exception) {
        store.forgetChapter(entry)
        store.updateRunning(entry.key) { it.copy(status = DownloadStatus.Failed, error = error.message ?: "下载失败") }
    }

    private fun progress(entry: DownloadEntry, pages: Int, done: Int) {
        store.updateRunning(entry.key) { it.copy(pageCount = pages, doneCount = maxOf(done, it.doneCount.coerceAtMost(pages)), error = null) }
    }

    private fun File.isComplete() = length() > 0

    private companion object {
        const val PARALLEL_PAGES = 3
    }
}
