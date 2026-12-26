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

}
