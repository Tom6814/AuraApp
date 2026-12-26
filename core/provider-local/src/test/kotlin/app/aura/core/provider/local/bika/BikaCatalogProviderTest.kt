package app.aura.core.provider.local.bika

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BikaCatalogProviderTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun apiClientSendsSignedBikaHeaders() = runBlocking {
        server.enqueueJson("""{"code":200,"message":"success","data":{"token":"signed-token"}}""")
        val client = testClient()

        val token = client.signIn("user@example.com", "secret")

        assertEquals("signed-token", token)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/auth/sign-in", request.path)
        assertEquals("1800000000", request.getHeader("time"))
        assertEquals(FIXED_NONCE, request.getHeader("nonce"))
        assertEquals("application/vnd.picacomic.com.v1+json", request.getHeader("accept"))
        assertEquals("okhttp/3.8.1", request.getHeader("user-agent"))
        assertTrue(request.getHeader("signature").orEmpty().matches(Regex("[0-9a-f]{64}")))
        assertTrue(request.body.readUtf8().contains("user@example.com"))
    }

    @Test
    fun parsesSearchDetailAndChapterPages() = runBlocking {
        server.enqueueJson(
            """
            {"code":200,"message":"success","data":{"comics":{"pages":2,"docs":[{
              "_id":"comic-1",
              "title":"哔咔漫画",
              "author":"作者",
              "tags":["纯爱"],
              "thumb":{"fileServer":"https://storage1.picacomic.com","path":"cover.jpg"}
            }]}}}
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {"code":200,"message":"success","data":{"comic":{
              "_id":"comic-1",
              "title":"哔咔漫画",
              "description":"简介",
              "epsCount":1,
              "thumb":{"fileServer":"https://storage1.picacomic.com","path":"cover.jpg"}
            }}}
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {"code":200,"message":"success","data":{"eps":{"pages":1,"docs":[
              {"title":"第一话","order":1}
            ]}}}
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {"code":200,"message":"success","data":{
              "ep":{"title":"第一话"},
              "pages":{"pages":1,"docs":[
                {"media":{"fileServer":"https://storage-b.picacomic.com","path":"tobeimg/pic.webp","originalName":"pic.webp"}}
              ]}
            }}
            """.trimIndent(),
        )
        val provider = BikaCatalogProvider(apiClient = testClient(), tokenProvider = { "token" })

        val search = provider.search("测试", 1)
        assertEquals(1, search.items.size)
        assertTrue(search.hasMore)
        assertEquals("comic-1", search.items[0].id)
        assertEquals("https://img.picacomic.com/static/cover.jpg", search.items[0].coverUrl)

        val comic = provider.comic("comic-1")
        assertEquals("简介", comic.description)
        assertEquals(1, comic.chapters.size)
        assertEquals("comic-1:1", comic.chapters[0].id)
        assertEquals("第一话", comic.chapters[0].title)

        val chapter = provider.chapter("comic-1:1")
        assertEquals("第一话", chapter.title)
        assertEquals(1, chapter.pages.size)
        assertEquals("https://storage-b.diwodiwo.xyz/pic.webp", chapter.pages[0].imageUrl)

        val searchRequest = server.takeRequest()
        assertEquals("/comics/advanced-search?page=1", searchRequest.path)
        assertEquals("token", searchRequest.getHeader("authorization"))
        assertEquals(
            "677d5d6d6e24108870fa2aa267f6677f0bc29ecff0c0c4c65996ee77be437cfc",
            searchRequest.getHeader("signature"),
        )
        assertEquals("/comics/comic-1", server.takeRequest().path)
        assertEquals("/comics/comic-1/eps?page=1", server.takeRequest().path)
        assertEquals("/comics/comic-1/order/1/pages?page=1", server.takeRequest().path)
    }


    @Test
    fun parsesCommentsAndTogglesFavorite() = runBlocking {
        server.enqueueJson(
            """
            {"code":200,"message":"success","data":{"comments":{"total":1,"docs":[{
              "_id":"comment-1","content":"评论内容","created_at":"2026-01-01","likesCount":2,"commentsCount":1,
              "_user":{"name":"哔咔读者"}
            }]}}}
            """.trimIndent(),
        )
        server.enqueueJson("""{"code":200,"message":"success","data":{"action":"favourite"}}""")
        server.enqueueJson("""{"code":200,"message":"success","data":{"comic":{"isFavourite":true}}}""")
        val provider = BikaCatalogProvider(apiClient = testClient(), tokenProvider = { "token" })

        val comments = provider.comments("comic-1", 1)
        assertEquals("comment-1", comments.items[0].id)
        assertEquals("哔咔读者", comments.items[0].author)
        assertEquals(2, comments.items[0].likes)
        assertTrue(provider.toggleFavorite("comic-1"))

        assertEquals("/comics/comic-1/comments?page=1", server.takeRequest().path)
        assertEquals("/comics/comic-1/favourite", server.takeRequest().path)
        assertEquals("/comics/comic-1", server.takeRequest().path)
    }


    @Test
    fun parsesFavorites() = runBlocking {
        server.enqueueJson(
            """
            {"code":200,"message":"success","data":{"comics":{"pages":2,"docs":[{
              "_id":"comic-1","title":"收藏漫画","author":"作者",
              "thumb":{"fileServer":"https://storage1.picacomic.com","path":"cover.jpg"}
            }]}}}
            """.trimIndent(),
        )
        val provider = BikaCatalogProvider(apiClient = testClient(), tokenProvider = { "token" })

        val favorites = provider.favorites(1)

        assertEquals("comic-1", favorites.items[0].id)
        assertEquals("收藏漫画", favorites.items[0].title)
        assertTrue(favorites.hasMore)
        val request = server.takeRequest()
        assertEquals("/users/favourite?s=dd&page=1", request.path)
        assertEquals("token", request.getHeader("authorization"))
    }

    private fun testClient(): BikaApiClient {
        return BikaApiClient(
            apiBaseUrls = listOf(server.url("/")),
            nowEpochSeconds = { FIXED_EPOCH },
            nonceFactory = { FIXED_NONCE },
        )
    }

    private fun MockWebServer.enqueueJson(body: String) {
        enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(body),
        )
    }

    private companion object {
        const val FIXED_EPOCH = 1_800_000_000L
        const val FIXED_NONCE = "00112233445566778899aabbccddeeff"
    }
}
