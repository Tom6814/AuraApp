package app.aura.core.kernel

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 一切皆插件的内核上下文（借鉴 Cordis 设计）：
 * - 服务容器：服务占稳定的 key，按键解析而非 import 实现
 * - inject 依赖：未满足是等待而非错误；提供者卸载时依赖者级联卸载
 * - 事件总线：emit / waterfall / parallel / serial / bail 五种分发
 * - fiber 账本：插件注册的一切都是 effect，卸载时按逆序自动撤销
 */

fun interface Effect {
    fun dispose()
}

interface AuraPlugin {
    val name: String
    val inject: Set<String> get() = emptySet()
    suspend fun apply(ctx: PluginContext)
}

/** 插件视角的上下文：一切注册自动记账到自己的 fiber，无需手动传递。 */
class PluginContext(
    val context: AuraContext,
    internal val fiber: Fiber,
) {
    fun <T : Any> service(key: String): T? = context.service(key)
    fun <T : Any> requireService(key: String): T = context.requireService(key)
    fun hasService(key: String): Boolean = context.hasService(key)

    suspend fun provide(key: String, service: Any): Effect =
        context.provide(fiber, key, service)

    suspend fun on(event: String, listener: EventListener): Effect =
        context.on(fiber, event, listener)

    suspend fun onWaterfall(event: String, listener: WaterfallListener): Effect =
        context.onWaterfall(fiber, event, listener)

    suspend fun emit(event: String, payload: Any? = null) = context.emit(event, payload)

    fun record(effect: Effect) = fiber.record(effect)
}

enum class FiberState { PENDING, LOADING, ACTIVE, UNLOADING, DISPOSED }

class Fiber(
    val plugin: AuraPlugin,
    val context: AuraContext,
) {
    @Volatile
    var state: FiberState = FiberState.PENDING
        internal set

    internal val effects = mutableListOf<Effect>()
    internal val providesKeys = mutableSetOf<String>()
    internal var failedGeneration = -1L

    val active: Boolean get() = state == FiberState.ACTIVE

    /** 记账：插件内一切注册都必须走这里，卸载时逆序撤销。 */
    fun record(effect: Effect) {
        synchronized(effects) {
            if (state == FiberState.ACTIVE || state == FiberState.LOADING) {
                effects += effect
            } else {
                effect.dispose()
            }
        }
    }

    internal fun disposeEffects() {
        val copy = synchronized(effects) {
            val list = effects.toList()
            effects.clear()
            list
        }
        copy.asReversed().forEach { effect ->
            runCatching { effect.dispose() }
        }
    }
}

typealias EventListener = suspend (Any?) -> Unit

/** waterfall 监听器：环绕式中间件，不调 next() 即否决/短路。 */
typealias WaterfallListener = suspend (payload: Any?, next: suspend () -> Any?) -> Any?

