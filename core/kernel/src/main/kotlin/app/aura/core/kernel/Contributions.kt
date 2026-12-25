package app.aura.core.kernel

import kotlinx.serialization.json.JsonObject

/**
 * 贡献点注册表：界面位置是插槽，插件声明式注册。
 * 宿主每个界面只写一次「渲染此插槽全部注册项」，新能力零接线。
 */
object ContributionSlots {
    const val PAGES = "aura.pages"
    const val MENU_ENTRIES = "aura.menuEntries"
    const val HOME_SECTIONS = "aura.homeSections"
    const val DETAIL_MODULES = "aura.detailModules"
    const val READER_ACTIONS = "aura.readerActions"
    const val DOCK_ENTRIES = "aura.dockEntries"
    const val SETTINGS_SECTIONS = "aura.settingsSections"
    const val SOURCES = "aura.sources"
}

data class Contribution(
    val slot: String,
    val id: String,
    val pluginId: String,
    val payload: JsonObject,
    /** 排序权重，小的在前。 */
    val order: Int = 100,
)

class ContributionRegistry {
    private val slots = mutableMapOf<String, MutableList<Contribution>>()
    private val listeners = mutableMapOf<String, MutableList<() -> Unit>>()

    fun contribute(fiber: Fiber?, contribution: Contribution): Effect {
        synchronized(slots) {
            slots.getOrPut(contribution.slot) { mutableListOf() }.add(contribution)
        }
        notifySlot(contribution.slot)
        val effect = Effect {
            synchronized(slots) {
                slots[contribution.slot]?.removeAll { it === contribution }
            }
            notifySlot(contribution.slot)
        }
        fiber?.record(effect)
        return effect
    }

    fun contributions(slot: String): List<Contribution> {
        return synchronized(slots) {
            slots[slot]?.sortedBy { it.order }.orEmpty()
        }
    }

    /** Compose 集成用：界面订阅插槽变化。纯 Kotlin 不依赖 Compose。 */
    fun addSlotListener(slot: String, listener: () -> Unit): Effect {
        synchronized(listeners) {
            listeners.getOrPut(slot) { mutableListOf() }.add(listener)
        }
        return Effect {
            synchronized(listeners) {
                listeners[slot]?.remove(listener)
            }
        }
    }

    private fun notifySlot(slot: String) {
        val snapshot = synchronized(listeners) {
            listeners[slot]?.toList().orEmpty()
        }
        snapshot.forEach { runCatching { it() } }
    }
}
