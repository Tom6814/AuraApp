package app.aura.core.plugin

enum class PluginType {
    Theme,
    Layout,
    Source,
    Feature,
    AiTool,
    Script,
    ImageProcessor
}

enum class PluginRuntime {
    Declarative,
    JavaScript,
    Wasm,
    HostBuiltIn
}

enum class PluginPermission(val risk: PluginRisk) {
    Network(PluginRisk.Medium),
    NetworkAnyHost(PluginRisk.High),
    StorageRead(PluginRisk.Medium),
    StorageWrite(PluginRisk.Medium),
    SourceRegister(PluginRisk.Low),
    UiContribute(PluginRisk.Low),
    ReaderActions(PluginRisk.Medium),
    DownloadControl(PluginRisk.High),
    ImageProcess(PluginRisk.High),
    ModelLocal(PluginRisk.Medium),
    LibraryRead(PluginRisk.High),
    LibraryWrite(PluginRisk.High),
    AccountRead(PluginRisk.High),
    AccountUse(PluginRisk.Critical),
    AiTools(PluginRisk.High),
    AiWriteActions(PluginRisk.Critical),
    SystemNotifications(PluginRisk.Low)
}

enum class PluginRisk {
    Low,
    Medium,
    High,
    Critical
}

data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val type: PluginType,
    val runtime: PluginRuntime = PluginRuntime.Declarative,
    val hostApi: String,
    val minAppVersion: String? = null,
    val publisher: String? = null,
    val homepage: String? = null,
    val entry: String? = null,
    val permissions: Set<PluginPermission> = emptySet(),
    val metadata: Map<String, String> = emptyMap(),
    val signature: String? = null,
) {
    val highestRisk: PluginRisk
        get() = permissions.maxOfOrNull { it.risk } ?: PluginRisk.Low
}
