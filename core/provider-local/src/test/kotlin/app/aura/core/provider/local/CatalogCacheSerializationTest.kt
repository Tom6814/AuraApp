package app.aura.core.provider.local

import app.aura.core.domain.ChapterDetail
import app.aura.core.domain.ChapterPage
import app.aura.core.domain.ChapterSummary
import app.aura.core.domain.ComicComment
import app.aura.core.domain.ComicDetail
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.HomeSection
import app.aura.core.domain.NovelChapter
import app.aura.core.domain.NovelDetail
import app.aura.core.domain.NovelSummary
import app.aura.core.domain.PagedResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogCacheSerializationTest {
    @Test
    fun comicPageRoundTrip() {
        val page = PagedResult(
            items = listOf(
                ComicSummary(
                    id = "copy-comic",
                    source = ContentSource.Copy,
                    title = "拷贝漫画",
                    coverUrl = "https://img.example/cover.jpg",
                    author = "作者",
                    tags = listOf("冒险", "科幻"),
                ),
            ),
            page = 2,
            hasMore = true,
        )

        assertEquals(page, decodeComicPage(encodeComicPage(page)))
    }

    @Test
    fun detailAndChapterRoundTrip() {
        val detail = ComicDetail(
            summary = ComicSummary("jm-1", ContentSource.Jm, "JM 漫画", "https://img.example/c.jpg"),
            description = "简介",
            chapters = listOf(ChapterSummary("123", "第一话", 0)),
        )
        val chapter = ChapterDetail(
            id = "123",
            comicId = "jm-1",
            title = "第一话",
            pages = listOf(ChapterPage(0, "https://img.example/1.jpg", scrambleId = 42, photoId = "123")),
        )

        assertEquals(detail, decodeComicDetail(encodeComicDetail(detail)))
        assertEquals(chapter, decodeChapterDetail(encodeChapterDetail(chapter)))
    }

    @Test
    fun homeSectionsRoundTrip() {
        val sections = listOf(
            HomeSection(
                id = "recommended",
                title = "推荐",
                comics = listOf(ComicSummary("copy-1", ContentSource.Copy, "推荐漫画", "https://img.example/c.jpg")),
            ),
        )

        assertEquals(sections, decodeHomeSections(encodeHomeSections(sections)))
    }


    @Test
    fun commentPageRoundTrip() {
        val page = PagedResult(
            items = listOf(
                ComicComment(
                    id = "comment-1",
                    author = "读者",
                    content = "评论内容",
                    createdAt = "2026-01-01",
                    likes = 3,
                    replyCount = 2,
                ),
            ),
            page = 1,
            hasMore = false,
        )

        assertEquals(page, decodeCommentPage(encodeCommentPage(page)))
    }

    @Test
    fun novelRoundTrips() {
        val summary = NovelSummary(
            id = "88",
            source = ContentSource.Jm,
            title = "测试小说",
            coverUrl = "https://img.example/novel.jpg",
            author = "作者",
            category = "剧情",
        )
        val page = PagedResult(items = listOf(summary), page = 1, hasMore = true)
        val detail = NovelDetail(
            summary = summary,
            description = "简介",
            chapters = listOf(ChapterSummary("801", "第一章", 0)),
        )
        val chapter = NovelChapter(
            id = "801",
            novelId = "88",
            title = "第一章",
            content = "正文",
        )

        assertEquals(page, decodeNovelPage(encodeNovelPage(page)))
        assertEquals(detail, decodeNovelDetail(encodeNovelDetail(detail)))
        assertEquals(chapter, decodeNovelChapter(encodeNovelChapter(chapter)))
    }

    @Test
    fun memoryCacheInvalidatesPrefix() = runBlocking {
        val cache = InMemoryCatalogCacheStore()
        cache.put("comments:Jm:1:1", "old", 1_000L)
        cache.put("comments:Jm:2:1", "keep", 1_000L)

        cache.invalidatePrefix("comments:Jm:1:")

        assertNull(cache.get("comments:Jm:1:1", 10_000L, 1_100L))
        assertEquals("keep", cache.get("comments:Jm:2:1", 10_000L, 1_100L))
    }

    @Test
    fun memoryCacheHonorsTtl() = runBlocking {
        var now = 1_000L
        val cache = InMemoryCatalogCacheStore()
        cache.put("key", "value", now)

        assertEquals("value", cache.get("key", 100L, now + 99L))
        assertNull(cache.get("key", 100L, now + 101L))
    }
}
