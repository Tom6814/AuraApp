package app.aura.core.kernel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlinx.coroutines.runBlocking

class PageOverrideTest {
    @Test
    fun `override replaces and unload restores`() = runBlocking {
        val context = AuraContext()
        val registry = PageOverrideRegistry()
        assertNull(registry.activeOverride("reader"))

        val fiber = context.mount(object : AuraPlugin {
            override val name = "custom-reader"
            override suspend fun apply(ctx: PluginContext) {
                ctx.record(registry.register(null, "reader", name, factory = "custom-impl"))
            }
        })
        context.start()
        assertEquals("custom-impl", registry.activeOverride("reader"))

        context.unmount(fiber)
        assertNull(registry.activeOverride("reader"))
    }

    @Test
    fun `higher order wins`() {
        val registry = PageOverrideRegistry()
        registry.register(null, "detail", "a", factory = "impl-a", order = 100)
        registry.register(null, "detail", "b", factory = "impl-b", order = 200)
        assertEquals("impl-b", registry.activeOverride("detail"))
    }

    @Test
    fun `disposing higher order falls back to lower`() {
        val registry = PageOverrideRegistry()
        registry.register(null, "detail", "a", factory = "impl-a", order = 100)
        val high = registry.register(null, "detail", "b", factory = "impl-b", order = 200)
        high.dispose()
        assertEquals("impl-a", registry.activeOverride("detail"))
    }
}
