package app.aura

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aura.core.domain.ClientMode
import app.aura.core.domain.ProviderCapabilities
import app.aura.ui.theme.AuraAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("aura_launch", MODE_PRIVATE)
        val ageConfirmed = preferences.getBoolean("age_confirmed", false)
        val storedMode = preferences.getString("selected_mode", null)
            ?.let { value -> runCatching { ClientMode.valueOf(value) }.getOrNull() }

        setContent {
            AuraAppTheme {
                AuraRoot(
                    initialAgeConfirmed = ageConfirmed,
                    initialMode = storedMode,
                    onAgeConfirmed = {
                        preferences.edit().putBoolean("age_confirmed", true).apply()
                    },
                    onModeSelected = { mode ->
                        preferences.edit().putString("selected_mode", mode.name).apply()
                    },
                )
            }
        }
    }
}

@Composable
fun AuraRoot(
    initialAgeConfirmed: Boolean,
    initialMode: ClientMode?,
    onAgeConfirmed: () -> Unit,
    onModeSelected: (ClientMode) -> Unit,
) {
    var ageConfirmed by remember { mutableStateOf(initialAgeConfirmed) }
    var selectedMode by remember { mutableStateOf(initialMode) }
    var showSettings by remember { mutableStateOf(false) }
    val mode = selectedMode

    Surface(modifier = Modifier.fillMaxSize()) {
        when {
            !ageConfirmed -> AgeConfirmationScreen(
                onConfirm = {
                    ageConfirmed = true
                    onAgeConfirmed()
                },
            )
            mode == null -> ModeSelectionScreen(
                onModeSelected = {
                    selectedMode = it
                    onModeSelected(it)
                },
            )
            showSettings -> SettingsScreen(
                mode = mode,
                onModeSelected = {
                    selectedMode = it
                    onModeSelected(it)
                },
                onBack = { showSettings = false },
            )
            else -> HomeScreen(
                mode = mode,
                onOpenSettings = { showSettings = true },
            )
        }
    }
}

@Composable
private fun AgeConfirmationScreen(onConfirm: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "内容年龄确认",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "AuraApp 可能展示成人向漫画与社区内容。继续使用前，请确认你已年满 18 岁，并遵守所在地区的法律法规。",
            modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
        Button(
            onClick = onConfirm,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
        ) {
            Text("我已年满 18 岁")
        }
        Text(
            text = "如果你不符合条件，请关闭应用。",
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ModeSelectionScreen(onModeSelected: (ClientMode) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "选择运行模式",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        ModeCard(
            title = "Aura 模式",
            description = "登录固定官方 Aura 账号，同步历史、阅读设置并使用社区/投票；首页、阅读和本地下载默认由本地直连核心处理。",
            action = "使用 Aura 模式",
            onClick = { onModeSelected(ClientMode.Aura) },
        )
        ModeCard(
            title = "本地模式",
            description = "不经过 Aura 服务端，由客户端本地核心直连 JM/Bika；账号凭据只保存在本机。",
            action = "使用本地模式",
            onClick = { onModeSelected(ClientMode.Local) },
        )
    }
}

@Composable
private fun ModeCard(
    title: String,
    description: String,
    action: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                description,
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            ) {
                Text(action)
            }
        }
    }
}

@Composable
private fun HomeScreen(
    mode: ClientMode,
    onOpenSettings: () -> Unit,
) {
    val capabilities = when (mode) {
        ClientMode.Aura -> ProviderCapabilities.Aura
        ClientMode.Local -> ProviderCapabilities.Local
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text(
            text = if (mode == ClientMode.Aura) "Aura 模式" else "本地模式",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "混合 Provider 架构、JM/哔咔搜索/详情/章节直连协议和 Rust 反置乱核心已落地；账号绑定、数据库和下载流水线尚未接入。",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
        )

        Text(
            text = "能力边界",
            modifier = Modifier.padding(top = 24.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        CapabilityRow("社区", capabilities.community)
        CapabilityRow("投票", capabilities.polls)
        CapabilityRow("小说", capabilities.novels)
        CapabilityRow("评论", capabilities.comments)
        CapabilityRow("收藏分组", capabilities.favoriteFolders)
        CapabilityRow("服务器下载", capabilities.serverDownloads)
        CapabilityRow("云端同步", capabilities.sync)

        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
        ) {
            Text("设置")
        }
    }
}

@Composable
private fun SettingsScreen(
    mode: ClientMode,
    onModeSelected: (ClientMode) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text(
            text = "设置",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "运行模式",
            modifier = Modifier.padding(top = 24.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = "切换后会记住你的选择；之后启动不再重复询问。",
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        ModeSettingButton(
            title = "Aura 模式",
            selected = mode == ClientMode.Aura,
            onClick = { onModeSelected(ClientMode.Aura) },
        )
        ModeSettingButton(
            title = "本地模式",
            selected = mode == ClientMode.Local,
            onClick = { onModeSelected(ClientMode.Local) },
        )
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
        ) {
            Text("返回")
        }
    }
}

@Composable
private fun ModeSettingButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val modifier = Modifier
        .fillMaxWidth()
        .padding(top = 12.dp)

    if (selected) {
        Button(onClick = onClick, modifier = modifier) {
            Text("$title（当前）")
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) {
            Text(title)
        }
    }
}

@Composable
private fun CapabilityRow(label: String, supported: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = if (supported) "支持" else "不支持",
            color = if (supported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
