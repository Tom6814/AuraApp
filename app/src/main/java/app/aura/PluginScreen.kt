package app.aura

import kotlinx.serialization.json.contentOrNull

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aura.core.plugin.InstalledPlugin
import app.aura.core.plugin.PluginInstallResult
import app.aura.core.plugin.PluginPermission
import app.aura.core.plugin.PluginRisk
import app.aura.core.plugin.PluginType
import app.aura.ui.theme.AuraThemePreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun PluginScreen(
    watermarkRemovalEnabled: Boolean,
    onWatermarkRemovalChanged: (Boolean) -> Unit,
    onThemePresetChanged: (AuraThemePreset) -> Unit,
    onCustomPrimaryColorChanged: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onDetailOpenChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val host = remember { AndroidPluginHost(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var plugins by remember { mutableStateOf<List<InstalledPlugin>>(emptyList()) }
    var selectedPluginId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(selectedPluginId) { onDetailOpenChanged(selectedPluginId != null) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onDetailOpenChanged(false) }
    }
    var importMessage by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }

    fun refreshPlugins() {
        scope.launch {
            plugins = host.installed()
        }
    }

    fun setPluginEnabled(plugin: InstalledPlugin, enabled: Boolean) {
        scope.launch {
            if (enabled) {
                host.enable(plugin.manifest.id)
            } else {
                host.disable(plugin.manifest.id)
            }
            when {
                plugin.manifest.id == AndroidPluginHost.WATERMARK_PLUGIN_ID -> {
                    onWatermarkRemovalChanged(enabled)
                }
                plugin.manifest.type == PluginType.Theme -> {
                    if (enabled) {
                        plugin.themePrimaryColor()?.let(onCustomPrimaryColorChanged)
                        onThemePresetChanged(AuraThemePreset.Custom)
                    } else {
                        onThemePresetChanged(AuraThemePreset.Paper)
                    }
                }
            }
            plugins = host.installed()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            importing = true
            importMessage = null
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes()
                } ?: throw IllegalStateException("无法读取插件文件")
                when (val result = host.install(bytes)) {
                    is PluginInstallResult.Success -> {
                        importMessage = "已安装「${result.plugin.manifest.name}」"
                    }
                    is PluginInstallResult.Failure -> {
                        importMessage = result.reason
                    }
                }
                plugins = host.installed()
            } catch (error: Exception) {
                importMessage = error.message ?: "插件导入失败"
            } finally {
                importing = false
            }
        }
    }

    LaunchedEffect(watermarkRemovalEnabled) {
        plugins = host.installed()
    }

    val selected = plugins.firstOrNull { it.manifest.id == selectedPluginId }
    if (selected == null) {
        PluginListScreen(
            plugins = plugins,
            importing = importing,
            importMessage = importMessage,
            onImportPlugin = { importLauncher.launch(arrayOf("*/*")) },
            onPluginEnabledChanged = ::setPluginEnabled,
            onOpenPlugin = { selectedPluginId = it },
            modifier = modifier,
        )
    } else {
        PluginDetailScreen(
            plugin = selected,
            host = host,
            onEnabledChanged = { enabled -> setPluginEnabled(selected, enabled) },
            onUninstall = {
                scope.launch {
                    val wasActiveTheme = selected.manifest.type == PluginType.Theme && selected.enabled
                    host.uninstall(selected.manifest.id, deleteData = true)
                    if (wasActiveTheme) {
                        onThemePresetChanged(AuraThemePreset.Paper)
                    }
                    plugins = host.installed()
                    selectedPluginId = null
                }
            },
            onBack = { selectedPluginId = null },
            onRefresh = { refreshPlugins() },
            modifier = modifier,
        )
    }
}

