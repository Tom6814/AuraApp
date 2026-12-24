package app.aura.core.provider.local

import app.aura.core.domain.ClientMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalProviderFactoryTest {
    @Test
    fun localModeHasNoAuraControlPlane() = runBlocking {
        val bundle = LocalProviderFactory().create()

        assertEquals(ClientMode.Local, bundle.mode)
        assertNull(bundle.aura)
    }
}
