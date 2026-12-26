package app.aura.core.plugin

interface PluginHost {
    suspend fun install(packageBytes: ByteArray): PluginInstallResult
    suspend fun enable(pluginId: String)
    suspend fun disable(pluginId: String)
    suspend fun uninstall(pluginId: String, deleteData: Boolean)
    suspend fun installed(): List<InstalledPlugin>
}

data class InstalledPlugin(
    val manifest: PluginManifest,
    val enabled: Boolean,
    val grantedPermissions: Set<PluginPermission>,
    val builtIn: Boolean = false,
    val removable: Boolean = true,
)

sealed interface PluginInstallResult {
    data class Success(val plugin: InstalledPlugin) : PluginInstallResult
    data class Failure(val reason: String) : PluginInstallResult
}
