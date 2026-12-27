package app.aura

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * L2 布局配置的基础版：声明式数据 + 运行时应用。
 * 之后插件与 AI 补丁会通过同一套数据结构调整界面。
 */
object LayoutConfig {
    val homeHiddenSections = mutableStateOf<Set<String>>(emptySet())
    val dockOrder = mutableStateOf(listOf("browse", "library", "downloads"))
    val dockHiddenKeys = mutableStateOf(setOf<String>())
    val knownHomeSections = mutableStateOf<Set<String>>(emptySet())
    val detailHideDescription = mutableStateOf(false)
    val detailHideComments = mutableStateOf(false)
    val readerFullscreenHint = mutableStateOf(true)

    fun initialize(context: Context) {
        val prefs = context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
        homeHiddenSections.value = prefs.getStringSet("home_hidden_sections", emptySet()).orEmpty()
        knownHomeSections.value = prefs.getStringSet("known_home_sections", emptySet()).orEmpty()
        detailHideDescription.value = prefs.getBoolean("detail_hide_description", false)
        detailHideComments.value = prefs.getBoolean("detail_hide_comments", false)
        dockOrder.value = prefs.getString("dock_order", null)
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?: listOf("browse", "library", "downloads")
        dockHiddenKeys.value = prefs.getStringSet("dock_hidden_keys", emptySet()).orEmpty()
        loadDetailSections(context)
        loadReaderSections(context)
    }

    fun moveDockKey(context: Context, key: String, delta: Int) {
        val prefs = context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
        val order = dockOrder.value.toMutableList()
        val index = order.indexOf(key)
        val target = index + delta
        if (index < 0 || target !in order.indices) return
        order.removeAt(index)
        order.add(target, key)
        dockOrder.value = order
        prefs.edit().putString("dock_order", order.joinToString(",")).apply()
    }

    fun setDockOrder(context: Context, keys: List<String>) {
        val prefs = context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
        val merged = keys.filter { it.isNotBlank() }.toMutableList()
        // 保留未提及的既有键在尾部——AI 给 partial 列表时不丢项
        dockOrder.value.forEach { if (it !in merged) merged.add(it) }
        dockOrder.value = merged
        prefs.edit().putString("dock_order", merged.joinToString(",")).apply()
    }

    fun setDockOrderExact(context: Context, keys: List<String>) {
        val prefs = context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
        dockOrder.value = keys
        prefs.edit().putString("dock_order", keys.joinToString(",")).apply()
    }

    fun setDockHiddenExact(context: Context, keys: Set<String>) {
        val prefs = context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
        dockHiddenKeys.value = keys
        prefs.edit().putStringSet("dock_hidden_keys", keys).apply()
    }

    fun ensureDockKeys(context: Context, keys: List<String>) {
        val prefs = context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
        val order = dockOrder.value.toMutableList()
        var changed = false
        keys.forEach { key ->
            if (key !in order) {
                order.add(key)
                changed = true
            }
        }
        if (changed) {
            dockOrder.value = order
            prefs.edit().putString("dock_order", order.joinToString(",")).apply()
        }
    }

    fun setDockKeyHidden(context: Context, key: String, hidden: Boolean) {
        val prefs = context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
        val updated = if (hidden) dockHiddenKeys.value + key else dockHiddenKeys.value - key
        dockHiddenKeys.value = updated
        prefs.edit().putStringSet("dock_hidden_keys", updated).apply()
    }

    fun recordHomeSections(context: Context, titles: List<String>) {
        if (titles.isEmpty()) return
        val merged = knownHomeSections.value + titles.toSet()
        if (merged != knownHomeSections.value) {
            knownHomeSections.value = merged
            context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
                .edit()
                .putStringSet("known_home_sections", merged)
                .apply()
        }
    }

    fun setHomeSectionHidden(context: Context, title: String, hidden: Boolean) {
        val updated = if (hidden) homeHiddenSections.value + title else homeHiddenSections.value - title
        homeHiddenSections.value = updated
        prefs(context).edit().putStringSet("home_hidden_sections", updated).apply()
    }

    fun setDetailHideDescription(context: Context, hidden: Boolean) {
        detailHideDescription.value = hidden
        prefs(context).edit().putBoolean("detail_hide_description", hidden).apply()
    }

    fun setDetailHideComments(context: Context, hidden: Boolean) {
        detailHideComments.value = hidden
        prefs(context).edit().putBoolean("detail_hide_comments", hidden).apply()
    }

    // ---- 详情页区块注册表：五个内建区块 + 插件模块，全部可排序/可显隐 ----
    // 这是"AI 像改 HTML 一样改页面"的第一块试验田
    val detailSectionOrder = mutableStateOf(listOf("info", "description", "actions", "chapters", "comments", "plugins"))
    val detailHiddenSections = mutableStateOf(setOf<String>())

    fun loadDetailSections(context: Context) {
        val stored = prefs(context).getString("detail_section_order", null)
        if (!stored.isNullOrBlank()) {
            val parsed = stored.split(",").filter { it.isNotBlank() }
            if (parsed.isNotEmpty()) {
                // 兜底：缺漏的内建区块补到末尾，防配置残缺丢功能
                val builtins = listOf("info", "description", "actions", "chapters", "comments", "plugins")
                detailSectionOrder.value = parsed + builtins.filter { it !in parsed }
            }
        }
        detailHiddenSections.value = prefs(context).getStringSet("detail_hidden_sections", emptySet()) ?: emptySet()
    }

    fun setDetailSectionOrder(context: Context, order: List<String>) {
        detailSectionOrder.value = order
        prefs(context).edit().putString("detail_section_order", order.joinToString(",")).apply()
    }

    fun setDetailSectionHidden(context: Context, section: String, hidden: Boolean) {
        val updated = if (hidden) detailHiddenSections.value + section else detailHiddenSections.value - section
        detailHiddenSections.value = updated
        prefs(context).edit().putStringSet("detail_hidden_sections", updated).apply()
    }

    // ---- 阅读器 toolbar 区块：pluginActions（插件动作行）/chapterNav（章节导航行） ----
    val readerSectionOrder = mutableStateOf(listOf("pluginActions", "chapterNav"))
    val readerHiddenSections = mutableStateOf(setOf<String>())

    fun loadReaderSections(context: Context) {
        val stored = prefs(context).getString("reader_section_order", null)
        if (!stored.isNullOrBlank()) {
            val parsed = stored.split(",").filter { it.isNotBlank() }
            if (parsed.isNotEmpty()) {
                val builtins = listOf("pluginActions", "chapterNav")
                readerSectionOrder.value = parsed + builtins.filter { it !in parsed }
            }
        }
        readerHiddenSections.value = prefs(context).getStringSet("reader_hidden_sections", emptySet()) ?: emptySet()
    }

    fun setReaderSectionOrder(context: Context, order: List<String>) {
        readerSectionOrder.value = order
        prefs(context).edit().putString("reader_section_order", order.joinToString(",")).apply()
    }

    fun setReaderSectionHidden(context: Context, section: String, hidden: Boolean) {
        val updated = if (hidden) readerHiddenSections.value + section else readerHiddenSections.value - section
        readerHiddenSections.value = updated
        prefs(context).edit().putStringSet("reader_hidden_sections", updated).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
}
