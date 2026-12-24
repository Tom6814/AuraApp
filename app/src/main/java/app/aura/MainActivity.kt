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

        setContent {
            AuraAppTheme {
                AuraRoot(
                    initialAgeConfirmed = ageConfirmed,
                    onAgeConfirmed = {
                        preferences.edit().putBoolean("age_confirmed", true).apply()
                    },
                )
            }
        }
    }
}

@Composable
fun AuraRoot(
    initialAgeConfirmed: Boolean,
    onAgeConfirmed: () -> Unit,
) {
    var ageConfirmed by remember { mutableStateOf(initialAgeConfirmed) }
    var selectedMode by remember { mutableStateOf<ClientMode?>(null) }

    Surface(modifier = Modifier.fillMaxSize()) {
        when {
            !ageConfirmed -> AgeConfirmationScreen(
                onConfirm = {
                    ageConfirmed = true
                    onAgeConfirmed()
                },
            )
            selectedMode == null -> ModeSelectionScreen(
                onModeSelected = { selectedMode = it },
            )
            else -> HomeScreen(
                mode = selectedMode!!,
                onChangeMode = { selectedMode = null },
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
            description = "连接固定官方 JM-Aura 服务端，同步账号、历史、阅读设置，并使用社区、投票和服务器下载能力。",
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
    onChangeMode: () -> Unit,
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
            text = "项目骨架已建立。网络协议、数据库、下载流水线和 Rust 核心尚未接入。",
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
            onClick = onChangeMode,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
        ) {
            Text("重新选择模式")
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