@Composable
private fun PluginListScreen(
    plugins: List<InstalledPlugin>,
    importing: Boolean,
    importMessage: String?,
    onImportPlugin: () -> Unit,
    onPluginEnabledChanged: (InstalledPlugin, Boolean) -> Unit,
    onOpenPlugin: (String) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = "插件",
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "小白只需要管开关；点进插件后可以看到权限、日志和卸载入口。",
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        plugins.forEach { plugin ->
            PluginCard(
                plugin = plugin,
                onEnabledChanged = { enabled -> onPluginEnabledChanged(plugin, enabled) },
                onClick = { onOpenPlugin(plugin.manifest.id) },
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("第三方插件", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "支持声明式皮肤包（aura.theme/v1）和沙箱脚本插件（aura.script/v1，ZIP 内含 plugin.json 与 main.js）。脚本运行在纯 JVM 沙箱里：无法访问 Java 类或文件系统，能力全部走受控宿主接口——声明 Network 权限后才可联网；还能贡献页面、菜单、首页区块、阅读器动作甚至整个新数据源。第三方插件永远不能执行 .so、APK 或任意本机二进制。",
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "皮肤包格式：format=aura.theme/v1、type=Theme、runtime=Declarative、theme.primary=#RRGGBB；可选 theme.light/theme.dark 覆盖具体颜色。",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onImportPlugin,
                    enabled = !importing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(if (importing) "导入中…" else "导入插件包")
                }
                importMessage?.let { message ->
                    Text(
                        text = message,
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (message.startsWith("已安装")) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PluginCard(
    plugin: InstalledPlugin,
    onEnabledChanged: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.padding(top = 10.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(pluginAccentColor(plugin).copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = plugin.manifest.name.take(1),
                    color = pluginAccentColor(plugin),
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 13.dp),
            ) {
                Text(plugin.manifest.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${pluginTypeLabel(plugin)} · v${plugin.manifest.version}",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(checked = plugin.enabled, onCheckedChange = onEnabledChanged)
        }
    }
}

@Composable
private fun PluginDetailScreen(
    plugin: InstalledPlugin,
    host: AndroidPluginHost,
    onEnabledChanged: (Boolean) -> Unit,
    onUninstall: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier,
) {
    val detailContext = LocalContext.current
    val detailScope = rememberCoroutineScope()
    var refreshLogs by remember { mutableStateOf(0) }
    var confirmUninstall by remember { mutableStateOf(false) }
    val metrics = remember(refreshLogs) { WatermarkPluginMetrics.snapshot() }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.padding(top = 2.dp)) {
            Text("返回插件列表")
        }
        Text(
            text = plugin.manifest.name,
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "${if (plugin.builtIn) "内建插件" else "第三方插件"} · ${plugin.manifest.runtime.name} · v${plugin.manifest.version}",
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        plugin.manifest.publisher?.let { publisher ->
            Text(
                text = "作者/发布者：$publisher",
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("启用插件", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = when (plugin.manifest.type) {
                            PluginType.Theme -> "打开后应用这个皮肤；关闭会回到暖纸皮肤。"
                            PluginType.ImageProcessor -> "关闭后阅读流水线会直接使用原始图片。"
                            else -> "关闭后这个插件不会再参与宿主能力调用。"
                        },
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = plugin.enabled, onCheckedChange = onEnabledChanged)
            }
        }
        if (plugin.manifest.type == PluginType.Theme) {
            ThemePluginPreview(plugin = plugin)
        }
        Text(
            text = "权限",
            modifier = Modifier.padding(top = 26.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        if (plugin.manifest.permissions.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Text(
                    text = "这个插件不需要额外权限。",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            plugin.manifest.permissions.sortedBy { it.risk.ordinal }.forEach { permission ->
                PermissionRow(permission = permission)
            }
        }
        if (plugin.manifest.type == PluginType.Script) {
            ScriptPluginSection(
                plugin = plugin,
                host = host,
                context = detailContext,
                scope = detailScope,
            )
        }
        if (plugin.manifest.id == AndroidPluginHost.WATERMARK_PLUGIN_ID) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "运行日志",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = {
                    refreshLogs++
                    onRefresh()
                }) {
                    Text("刷新")
                }
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("已处理 ${metrics.first} 张，跳过 ${metrics.second} 张", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = metrics.third?.let { "最近检测相关性 ${(it * 100).toInt()}%" } ?: "还没有处理记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    WatermarkPluginMetrics.lastEventAtEpochMillis?.let { time ->
                        Text(
                            text = "最近事件 ${formatTime(time)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (plugin.removable) {
            TextButton(
                onClick = { confirmUninstall = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
            ) {
                Text("卸载插件", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmUninstall) {
        AlertDialog(
            onDismissRequest = { confirmUninstall = false },
            title = { Text("卸载「${plugin.manifest.name}」？") },
            text = { Text("会移除插件包和它的本地配置；已经应用的皮肤会回到默认暖纸。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUninstall = false
                    onUninstall()
                }) {
                    Text("卸载", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmUninstall = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun ThemePluginPreview(plugin: InstalledPlugin) {
    val color = plugin.themePrimaryColor()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .padding(4.dp)
                    .background(color?.let(::Color) ?: MaterialTheme.colorScheme.primary, CircleShape),
            )
            Column(modifier = Modifier.padding(start = 14.dp)) {
                Text("皮肤主色", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = color?.let { "#%06X".format(it and 0xFFFFFF) } ?: "未声明",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(permission: PluginPermission) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(permissionLabel(permission), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = permissionDescription(permission),
                    modifier = Modifier.padding(top = 3.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = riskLabel(permission.risk),
                color = when (permission.risk) {
                    PluginRisk.Low -> MaterialTheme.colorScheme.primary
                    PluginRisk.Medium -> MaterialTheme.colorScheme.tertiary
                    PluginRisk.High, PluginRisk.Critical -> MaterialTheme.colorScheme.error
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun pluginAccentColor(plugin: InstalledPlugin): Color {
    return plugin.themePrimaryColor()?.let(::Color) ?: MaterialTheme.colorScheme.primary
}

private fun InstalledPlugin.themePrimaryColor(): Long? {
    if (manifest.type != PluginType.Theme) {
        return null
    }
    return manifest.metadata["primaryColor"]?.toLongOrNull()
}

private fun pluginTypeLabel(plugin: InstalledPlugin): String {
    return when (plugin.manifest.type) {
        PluginType.Theme -> if (plugin.builtIn) "内建皮肤" else "声明式皮肤"
        PluginType.ImageProcessor -> "内建图像处理"
        PluginType.Layout -> "界面布局"
        PluginType.Source -> "数据源"
        PluginType.Feature -> "功能"
        PluginType.AiTool -> "AI 工具"
        PluginType.Script -> "脚本"
    }
}

private fun permissionLabel(permission: PluginPermission): String {
    return when (permission) {
        PluginPermission.ImageProcess -> "处理图片像素"
        PluginPermission.ModelLocal -> "使用本地模型文件"
        PluginPermission.UiContribute -> "向界面贡献内容"
        else -> permission.name
    }
}

private fun permissionDescription(permission: PluginPermission): String {
    return when (permission) {
        PluginPermission.ImageProcess -> "允许在阅读/下载图片流水线中修改位图像素"
        PluginPermission.ModelLocal -> "允许读取随应用或插件分发的本地模型，不能联网上传"
        PluginPermission.UiContribute -> "允许提供皮肤、入口或界面配置，不能直接读取账号和书库"
        else -> "由宿主接口统一审计和限流"
    }
}

private fun riskLabel(risk: PluginRisk): String {
    return when (risk) {
        PluginRisk.Low -> "低风险"
        PluginRisk.Medium -> "中风险"
        PluginRisk.High -> "高风险"
        PluginRisk.Critical -> "关键"
    }
}

private fun formatTime(epochMillis: Long): String {
    return SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(epochMillis))
}


private fun decodeScriptActions(raw: String): List<Pair<String, String>> {
    val entries = mutableListOf<String>()
    val parsed = runCatching {
        val element = kotlinx.serialization.json.Json.parseToJsonElement(raw)
        if (element is kotlinx.serialization.json.JsonArray) {
            element.forEach { item ->
                val value = (item as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                if (!value.isNullOrBlank()) entries.add(value)
            }
        }
    }
    if (parsed.isFailure || entries.isEmpty()) {
        entries.clear()
        entries.addAll(raw.split(",").map { it.trim() }.filter { it.isNotEmpty() })
    }
    return entries.filter { it.isNotEmpty() }.map { entry ->
        val id = entry.substringBefore("|")
        val title = entry.substringAfter("|", id)
        id to title
    }
}

@Composable
private fun ScriptPluginSection(
    plugin: InstalledPlugin,
    host: AndroidPluginHost,
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    var logText by remember(plugin.manifest.id) { mutableStateOf(host.readScriptLog(plugin.manifest.id)) }
    var running by remember { mutableStateOf(false) }
    val actions: List<Pair<String, String>> = remember(plugin.manifest.id) {
        decodeScriptActions(plugin.manifest.metadata["actions"].orEmpty())
    }

    Text(
        text = "动作",
        modifier = Modifier.padding(top = 26.dp),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (!plugin.enabled) {
                Text(
                    text = "插件处于关闭状态；打开总开关后才能运行动作。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (actions.isEmpty()) {
                Text(
                    text = "这个脚本没有声明动作。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                actions.forEach { (actionId, actionTitle) ->
                    TextButton(
                        enabled = !running,
                        onClick = {
                            scope.launch {
                                running = true
                                val loaded = host.loadScriptPlugin(plugin.manifest.id)
                                if (loaded == null) {
                                    host.appendScriptLog(plugin.manifest.id, "动作 $actionTitle：插件加载失败")
                                } else {
                                    val bridge = ScriptPluginHostBridge(
                                        appContext = context.applicationContext,
                                        pluginId = plugin.manifest.id,
                                        permissions = plugin.manifest.permissions,
                                        sink = { line -> host.appendScriptLog(plugin.manifest.id, line) },
                                    )
                                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                        AuraScriptRuntime.invoke(loaded.script, bridge, actionId, null)
                                    }
                                    when (result) {
                                        is AuraScriptRuntime.InvokeResult.Ok ->
                                            host.appendScriptLog(plugin.manifest.id, "动作 $actionTitle 完成")
                                        is AuraScriptRuntime.InvokeResult.Error ->
                                            host.appendScriptLog(plugin.manifest.id, "动作 $actionTitle 失败：${result.message}")
                                    }
                                }
                                logText = host.readScriptLog(plugin.manifest.id)
                                running = false
                            }
                        },
                    ) {
                        Text(if (running) "运行中…" else actionTitle)
                    }
                }
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "脚本日志",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        TextButton(onClick = {
            host.clearScriptLog(plugin.manifest.id)
            logText = ""
        }) {
            Text("清空")
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Text(
            text = logText.ifBlank { "还没有日志。" },
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
