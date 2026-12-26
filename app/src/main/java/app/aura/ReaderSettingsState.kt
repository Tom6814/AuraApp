package app.aura

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import app.aura.core.domain.ReaderSettings

/**
 * 阅读器运行时设置的全局可观察状态。
 * 插件与 AI 补丁修改后立即反映到打开中的阅读器；持久化走 LocalLibraryStore 同一组 prefs。
 */
object ReaderSettingsState {
    val pageMode = mutableStateOf("webtoon")
    val volumeKeysEnabled = mutableStateOf(false)

    fun initialize(context: Context) {
        val prefs = context.getSharedPreferences("aura_library", Context.MODE_PRIVATE)
        pageMode.value = prefs.getString("reader_page_mode", "webtoon") ?: "webtoon"
        volumeKeysEnabled.value = prefs.getBoolean("reader_volume_keys", false)
    }

    fun setPageMode(context: Context, mode: String) {
        if (mode !in setOf("webtoon", "ltr", "rtl")) return
        pageMode.value = mode
        context.getSharedPreferences("aura_library", Context.MODE_PRIVATE).edit()
            .putString("reader_page_mode", mode).apply()
    }

    fun setVolumeKeysEnabled(context: Context, enabled: Boolean) {
        volumeKeysEnabled.value = enabled
        context.getSharedPreferences("aura_library", Context.MODE_PRIVATE).edit()
            .putBoolean("reader_volume_keys", enabled).apply()
    }
}
