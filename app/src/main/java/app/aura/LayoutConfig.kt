package app.aura

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/**
 * L2 布局配置的基础版：声明式数据 + 运行时应用。
 * 之后插件与 AI 补丁会通过同一套数据结构调整界面。
 */
object LayoutConfig {
    val homeHiddenSections = mutableStateOf<Set<String>>(emptySet())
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

    private fun prefs(context: Context) =
        context.getSharedPreferences("aura_layout", Context.MODE_PRIVATE)
}
