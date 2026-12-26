package app.aura.core.provider.local.copy

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CopyCatalogProviderTest {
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
    fun loginUsesSaltedBase64Password() = runBlocking {
        server.enqueueJson("""{"code":200,"message":"ok","results":{"token":"copy-token","user_id":"u1"}}""")

        val token = testClient().signIn("copy-user", "secret")

        assertEquals("copy-token", token)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v3/login", request.path)
        assertEquals("2025.05.09", request.getHeader("version"))
        assertEquals("https://2025copy.com", request.getHeader("Origin"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("username=copy-user"))
        assertTrue(body.contains("password=c2VjcmV0LTE3Mjk%3D"))
        assertTrue(body.contains("salt=1729"))
    }

    @Test
    fun parsesSearchDetailAndChapterPages() = runBlocking {
        server.enqueueJson(
            """
            {"code":200,"message":"ok","results":{"list":[{
              "path_word":"copy-comic",
              "name":"拷贝漫画",
              "cover":"https://img.example/cover.jpg",
              "author":[{"name":"作者"}],
              "theme":[{"name":"冒险"}]
            }]}}
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {"code":200,"message":"ok","results":{
              "comic":{"path_word":"copy-comic","name":"拷贝漫画","brief":"简介","cover":"https://img.example/cover.jpg"},
              "groups":{"default":{"path_word":"default","name":"默认"}}
            }}
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {"code":200,"message":"ok","results":{"list":[
              {"uuid":"chapter-uuid","name":"第一话"}
            ]}}
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {"code":200,"message":"ok","results":{"chapter":{
              "name":"第一话",
              "contents":[{"url":"https://img.example/2.webp"},{"url":"https://img.example/1.webp"}],
              "words":[1,0]
            }}}
            """.trimIndent(),
        )
        val provider = CopyCatalogProvider(apiClient = testClient())

        val search = provider.search("测试", 1)
        assertEquals(1, search.items.size)
        assertEquals("copy-comic", search.items[0].id)
        assertEquals("作者", search.items[0].author)
        assertEquals(listOf("冒险"), search.items[0].tags)

        val comic = provider.comic("copy-comic")
        assertEquals("简介", comic.description)
        assertEquals(1, comic.chapters.size)
        assertEquals("copy-comic:chapter-uuid", comic.chapters[0].id)

        val chapter = provider.chapter("copy-comic:chapter-uuid")
        assertEquals("第一话", chapter.title)
        assertEquals(2, chapter.pages.size)
        assertEquals("https://img.example/1.webp", chapter.pages[0].imageUrl)
        assertEquals("https://img.example/2.webp", chapter.pages[1].imageUrl)

        assertEquals("/api/v3/search/comic?limit=18&offset=0&q=%E6%B5%8B%E8%AF%95&q_type=&platform=1", server.takeRequest().path)
        assertEquals("/api/v3/comic2/copy-comic?platform=1", server.takeRequest().path)
        assertEquals("/api/v3/comic/copy-comic/group/default/chapters?limit=500&offset=0", server.takeRequest().path)
        assertEquals("/api/v3/comic/copy-comic/chapter2/chapter-uuid?platform=1", server.takeRequest().path)
    }


    @Test
    fun parsesHomeSections() = runBlocking {
        server.enqueueJson(
            """
            {"code":200,"message":"ok","results":{
              "recComics":{"list":[{"comic":{"path_word":"rec-comic","name":"推荐漫画","cover":"https://img.example/rec.jpg","author":[{"name":"作者甲"}]}}]},
              "hotComics":[{"comic":{"path_word":"hot-comic","name":"热门漫画","cover":"https://img.example/hot.jpg","author":[{"name":"作者乙"}]}}],
              "newComics":[],
              "finishComics":{"list":[{"path_word":"done-comic","name":"完结漫画","cover":"https://img.example/done.jpg","author":[]}]}
            }}
            """.trimIndent(),
        )
        val provider = CopyCatalogProvider(apiClient = testClient())

        val sections = provider.home()

        assertEquals(listOf("推荐", "热门漫画", "完结精选"), sections.map { it.title })
        assertEquals("rec-comic", sections[0].comics[0].id)
        assertEquals("作者甲", sections[0].comics[0].author)
        assertEquals("done-comic", sections[2].comics[0].id)
        assertEquals("/api/v3/h5/homeIndex?platform=1", server.takeRequest().path)
    }

    @Test
    fun retriesAntiPiracyResponseWithOfficialAppIdentity() = runBlocking {
        server.enqueueJson("""{"code":210,"message":"請到官網更新最新APP","results":{"detail":"blocked"}}""")
        server.enqueueJson("""{"code":200,"message":"ok","results":{"list":[]}}""")

        testClient().get("/search/comic")

        server.takeRequest()
        val retry = server.takeRequest()
        assertEquals("com.manga2020.app", retry.getHeader("x-requested-with"))
        assertTrue(retry.getHeader("User-Agent").orEmpty().contains("iDOKit/1.0.0"))
    }


    @Test
    fun resolvesUuidAndParsesComments() = runBlocking {
        server.enqueueJson(
            """
            {"code":200,"message":"ok","results":{"comic":{"uuid":"uuid-1","path_word":"copy-comic","name":"拷贝漫画"}}}
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {"code":200,"message":"ok","results":{"total":1,"list":[{
              "id":28513,"user_name":"拷贝读者","comment":"评论内容","create_at":"2026-11-29 12:40:56","count":2
            }]}}
            """.trimIndent(),
        )
        val provider = CopyCatalogProvider(apiClient = testClient())

        val comments = provider.comments("copy-comic", 1)

        assertEquals("28513", comments.items[0].id)
        assertEquals("拷贝读者", comments.items[0].author)
        assertEquals("评论内容", comments.items[0].content)
        assertEquals(2, comments.items[0].replyCount)
        assertEquals("/api/v3/comic2/copy-comic?platform=1", server.takeRequest().path)
        assertEquals("/api/v3/comments?comic_id=uuid-1&reply_id=&limit=18&offset=0&platform=1", server.takeRequest().path)
    }


    @Test
    fun parsesFavoritesAndSendsCollectHeaders() = runBlocking {
        server.enqueueJson(
            """
            {"code":200,"message":"ok","results":{"total":1,"limit":18,"list":[{
              "uuid":123,
              "comic":{"path_word":"copy-comic","name":"收藏漫画","cover":"https://img.example/cover.jpg","author":[{"name":"作者"}]}
            }]}}
            """.trimIndent(),
        )
        val provider = CopyCatalogProvider(apiClient = testClient(), tokenProvider = { "copy-token" })

        val favorites = provider.favorites(1)

        assertEquals("copy-comic", favorites.items[0].id)
        assertEquals("收藏漫画", favorites.items[0].title)
        assertEquals("作者", favorites.items[0].author)
        val request = server.takeRequest()
        assertEquals("/api/v3/member/collect/comics?limit=18&offset=0&free_type=1&ordering=-datetime_updated&platform=1", request.path)
        assertEquals("Token copy-token", request.getHeader("authorization"))
    }

    private fun testClient(): CopyApiClient {
        return CopyApiClient(baseUrls = listOf(server.url("/api/v3")))
    }

    private fun MockWebServer.enqueueJson(body: String) {
        enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(body),
        )
    }
}
