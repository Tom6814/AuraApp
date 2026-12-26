package app.aura.core.kernel

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraContextTest {

    private fun plugin(name: String, inject: Set<String> = emptySet(), body: suspend (PluginContext) -> Unit = {}): AuraPlugin {
        val deps = inject
        val pluginName = name
        return object : AuraPlugin {
            override val name = pluginName
            override val inject = deps
            override suspend fun apply(ctx: PluginContext) = body(ctx)
        }
    }

    @Test
    fun `service resolution walks parent chain`() = runBlocking {
        val root = AuraContext()
        val child = root.extend()
        root.provide(null, "theme", "paper")
        assertEquals("paper", child.service<String>("theme"))
    }

    @Test
    fun `inject waits instead of erroring`() = runBlocking {
        val ctx = AuraContext()
        val fiber = ctx.mount(plugin("needy", inject = setOf("tools")))
        assertEquals(FiberState.PENDING, fiber.state)
        ctx.provide(null, "tools", "registry")
        assertEquals(FiberState.ACTIVE, fiber.state)
    }

    @Test
    fun `dependency ordering is derived not manual`() = runBlocking {
        val ctx = AuraContext()
        val order = mutableListOf<String>()
        // 先挂依赖者再挂提供者，顺序应自动推导
        ctx.mount(plugin("consumer", inject = setOf("base")) {
            order += "consumer"
        })
        ctx.mount(plugin("provider") {
            it.provide("base", 1)
            order += "provider"
        })
        assertEquals(listOf("provider", "consumer"), order)
    }

    @Test
    fun `cascade unload when provider disappears`() = runBlocking {
        val ctx = AuraContext()
        val providerFiber = ctx.mount(plugin("provider") {
            it.provide("db", "connection")
        })
        val consumerFiber = ctx.mount(plugin("consumer", inject = setOf("db")))
        assertEquals(FiberState.ACTIVE, consumerFiber.state)
        ctx.unmount(providerFiber)
        // 依赖者级联卸载并回到等待
        assertEquals(FiberState.PENDING, consumerFiber.state)
        assertNull(ctx.service<Any>("db"))
    }

    @Test
    fun `effects unwind in reverse order on unload`() = runBlocking {
        val ctx = AuraContext()
        val log = mutableListOf<String>()
        val fiber = ctx.mount(plugin("p") {
            it.record(Effect { log += "first" })
            it.record(Effect { log += "second" })
            it.record(Effect { log += "third" })
        })
        ctx.unmount(fiber)
        assertEquals(listOf("third", "second", "first"), log)
    }

    @Test
    fun `emit broadcasts to all listeners`() = runBlocking {
        val ctx = AuraContext()
        val received = mutableListOf<String>()
        ctx.on(null, "chapter/opened") { payload -> received += "a:$payload" }
        ctx.on(null, "chapter/opened") { payload -> received += "b:$payload" }
        ctx.emit("chapter/opened", "ch7")
        assertEquals(listOf("a:ch7", "b:ch7"), received)
    }

    @Test
    fun `waterfall short circuits when listener vetoes`() = runBlocking {
        val ctx = AuraContext()
        ctx.onWaterfall(null, "reader/page-render") { payload, next ->
            if (payload == "bad") "vetoed" else next()
        }
        val viaChain = ctx.waterfall("reader/page-render", "bad") { "original" }
        assertEquals("vetoed", viaChain)
        val viaDefault = ctx.waterfall("reader/page-render", "good") { "original" }
        assertEquals("original", viaDefault)
    }

    @Test
    fun `waterfall layers wrap in registration order`() = runBlocking {
        val ctx = AuraContext()
        ctx.onWaterfall(null, "pipe") { payload, next -> "a(${next()})" }
        ctx.onWaterfall(null, "pipe") { payload, next -> "b(${next()})" }
        val result = ctx.waterfall("pipe", null) { "core" }
        assertEquals("a(b(core))", result)
    }

    @Test
    fun `listener registration is revoked when fiber unloads`() = runBlocking {
        val ctx = AuraContext()
        val received = mutableListOf<String>()
        val fiber = ctx.mount(plugin("listener") {
            it.on("evt") { received += "hit" }
        })
        ctx.emit("evt")
        assertEquals(1, received.size)
        ctx.unmount(fiber)
        ctx.emit("evt")
        assertEquals(1, received.size)
    }

    @Test
    fun `contribution registry adds and removes with effects`() = runBlocking {
        val registry = ContributionRegistry()
        val fiber = Fiber(plugin("p"), AuraContext())
        fiber.state = FiberState.ACTIVE
        val c = Contribution(
            slot = ContributionSlots.MENU_ENTRIES,
            id = "stats",
            pluginId = "p",
            payload = kotlinx.serialization.json.buildJsonObject {},
        )
        registry.contribute(fiber, c)
        assertEquals(1, registry.contributions(ContributionSlots.MENU_ENTRIES).size)
        fiber.disposeEffects()
        assertEquals(0, registry.contributions(ContributionSlots.MENU_ENTRIES).size)
    }
}
