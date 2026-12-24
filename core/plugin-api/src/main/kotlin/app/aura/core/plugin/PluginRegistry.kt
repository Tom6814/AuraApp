package app.aura.core.plugin

interface AuraPlugin {
    val manifest: PluginManifest
    fun register(registry: PluginRegistry)
}

interface PluginRegistry {
    fun registerRoute(route: RouteContribution)
    fun registerSettingsSection(section: SettingsContribution)
    fun registerReaderAction(action: ReaderActionContribution)
    fun registerSourceProvider(provider: SourceProviderContribution)
    fun registerAiTool(tool: AiToolContribution)
    fun registerTheme(theme: ThemeContribution)
}

interface PluginContribution {
    val id: String
}

interface RouteContribution : PluginContribution {
    val path: String
}

interface SettingsContribution : PluginContribution {
    val title: String
}

interface ReaderActionContribution : PluginContribution {
    val title: String
}

interface SourceProviderContribution : PluginContribution {
    val displayName: String
}

interface AiToolContribution : PluginContribution {
    val description: String
    val writeOperation: Boolean
}

interface ThemeContribution : PluginContribution {
    val displayName: String
}