class AuraContext internal constructor(
    private val parent: AuraContext?,
) {
    constructor() : this(null)

    private val mutex = Mutex()
    private val services = mutableMapOf<String, Any>()
    private val fibers = mutableListOf<Fiber>()
    private val listeners = mutableMapOf<String, MutableList<Pair<Fiber?, EventListener>>>()
    private val waterfallListeners = mutableMapOf<String, MutableList<Pair<Fiber?, WaterfallListener>>>()
    private val changeListeners = mutableListOf<suspend () -> Unit>()

    // ---------- 服务容器 ----------

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> service(key: String): T? {
        synchronized(services) {
            services[key]?.let { return it as T }
        }
        return parent?.service(key)
    }

    fun <T : Any> requireService(key: String): T {
        return service(key) ?: error("服务 $key 尚未注册")
    }

    fun hasService(key: String): Boolean = service<Any>(key) != null

    /** 注册服务。返回的 effect 撤销时服务摘除，依赖者级联卸载。 */
    suspend fun provide(fiber: Fiber?, key: String, service: Any): Effect {
        serviceGeneration++
        synchronized(services) { services[key] = service }
        fiber?.providesKeys?.add(key)
        val effect = Effect {
            synchronized(services) {
                if (services[key] === service) services.remove(key)
            }
        }
        fiber?.record(effect)
        resolveFibers()
        return effect
    }

    // ---------- fiber 账本 ----------

    fun recordEffect(fiber: Fiber?, effect: Effect) {
        fiber?.record(effect)
    }

    // ---------- 事件总线 ----------

    suspend fun on(fiber: Fiber?, event: String, listener: EventListener): Effect {
        val pair = fiber to listener
        synchronized(listeners) {
            listeners.getOrPut(event) { mutableListOf() }.add(pair)
        }
        val effect = Effect {
            synchronized(listeners) {
                listeners[event]?.remove(pair)
            }
        }
        fiber?.record(effect)
        return effect
    }

    suspend fun onWaterfall(fiber: Fiber?, event: String, listener: WaterfallListener): Effect {
        val pair = fiber to listener
        synchronized(waterfallListeners) {
            waterfallListeners.getOrPut(event) { mutableListOf() }.add(pair)
        }
        val effect = Effect {
            synchronized(waterfallListeners) {
                waterfallListeners[event]?.remove(pair)
            }
        }
        fiber?.record(effect)
        return effect
    }

    /** 广播：不等待。 */
    suspend fun emit(event: String, payload: Any? = null) {
        val snapshot = synchronized(listeners) {
            listeners[event]?.toList().orEmpty()
        }
        snapshot.forEach { (_, listener) ->
            runCatching { listener(payload) }
        }
    }

    /** 可拦截中间件链：监听器环绕执行，可短路否决。finalHandler 是内核默认行为。 */
    suspend fun waterfall(event: String, payload: Any? = null, finalHandler: suspend () -> Any?): Any? {
        val snapshot = synchronized(waterfallListeners) {
            waterfallListeners[event]?.toList().orEmpty()
        }
        var chain: suspend () -> Any? = finalHandler
        snapshot.asReversed().forEach { (_, listener) ->
            val downstream = chain
            chain = { listener(payload, downstream) }
        }
        return chain()
    }

    /** 顺序执行直到有人返回非 null 拍板。 */
    suspend fun bail(event: String, payload: Any? = null): Any? {
        val snapshot = synchronized(listeners) {
            listeners[event]?.toList().orEmpty()
        }
        // bail 用普通监听器无法实现返回值，走 waterfall 短路语义
        val wf = synchronized(waterfallListeners) {
            waterfallListeners[event]?.toList().orEmpty()
        }
        for ((_, listener) in wf) {
            val result = listener(payload) { null }
            if (result != null) return result
        }
        snapshot.forEach { (_, listener) -> runCatching { listener(payload) } }
        return null
    }

    // ---------- 插件挂载与依赖解析 ----------

    suspend fun mount(plugin: AuraPlugin): Fiber {
        val fiber = Fiber(plugin, this)
        synchronized(fibers) { fibers += fiber }
        resolveFibers()
        return fiber
    }

    suspend fun unmount(fiber: Fiber) {
        unloadFiber(fiber)
        synchronized(fibers) { fibers -= fiber }
    }

    private suspend fun unloadFiber(fiber: Fiber) {
        if (fiber.state == FiberState.DISPOSED || fiber.state == FiberState.UNLOADING) return
        fiber.state = FiberState.UNLOADING
        fiber.disposeEffects()
        fiber.state = FiberState.DISPOSED
        // 级联：依赖此 fiber 提供的服务的插件一并卸载
        val dependents = synchronized(fibers) {
            fibers.filter { other ->
                other.state == FiberState.ACTIVE &&
                    other.plugin.inject.any { key -> key in fiber.providesKeys }
            }
        }
        dependents.forEach { dependent ->
            unloadFiber(dependent)
            dependent.state = FiberState.PENDING
        }
    }

    private var resolving = false
    private var resolveDirty = false
    private var serviceGeneration = 0L

    /** 依赖解析：满足 inject 的 PENDING fiber 启动；不满足的保持等待（不是错误）。
     *  插件 apply 内部注册服务会触发重入——重入只标记脏，由外层循环统一收尾，
     *  保证提供者的 apply 完整跑完后再启动依赖者。 */
    private suspend fun resolveFibers() {
        if (resolving) {
            resolveDirty = true
            return
        }
        resolving = true
        try {
            while (true) {
                resolveDirty = false
                val ready = synchronized(fibers) {
                    fibers.filter { fiber ->
                        fiber.state == FiberState.PENDING &&
                            fiber.failedGeneration != serviceGeneration &&
                            fiber.plugin.inject.all { key -> hasService(key) }
                    }
                }
                if (ready.isEmpty() && !resolveDirty) return
                ready.forEach { fiber ->
                    fiber.state = FiberState.LOADING
                    runCatching {
                        fiber.plugin.apply(PluginContext(this, fiber))
                        if (fiber.state == FiberState.LOADING) {
                            fiber.state = FiberState.ACTIVE
                        }
                    }.onFailure {
                        fiber.failedGeneration = serviceGeneration
                        fiber.state = FiberState.PENDING
                    }
                }
            }
        } finally {
            resolving = false
        }
    }

    suspend fun start() {
        resolveFibers()
    }

    fun fibers(): List<Fiber> = synchronized(fibers) { fibers.toList() }

    /** 派生子上下文：原型继承父级服务，注册不影响父级。 */
    fun extend(): AuraContext = AuraContext(this)
}
