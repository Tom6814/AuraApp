package app.aura.core.provider.local.jm

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JmNovelProviderTest {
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
    fun parsesListDetailAndChapter() = runBlocking {
        server.enqueueJsonData(
            """
            {
              "content": [
                {
                  "id": "88",
                  "name": "测试小说",
                  "author": ["作者甲"],
                  "category": {"title": "剧情"}
                }
              ],
              "pages": 2
            }
            """.trimIndent(),
        )
        server.enqueueJsonData(
            """
            {
              "id": "88",
              "name": "测试小说",
              "description": "小说简介",
              "author": "作者甲",
              "series": [
                {"id": "801", "name": "第一章"},
                {"id": "802"}
              ]
            }
            """.trimIndent(),
        )
        server.enqueueJsonData(
            """
            {
              "id": "801",
              "nid": "88",
              "name": "第一章",
              "content": "正文内容"
            }
            """.trimIndent(),
        )
        val provider = JmNovelProvider(testClient())

        val list = provider.list(1)
        assertEquals(1, list.items.size)
        assertTrue(list.hasMore)
        assertEquals("88", list.items[0].id)
        assertEquals("测试小说", list.items[0].title)
        assertEquals("作者甲", list.items[0].author)
        assertEquals("剧情", list.items[0].category)
        assertEquals("https://cdn-msp.jmapiproxy1.cc/media/novels/88.jpg", list.items[0].coverUrl)

        val detail = provider.novel("88")
        assertEquals("小说简介", detail.description)
        assertEquals(2, detail.chapters.size)
        assertEquals("801", detail.chapters[0].id)
        assertEquals("第一章", detail.chapters[0].title)
        assertEquals("第 2 章", detail.chapters[1].title)

        val chapter = provider.chapter("801")
        assertEquals("88", chapter.novelId)
        assertEquals("第一章", chapter.title)
        assertEquals("正文内容", chapter.content)

        assertTrue(server.takeRequest().path.orEmpty().startsWith("/novels?"))
        assertEquals("/novel?nid=88", server.takeRequest().path)
        assertEquals("/novelchapters?ncid=801&lang=tw", server.takeRequest().path)
    }

    private fun testClient(): JmApiClient {
        return JmApiClient(
            apiBaseUrls = listOf(server.url("/")),
            nowEpochSeconds = { FIXED_EPOCH },
        )
    }

    private fun MockWebServer.enqueueJsonData(plaintext: String) {
        val key = JmCrypto.md5Hex(FIXED_EPOCH.toString() + "185Hcomic3PAPP7R")
            .toByteArray(Charsets.US_ASCII)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        val encrypted = Base64.getEncoder().encodeToString(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)))
        enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"code":200,"data":"$encrypted"}"""),
        )
    }

    private companion object {
        const val FIXED_EPOCH = 1_800_000_000L
    }
}
