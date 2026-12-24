package app.aura

import androidx.compose.foundation.background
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aura.core.plugin.InstalledPlugin
import app.aura.core.plugin.PluginPermission
import app.aura.core.plugin.PluginRisk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PluginScreen(
    watermarkRemovalEnabled: Boolean,
    onWatermarkRemovalChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val host = remember { AndroidPluginHost(context.applicationContext) }
    var plugins by remember { mutableStateOf<List<InstalledPlugin>>(emptyList()) }
    var selectedPluginId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(watermarkRemovalEnabled) {
        plugins = host.installed()
    }

    val selected = plugins.firstOrNull { it.manifest.id == selectedPluginId }
    if (selected == null) {
        PluginListScreen(
            plugins = plugins,
            watermarkRemovalEnabled = watermarkRemovalEnabled,
            onWatermarkRemovalChanged = onWatermarkRemovalChanged,
            onOpenPlugin = { selectedPluginId = it },
            modifier = modifier,
        )
    } else {
        PluginDetailScreen(
            plugin = selected,
            enabled = watermarkRemovalEnabled,
            onEnabledChanged = onWatermarkRemovalChanged,
            onBack = { selectedPluginId = null },
            modifier = modifier,
        )
    }
}

@Composable
private fun PluginListScreen(
    plugins: List<InstalledPlugin>,
    watermarkRemovalEnabled: Boolean,
    onWatermarkRemovalChanged: (Boolean) -> Unit,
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
            text = "小白只需要管开关；点进插件后可以看到权限和运行日志。",
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        plugins.forEach { plugin ->
            PluginCard(
                plugin = plugin,
                enabled = watermarkRemovalEnabled,
                onEnabledChanged = onWatermarkRemovalChanged,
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
                    text = "JS/WASM 安装器正在接入。安全边界已经确定：第三方插件不能执行 .so、APK 或任意本机二进制，只能通过 Aura 的受控能力接口使用通知、下载、图片和 AI 等功能。",
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PluginCard(
    plugin: InstalledPlugin,
    enabled: Boolean,
    onEnabledChanged: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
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
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = plugin.manifest.name.take(1),
                    color = MaterialTheme.colorScheme.primary,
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
                    text = "内建图像处理 · v${plugin.manifest.version}",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(checked = enabled, onCheckedChange = onEnabledChanged)
        }
    }
}

@Composable
private fun PluginDetailScreen(
    plugin: InstalledPlugin,
    enabled: Boolean,
    onEnabledChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    var refreshLogs by remember { mutableStateOf(0) }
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
            text = "内建插件 · HostBuiltIn · v${plugin.manifest.version}",
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
                        "关闭后阅读流水线会直接使用原始图片。",
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = onEnabledChanged)
            }
        }
        Text(
            text = "权限",
            modifier = Modifier.padding(top = 26.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        plugin.manifest.permissions.sortedBy { it.risk.ordinal }.forEach { permission ->
            PermissionRow(permission = permission)
        }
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
            TextButton(onClick = { refreshLogs++ }) {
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

private fun permissionLabel(permission: PluginPermission): String {
    return when (permission) {
        PluginPermission.ImageProcess -> "处理图片像素"
        PluginPermission.ModelLocal -> "使用本地模型文件"
        else -> permission.name
    }
}

private fun permissionDescription(permission: PluginPermission): String {
    return when (permission) {
        PluginPermission.ImageProcess -> "允许在阅读/下载图片流水线中修改位图像素"
        PluginPermission.ModelLocal -> "允许读取随应用或插件分发的本地模型，不能联网上传"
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
