package app.aura.core.provider.local.jm

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JmCatalogProviderTest {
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
    fun apiClientSendsJmHeadersAndDecryptsData() = runBlocking {
        val plaintext = """{"ok":true}"""
        server.enqueueJsonData(plaintext, FIXED_EPOCH)
        val client = testClient()

        val decoded = client.get("/search", listOf("search_query" to "测试", "page" to "1"))

        assertEquals(plaintext, decoded.decodeToString())
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertTrue(request.path.orEmpty().startsWith("/search?"))
        assertTrue(request.path.orEmpty().contains("page=1"))
        assertEquals(JmCrypto.token(FIXED_EPOCH), request.getHeader("token"))
        assertEquals(JmCrypto.tokenParam(FIXED_EPOCH), request.getHeader("tokenparam"))
    }

    @Test
    fun parsesSearchComicAndChapter() = runBlocking {
        server.enqueueJsonData(
            """
            {
              "content": [
                {
                  "id": "123",
                  "name": "测试漫画",
                  "author": ["作者甲", "作者乙"],
                  "tags": [{"title": "纯爱"}, "剧情"],
                  "category": {"title": "短篇"}
                }
              ]
            }
            """.trimIndent(),
            FIXED_EPOCH,
        )
        server.enqueueJsonData(
            """
            {
              "id": "123",
              "name": "测试漫画",
              "description": "简介",
              "author": ["作者甲"],
              "series": [
                {"id": "456", "name": "第一话", "sort": 1},
                {"id": "457", "sort": 2}
              ]
            }
            """.trimIndent(),
            FIXED_EPOCH,
        )
        server.enqueueSettings()
        server.enqueueJsonData(
            """
            {
              "id": "456",
              "series_id": "123",
              "name": "第一话",
              "scramble_id": "220980",
              "data_original_domain": "img.example.com",
              "images": ["00001.webp", "00002.webp"]
            }
            """.trimIndent(),
            FIXED_EPOCH,
        )
        val provider = JmCatalogProvider(testClient())

        val search = provider.search("测试", 1)
        assertEquals(1, search.items.size)
        assertEquals("123", search.items[0].id)
        assertEquals("测试漫画", search.items[0].title)
        assertEquals("作者甲, 作者乙", search.items[0].author)
        assertEquals(listOf("纯爱", "剧情"), search.items[0].tags)

        val comic = provider.comic("123")
        assertEquals("简介", comic.description)
        assertEquals(2, comic.chapters.size)
        assertEquals("456", comic.chapters[0].id)
        assertEquals("第 2 话", comic.chapters[1].title)

        val chapter = provider.chapter("456")
        assertEquals("123", chapter.comicId)
        assertEquals(2, chapter.pages.size)
        assertEquals("https://cdn-msp3.jmapiproxy3.cc/media/photos/456/00001.webp", chapter.pages[0].imageUrl)
        assertEquals(220_980L, chapter.pages[0].scrambleId)
    }


    @Test
    fun parsesHomeSectionsAndSkipsNovels() = runBlocking {
        server.enqueueJsonData(
            """
            [
              {"id":"26","title":"连载更新","type":"promote","content":[
                {"id":"123","name":"漫画甲","author":["作者"],"image":"https://img.example/a.jpg"},
                {"id":"68","name":"小说乙","image":"/media/novels/68_tmb.jpg"}
              ]},
              {"id":"library","title":"书库","type":"library","content":[
                {"id":"999","name":"书库项"}
              ]}
            ]
            """.trimIndent(),
            FIXED_EPOCH,
        )
        val provider = JmCatalogProvider(testClient())

        val sections = provider.home()

        assertEquals(1, sections.size)
        assertEquals("连载更新", sections[0].title)
        assertEquals(listOf("123"), sections[0].comics.map { it.id })
        assertEquals("https://img.example/a.jpg", sections[0].comics[0].coverUrl)
    }

    @Test
    fun signInCapturesSetCookieAndAvs() = runBlocking {
        server.enqueueJsonData(
            """{"s":"avs-token","username":"测试用户"}""",
            FIXED_EPOCH,
            setCookie = "ipm5=session-cookie; Path=/; HttpOnly",
        )
        val client = testClient()

        val session = client.signIn("user", "pass")

        assertEquals("session-cookie", session.cookies["ipm5"])
        assertEquals("avs-token", session.cookies["AVS"])
        assertEquals("测试用户", session.user?.get("username")?.toString()?.trim('"'))
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertTrue(request.body.readUtf8().contains("username=user"))
    }


    @Test
    fun parsesCommentsAndPostsFavoriteWithCookies() = runBlocking {
        server.enqueueJsonData(
            """
            {"list":[{"CID":"c1","nickname":"读者","content":"好看","likes":"3","addtime":"Dec 08, 2026"}],"total":1}
            """.trimIndent(),
            FIXED_EPOCH,
        )
        server.enqueueJsonData("""{"type":"add"}""", FIXED_EPOCH)
        val provider = JmCatalogProvider(testClient())
        val cookies = mapOf("AVS" to "session")

        val comments = provider.comments("123", 1)
        assertEquals(1, comments.items.size)
        assertEquals("c1", comments.items[0].id)
        assertEquals("读者", comments.items[0].author)
        assertEquals("好看", comments.items[0].content)
        assertEquals(3, comments.items[0].likes)
        assertTrue(provider.toggleFavorite("123", cookies))

        assertEquals("/forum?mode=manhua&aid=123&page=1", server.takeRequest().path)
        val favoriteRequest = server.takeRequest()
        assertEquals("POST", favoriteRequest.method)
        assertEquals("AVS=session", favoriteRequest.getHeader("Cookie"))
        assertTrue(favoriteRequest.body.readUtf8().contains("aid=123"))
    }


    @Test
    fun parsesFavoritesWithAlbumId() = runBlocking {
        server.enqueueJsonData(
            """
            {"content":[{"album_id":"123","name":"收藏漫画","image":"https://img.example/fav.jpg","author":["作者"]}],"pages":2}
            """.trimIndent(),
            FIXED_EPOCH,
        )
        val provider = JmCatalogProvider(testClient())

        val favorites = provider.favorites(1, mapOf("AVS" to "session"))

        assertEquals("123", favorites.items[0].id)
        assertEquals("收藏漫画", favorites.items[0].title)
        assertEquals("https://img.example/fav.jpg", favorites.items[0].coverUrl)
        assertTrue(favorites.hasMore)
        val request = server.takeRequest()
        assertEquals("/favorite?page=1&folder_id=0&o=mr", request.path)
        assertEquals("AVS=session", request.getHeader("Cookie"))
    }

    @Test
    fun chapterFetchesScrambleIdFromTemplateWhenMissing() = runBlocking {
        server.enqueueSettings()
        server.enqueueJsonData(
            """
            {
              "id": "456",
              "series_id": "123",
              "name": "第一话",
              "data_original_domain": "img.example.com",
              "images": ["00001.webp"]
            }
            """.trimIndent(),
            FIXED_EPOCH,
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html")
                .setBody("""<script>var scramble_id = 421926;</script>"""),
        )
        val provider = JmCatalogProvider(testClient())

        val chapter = provider.chapter("456")

        assertEquals(421_926L, chapter.pages[0].scrambleId)
        server.takeRequest()
        server.takeRequest()
        val scrambleRequest = server.takeRequest()
        assertTrue(scrambleRequest.path.orEmpty().startsWith("/chapter_view_template?"))
        assertTrue(scrambleRequest.path.orEmpty().contains("id=456"))
        assertTrue(scrambleRequest.path.orEmpty().contains("mode=vertical"))
        assertEquals(JmCrypto.token(FIXED_EPOCH, JmCrypto.APP_CONTENT_SECRET), scrambleRequest.getHeader("token"))
        assertEquals("$FIXED_EPOCH,2.1.17", scrambleRequest.getHeader("tokenparam"))
    }

    @Test
    fun incompleteChapterRetriesNextDomain() = runBlocking {
        server.enqueueSettings()
        server.enqueueJsonData(
            """{"id":"456","series_id":"123","name":"第一话","images":[]}""",
            FIXED_EPOCH,
        )
        server.enqueueJsonData(
            """{"id":"456","series_id":"123","name":"第一话","scramble_id":"220980","images":["00001.webp"]}""",
            FIXED_EPOCH,
        )
        val provider = JmCatalogProvider(testClient(listOf(server.url("/"), server.url("/"))))

        val chapter = provider.chapter("456")

        assertEquals(1, chapter.pages.size)
        assertEquals(3, server.requestCount)
    }




    @Test
    fun loginCookiesDoNotBecomeAmbientSessionCookies() = runBlocking {
        server.enqueueJsonData(
            """{"s":"avs-token","username":"测试用户"}""",
            FIXED_EPOCH,
            setCookie = "ipm5=login-cookie; Path=/; HttpOnly",
        )
        server.enqueueJsonData("""{"ok":true}""", FIXED_EPOCH)
        val client = testClient()

        client.signIn("user", "pass")
        client.get("/search", listOf("search_query" to "测试"))

        server.takeRequest()
        assertNull(server.takeRequest().getHeader("Cookie"))
    }

    @Test
    fun settingCookiesAreSentOnLaterChapterRequests() = runBlocking {
        server.enqueueSettings(setCookie = "ipm5=session-cookie; Path=/; HttpOnly")
        server.enqueueJsonData(
            """{"id":"456","series_id":"123","name":"第一话","scramble_id":"220980","images":["00001.webp"]}""",
            FIXED_EPOCH,
        )
        val provider = JmCatalogProvider(testClient())

        provider.chapter("456")

        server.takeRequest()
        assertEquals("ipm5=session-cookie", server.takeRequest().getHeader("Cookie"))
    }

    @Test
    fun imageHostsUseConfiguredMirrorsAndRememberFailures() {
        val stale = "https://stale.example.com/media/photos/438516/00001.webp"
        val candidates = JmImageHosts.candidateUrls(stale)
        val first = candidates.first()

        assertTrue(first != stale)
        assertTrue(candidates.any { it.contains("cdn-msp") })
        JmImageHosts.recordFailure(first)
        assertTrue(JmImageHosts.candidateUrls(stale).first() != first)
        JmImageHosts.recordSuccess(first)
        assertEquals(first, JmImageHosts.candidateUrls(stale).first())
    }

    private fun testClient(apiBaseUrls: List<okhttp3.HttpUrl> = listOf(server.url("/"))): JmApiClient {
        return JmApiClient(
            apiBaseUrls = apiBaseUrls,
            nowEpochSeconds = { FIXED_EPOCH },
        )
    }

    private fun MockWebServer.enqueueSettings(setCookie: String? = null) {
        enqueueJsonData(
            """{"jm3_version":"2.1.17","img_host":"https://cdn-msp3.jmapiproxy3.cc"}""",
            FIXED_EPOCH,
            setCookie,
        )
    }

    private fun MockWebServer.enqueueJsonData(plaintext: String, epochSeconds: Long, setCookie: String? = null) {
        val key = JmCrypto.md5Hex(epochSeconds.toString() + "185Hcomic3PAPP7R")
            .toByteArray(Charsets.US_ASCII)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        val encrypted = Base64.getEncoder().encodeToString(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)))
        val response = MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody("""{"code":200,"data":"$encrypted"}""")
        if (setCookie != null) {
            response.setHeader("Set-Cookie", setCookie)
        }
        enqueue(response)
    }

    private companion object {
        const val FIXED_EPOCH = 1_800_000_000L
    }
}
