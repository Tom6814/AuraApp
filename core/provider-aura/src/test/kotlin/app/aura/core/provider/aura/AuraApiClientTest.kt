package app.aura.core.provider.aura

import app.aura.core.domain.Credentials
import app.aura.core.domain.DeviceInfo
import app.aura.core.domain.UpstreamLinkState
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuraApiClientTest {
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
    fun loginParsesSessionAndSendsDeviceInfo() = runBlocking {
        server.enqueueJson(
            """
            {"st":0,"msg":"ok","data":{
              "accessToken":"access-1",
              "refreshToken":"refresh-1",
              "expiresIn":604800,
              "user":{"username":"tom","isAdmin":false}
            }}
            """.trimIndent(),
        )
        val store = InMemoryAuraSessionStore()
        val client = AuraApiClient(server.url("/").toString(), store)

        val session = client.login(
            Credentials("tom", "secret"),
            DeviceInfo(deviceId = "device-1", name = "Pixel", platform = "android", appVersion = "0.3.0"),
        )

        assertEquals("access-1", session.accessToken)
        assertEquals("refresh-1", session.refreshToken)
        assertEquals("tom", session.user.username)
        assertEquals("device-1", session.deviceId)
        assertEquals(session, store.load())
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/client/auth/login", request.path)
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"username\":\"tom\""))
        assertTrue(body.contains("\"deviceId\":\"device-1\""))
    }

    @Test
    fun refreshesTokenAndRetriesAuthorizedRequest() = runBlocking {
        server.enqueueJson(
            """
            {"st":401,"error":{"code":"token_expired","message":"expired"}}
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {"st":0,"msg":"ok","data":{
              "accessToken":"access-2",
              "refreshToken":"refresh-2",
              "expiresIn":604800,
              "user":{"username":"tom","isAdmin":false}
            }}
            """.trimIndent(),
        )
        server.enqueueJson(
            """
            {"st":0,"msg":"ok","data":{
              "jm":{"status":"linked","username":"tom","accountRequired":false,"capabilities":["favorites"]},
              "bika":{"status":"unlinked","accountRequired":true,"capabilities":[]},
              "copy":{"status":"linked","username":"copy-user","accountRequired":false,"capabilities":["favorites","commentsRead"]}
            }}
            """.trimIndent(),
        )
        val store = InMemoryAuraSessionStore()
        val client = AuraApiClient(server.url("/").toString(), store)
        store.save(
            app.aura.core.domain.AuraSession(
                accessToken = "access-1",
                refreshToken = "refresh-1",
                expiresAtEpochMillis = 1,
                user = app.aura.core.domain.AuraUser("tom"),
                deviceId = "device-1",
            ),
        )

        val accounts = client.upstreamAccounts()

        assertEquals(3, accounts.size)
        assertEquals(UpstreamLinkState.Linked, accounts[0].state)
        assertEquals(true, accounts[0].canFavorite)
        assertEquals(UpstreamLinkState.Linked, accounts[2].state)
        assertEquals(true, accounts[2].canComment)
        assertEquals(false, accounts[2].canCheckin)
        assertEquals("access-2", store.load()?.accessToken)
        assertEquals("/api/client/upstream-accounts", server.takeRequest().path)
        assertEquals("/api/client/auth/refresh", server.takeRequest().path)
        val retry = server.takeRequest()
        assertEquals("/api/client/upstream-accounts", retry.path)
        assertEquals("Bearer access-2", retry.getHeader("Authorization"))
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
