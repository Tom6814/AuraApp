package app.aura

import android.content.Context
import app.aura.core.plugin.InstalledPlugin
import app.aura.core.plugin.PluginHost
import app.aura.core.plugin.PluginInstallResult
import app.aura.core.plugin.PluginManifest
import app.aura.core.plugin.PluginPermission
import app.aura.core.plugin.PluginRuntime
import app.aura.core.plugin.PluginType
import app.aura.ui.theme.AuraThemePreset
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class AndroidPluginHost(
    context: Context,
) : PluginHost {
    private val preferences = context.applicationContext.getSharedPreferences("aura_launch", Context.MODE_PRIVATE)

    override suspend fun install(packageBytes: ByteArray): PluginInstallResult {
        if (packageBytes.size > MAX_PACKAGE_BYTES) {
            return PluginInstallResult.Failure("插件包超过 512 KiB 限制")
        }
        return runCatching {
            val manifestText = extractManifestText(packageBytes)
                ?: return PluginInstallResult.Failure("没有找到 plugin.json；当前支持 JSON 或 ZIP 插件包")
            val root = Json.parseToJsonElement(manifestText).jsonObject
            val plugin = parseThemePlugin(root)
            storeThemePlugin(plugin, manifestText)
            PluginInstallResult.Success(plugin.installed(enabled = false))
        }.getOrElse { error ->
            PluginInstallResult.Failure(error.message ?: "插件包解析失败")
        }
    }

    override suspend fun enable(pluginId: String) {
        if (pluginId == WATERMARK_PLUGIN_ID) {
            preferences.edit().putBoolean("watermark_removal_enabled", true).apply()
            return
        }
        val plugin = loadThemePlugin(pluginId) ?: return
        val color = plugin.primaryColor
        preferences.edit()
            .putString("theme_preset", AuraThemePreset.Custom.name)
            .putLong("theme_custom_primary", color)
            .putString("theme_custom_light", encodeOverrides(plugin.lightOverrides))
            .putString("theme_custom_dark", encodeOverrides(plugin.darkOverrides))
            .putLong("theme_custom_overrides_for", color)
            .apply()
    }

    override suspend fun disable(pluginId: String) {
        if (pluginId == WATERMARK_PLUGIN_ID) {
            preferences.edit().putBoolean("watermark_removal_enabled", false).apply()
            return
        }
        val plugin = loadThemePlugin(pluginId) ?: return
        if (isThemePluginActive(plugin)) {
            preferences.edit().putString("theme_preset", AuraThemePreset.Paper.name).apply()
        }
    }

    override suspend fun uninstall(pluginId: String, deleteData: Boolean) {
        if (pluginId == WATERMARK_PLUGIN_ID) {
            disable(pluginId)
            return
        }
        val plugin = loadThemePlugin(pluginId)
        if (plugin != null && isThemePluginActive(plugin)) {
            disable(pluginId)
        }
        val ids = themePluginIds().filterNot { it == pluginId }
        preferences.edit()
            .putString(THEME_PLUGIN_INDEX_KEY, JsonArray(ids.map { JsonPrimitive(it) }).toString())
            .remove(themePluginKey(pluginId))
            .apply()
    }

    override suspend fun installed(): List<InstalledPlugin> {
        val themes = themePluginIds().mapNotNull(::loadThemePlugin).map { plugin ->
            plugin.installed(enabled = isThemePluginActive(plugin))
        }
        return listOf(
            InstalledPlugin(
                manifest = watermarkManifest(),
                enabled = preferences.getBoolean("watermark_removal_enabled", false),
                grantedPermissions = watermarkManifest().permissions,
                builtIn = true,
                removable = false,
            ),
        ) + themes
    }

    private fun parseThemePlugin(root: JsonObject): ThemePluginPackage {
        if (root.string("format") != THEME_FORMAT) {
            throw IllegalArgumentException("插件 format 必须是 $THEME_FORMAT")
        }
        if (!root.string("type").equals(PluginType.Theme.name, ignoreCase = true)) {
            throw IllegalArgumentException("当前安装器先支持 Theme 类型插件")
        }
        if (!root.string("runtime").equals(PluginRuntime.Declarative.name, ignoreCase = true)) {
            throw IllegalArgumentException("皮肤插件必须使用 Declarative 运行时")
        }
        if (root.string("hostApi") != "2026.1") {
            throw IllegalArgumentException("插件 hostApi 与当前 App 不兼容")
        }
        val id = root.string("id")
        if (!PLUGIN_ID_REGEX.matches(id)) {
            throw IllegalArgumentException("插件 id 只能使用小写字母、数字、点、下划线和短横线")
        }
        if (id == WATERMARK_PLUGIN_ID) {
            throw IllegalArgumentException("插件 id 与内建插件冲突")
        }
        val name = root.string("name")
        val version = root.string("version")
        if (name.isBlank() || version.isBlank()) {
            throw IllegalArgumentException("插件缺少 name 或 version")
        }
        val theme = root["theme"] as? JsonObject
            ?: throw IllegalArgumentException("皮肤插件缺少 theme 对象")
        val primaryColor = parseColor(theme.string("primary"))
            ?: throw IllegalArgumentException("theme.primary 必须是 #RRGGBB 颜色")
        val permissions = ((root["permissions"] as? JsonArray).orEmpty()).mapNotNull { element ->
            val value = (element as? JsonPrimitive)?.contentOrNull
            PluginPermission.entries.firstOrNull { permission -> permission.name.equals(value.orEmpty(), ignoreCase = true) }
        }.toSet()
        if ((permissions - setOf(PluginPermission.UiContribute)).isNotEmpty()) {
            throw IllegalArgumentException("皮肤插件只能声明 UiContribute 权限")
        }
        val lightOverrides = parseOverrides(theme["light"] as? JsonObject)
        val darkOverrides = parseOverrides(theme["dark"] as? JsonObject)
        return ThemePluginPackage(
            manifest = PluginManifest(
                id = id,
                name = name,
                version = version,
                type = PluginType.Theme,
                runtime = PluginRuntime.Declarative,
                hostApi = "2026.1",
                publisher = root.string("publisher").ifBlank { null },
                homepage = root.string("homepage").ifBlank { null },
                entry = root.string("entry").ifBlank { null },
                permissions = permissions,
                metadata = mapOf("primaryColor" to primaryColor.toString()),
            ),
            primaryColor = primaryColor,
            lightOverrides = lightOverrides,
            darkOverrides = darkOverrides,
        )
    }

    private fun parseOverrides(obj: JsonObject?): Map<String, Long> {
        if (obj == null) {
            return emptyMap()
        }
        if (obj.size > 16) {
            throw IllegalArgumentException("主题覆盖颜色过多")
        }
        return obj.entries.mapNotNull { (role, element) ->
            if (role !in THEME_ROLES) {
                return@mapNotNull null
            }
            val raw = (element as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val color = parseColor(raw)
                ?: throw IllegalArgumentException("theme 覆盖颜色 $role 必须是 #RRGGBB")
            role to color
        }.toMap()
    }

    private fun encodeOverrides(overrides: Map<String, Long>): String {
        val obj = JsonObject(
            overrides.mapValues { (_, color) ->
                JsonPrimitive("%06X".format(color and 0xFFFFFF))
            },
        )
        return obj.toString()
    }


    private fun extractManifestText(packageBytes: ByteArray): String? {
        val directText = runCatching { packageBytes.decodeToString() }.getOrNull()
        if (directText?.trimStart()?.startsWith("{") == true) {
            return directText
        }
        ZipInputStream(ByteArrayInputStream(packageBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) {
                    continue
                }
                val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                if (normalizedName == "plugin.json" || normalizedName.endsWith("/plugin.json")) {
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) {
                            break
                        }
                        total += count
                        if (total > MAX_MANIFEST_BYTES) {
                            throw IllegalArgumentException("plugin.json 超过 128 KiB 限制")
                        }
                        output.write(buffer, 0, count)
                    }
                    return output.toByteArray().decodeToString()
                }
            }
        }
        return null
    }

    private fun storeThemePlugin(plugin: ThemePluginPackage, manifestText: String) {
        val ids = (themePluginIds() + plugin.manifest.id).distinct()
        preferences.edit()
            .putString(THEME_PLUGIN_INDEX_KEY, JsonArray(ids.map { JsonPrimitive(it) }).toString())
            .putString(themePluginKey(plugin.manifest.id), manifestText)
            .apply()
    }

    private fun themePluginIds(): List<String> {
        val text = preferences.getString(THEME_PLUGIN_INDEX_KEY, null) ?: return emptyList()
        return runCatching {
            Json.parseToJsonElement(text).jsonArray.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        }.getOrDefault(emptyList())
    }

    private fun loadThemePlugin(pluginId: String): ThemePluginPackage? {
        val text = preferences.getString(themePluginKey(pluginId), null) ?: return null
        return runCatching {
            parseThemePlugin(Json.parseToJsonElement(text).jsonObject)
        }.getOrNull()
    }

    private fun isThemePluginActive(plugin: ThemePluginPackage): Boolean {
        return preferences.getString("theme_preset", null) == AuraThemePreset.Custom.name &&
            preferences.getLong("theme_custom_primary", 0L) == plugin.primaryColor
    }

    private fun themePluginKey(pluginId: String): String = "theme_plugin_$pluginId"

    private fun ThemePluginPackage.installed(enabled: Boolean): InstalledPlugin {
        return InstalledPlugin(
            manifest = manifest,
            enabled = enabled,
            grantedPermissions = manifest.permissions,
            builtIn = false,
            removable = true,
        )
    }

    private fun parseColor(value: String): Long? {
        val hex = value.removePrefix("#")
        if (!Regex("[0-9A-Fa-f]{6}").matches(hex)) {
            return null
        }
        return 0xFF000000L or hex.toLong(16)
    }

    private fun JsonObject.string(name: String): String {
        return (this[name] as? JsonPrimitive)?.contentOrNull.orEmpty()
    }

    private data class ThemePluginPackage(
        val manifest: PluginManifest,
        val primaryColor: Long,
        val lightOverrides: Map<String, Long> = emptyMap(),
        val darkOverrides: Map<String, Long> = emptyMap(),
    )

    companion object {
        const val WATERMARK_PLUGIN_ID = "builtin.jm-watermark-cleaner"
        private const val THEME_FORMAT = "aura.theme/v1"
        private const val THEME_PLUGIN_INDEX_KEY = "theme_plugin_index"
        private const val MAX_PACKAGE_BYTES = 512 * 1024
        private const val MAX_MANIFEST_BYTES = 128 * 1024
        private val PLUGIN_ID_REGEX = Regex("[a-z0-9][a-z0-9._-]{2,80}")
        private val THEME_ROLES = setOf(
            "primary",
            "onPrimary",
            "primaryContainer",
            "onPrimaryContainer",
            "secondary",
            "secondaryContainer",
            "tertiary",
            "tertiaryContainer",
            "background",
            "surface",
            "surfaceVariant",
            "outline",
        )

        fun decodeThemeOverrides(text: String?): Map<String, Long> {
            if (text.isNullOrBlank()) {
                return emptyMap()
            }
            return runCatching {
                Json.parseToJsonElement(text).jsonObject.entries.mapNotNull { (role, element) ->
                    if (role !in THEME_ROLES) {
                        return@mapNotNull null
                    }
                    val raw = (element as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                    val hex = raw.removePrefix("#")
                    if (!Regex("[0-9A-Fa-f]{6}").matches(hex)) {
                        return@mapNotNull null
                    }
                    role to (0xFF000000L or hex.toLong(16))
                }.toMap()
            }.getOrDefault(emptyMap())
        }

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
