package app.aura.core.kernel

import java.util.concurrent.ConcurrentHashMap

/**
 * 页面实现可替换注册表：
 * 内建页面（首页/详情/阅读器等）在内核注册为默认实现；
 * 插件可注册同 key 的实现顶替（order 大者胜），卸载自动撤销、原生实现恢复。
 * factory 类型擦除为 Any——宿主侧强转为自己约定的 composable 签名。
 */
class PageOverrideRegistry {
    private val overrides = ConcurrentHashMap<String, MutableList<Entry>>()
    private val listeners = mutableListOf<(String) -> Unit>()

    data class Entry(
        val pluginId: String,
        val factory: Any,
        val order: Int,
    )

    @Synchronized
    fun register(fiber: Fiber?, pageKey: String, pluginId: String, factory: Any, order: Int = 100): Effect {
        val list = overrides.getOrPut(pageKey) { mutableListOf() }
        val entry = Entry(pluginId, factory, order)
        list.add(entry)
        notifyChanged(pageKey)
        val effect = Effect {
            synchronized(this) {
                overrides[pageKey]?.remove(entry)
                if (overrides[pageKey]?.isEmpty() == true) overrides.remove(pageKey)
            }
            notifyChanged(pageKey)
        }
        fiber?.record(effect)
        return effect
    }

    /** 当前生效的替换实现（order 最大者）；无替换时 null——宿主回退到内建原生实现。 */
    fun activeOverride(pageKey: String): Any? {
        return overrides[pageKey]?.maxByOrNull { it.order }?.factory
    }

    fun addListener(listener: (String) -> Unit): Effect {
        synchronized(listeners) { listeners.add(listener) }
        return Effect { synchronized(listeners) { listeners.remove(listener) } }
    }

    private fun notifyChanged(pageKey: String) {
        val snapshot = synchronized(listeners) { listeners.toList() }
        snapshot.forEach { it(pageKey) }
    }
}
