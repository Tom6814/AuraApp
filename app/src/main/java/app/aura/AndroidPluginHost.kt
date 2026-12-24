package app.aura

import android.content.Context
import app.aura.core.plugin.InstalledPlugin
import app.aura.core.plugin.PluginHost
import app.aura.core.plugin.PluginInstallResult
import app.aura.core.plugin.PluginManifest
import app.aura.core.plugin.PluginPermission
import app.aura.core.plugin.PluginRuntime
import app.aura.core.plugin.PluginType

class AndroidPluginHost(
    context: Context,
) : PluginHost {
    private val preferences = context.applicationContext.getSharedPreferences("aura_launch", Context.MODE_PRIVATE)

    override suspend fun install(packageBytes: ByteArray): PluginInstallResult {
        return PluginInstallResult.Failure("第三方 JS/WASM 插件安装器还在接入中；当前版本先开放内建插件管理")
    }

    override suspend fun enable(pluginId: String) {
        if (pluginId == WATERMARK_PLUGIN_ID) {
            preferences.edit().putBoolean("watermark_removal_enabled", true).apply()
        }
    }

    override suspend fun disable(pluginId: String) {
        if (pluginId == WATERMARK_PLUGIN_ID) {
            preferences.edit().putBoolean("watermark_removal_enabled", false).apply()
        }
    }

    override suspend fun uninstall(pluginId: String, deleteData: Boolean) {
        if (pluginId == WATERMARK_PLUGIN_ID) {
            disable(pluginId)
        }
    }

    override suspend fun installed(): List<InstalledPlugin> {
        return listOf(
            InstalledPlugin(
                manifest = watermarkManifest(),
                enabled = preferences.getBoolean("watermark_removal_enabled", false),
                grantedPermissions = watermarkManifest().permissions,
                builtIn = true,
                removable = false,
            ),
        )
    }

    companion object {
        const val WATERMARK_PLUGIN_ID = "builtin.jm-watermark-cleaner"

        fun watermarkManifest(): PluginManifest {
            return PluginManifest(
                id = WATERMARK_PLUGIN_ID,
                name = "JM 水印清理",
                version = "0.1.0",
                type = PluginType.ImageProcessor,
                runtime = PluginRuntime.HostBuiltIn,
                hostApi = "2026.1",
                publisher = "Aura",
                permissions = setOf(
                    PluginPermission.ImageProcess,
                    PluginPermission.ModelLocal,
                ),
            )
        }
    }
}
