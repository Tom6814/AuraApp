package app.aura.core.provider.aura

import app.aura.core.domain.ClientMode
import app.aura.core.domain.ProviderCapabilities
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AuraProviderFactoryTest {
    @Test
    fun auraModeExposesControlPlaneAndAuraCapabilities() = runBlocking {
        val bundle = AuraProviderFactory("https://aura.example").create()

        assertEquals(ClientMode.Aura, bundle.mode)
        assertNotNull(bundle.aura)
        assertEquals(ProviderCapabilities.Aura, bundle.catalog.capabilities())
    }

    @Test
    fun auraCatalogDelegatesToSharedLocalDataPlane() = runBlocking {
        val bundle = AuraProviderFactory("https://aura.example").create()

        try {
            bundle.catalog.search(app.aura.core.domain.ContentSource.Jm, "test", 1)
            fail("catalog search should still be an unimplemented data-plane call")
        } catch (error: UnsupportedOperationException) {
            assertTrue(error.message.orEmpty().contains("local JM/Bika search"))
        }
    }
}
