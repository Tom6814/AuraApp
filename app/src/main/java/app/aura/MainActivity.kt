package app.aura

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        AuraBackdrop {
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
}

@Composable
private fun AuraBackdrop(content: @Composable () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = primary.copy(alpha = 0.10f),
                radius = size.minDimension * 0.55f,
                center = Offset(size.width * 1.08f, size.height * -0.02f),
            )
            drawCircle(
                color = secondary.copy(alpha = 0.13f),
                radius = size.minDimension * 0.34f,
                center = Offset(size.width * -0.12f, size.height * 0.28f),
            )
            drawCircle(
                color = tertiary.copy(alpha = 0.07f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.92f, size.height * 0.96f),
            )
        }
        content()
    }
}

@Composable
private fun BrandHeader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(14.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .border(
                        width = 6.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary,
                            ),
                        ),
                        shape = CircleShape,
                    ),
            )
        }
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
                text = "Aura",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "安静一点的阅读空间",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AgeConfirmationScreen(onConfirm: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        BrandHeader()
        Spacer(modifier = Modifier.weight(1f))
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "开始前",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "内容年龄确认",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.padding(top = 18.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(78.dp)
                            .padding(top = 2.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(4.dp),
                            ),
                    )
                    Text(
                        text = "这里可能会出现成人向漫画、小说与社区讨论。请确认你已年满 18 岁，并愿意遵守所在地区的法律法规。",
                        modifier = Modifier.padding(start = 14.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = ButtonDefaults.ContentPadding,
                ) {
                    Text("我已年满 18 岁，继续")
                }
                Text(
                    text = "如果不符合条件，请直接离开应用。",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(modifier = Modifier.weight(1.15f))
    }
}

@Composable
private fun ModeSelectionScreen(onModeSelected: (ClientMode) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        BrandHeader()
        Text(
            text = "今天想怎么看？",
            modifier = Modifier.padding(top = 34.dp),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "第一次只需要选一个顺手的入口，之后都可以在设置里换。",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ModeCard(
            index = "01",
            title = "Aura 模式",
            tagline = "账号、历史和社区跟你走",
            description = "连接固定官方 Aura 服务；同步阅读进度、设置和社区内容，目录与图片默认仍由本地直连核心处理。",
            features = listOf("云端同步", "社区", "投票"),
            primary = true,
            action = "使用 Aura",
            onClick = { onModeSelected(ClientMode.Aura) },
        )
        ModeCard(
            index = "02",
            title = "本地模式",
            tagline = "轻一点，也更自由",
            description = "不经过 Aura 服务端，本地核心直连 JM 与哔咔；上游账号凭据只保存在这台设备。",
            features = listOf("直连上游", "本地下载", "低占用"),
            primary = false,
            action = "使用本地模式",
            onClick = { onModeSelected(ClientMode.Local) },
        )
        Text(
            text = "两种模式共用同一套轻量直连核心。",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ModeCard(
    index: String,
    title: String,
    tagline: String,
    description: String,
    features: List<String>,
    primary: Boolean,
    action: String,
    onClick: () -> Unit,
) {
    val shape = if (primary) {
        RoundedCornerShape(topStart = 30.dp, topEnd = 14.dp, bottomEnd = 30.dp, bottomStart = 14.dp)
    } else {
        RoundedCornerShape(topStart = 14.dp, topEnd = 30.dp, bottomEnd = 14.dp, bottomStart = 30.dp)
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (primary) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (primary) 3.dp else 1.dp),
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tagline,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = title,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = index,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
                    fontWeight = FontWeight.Black,
                )
            }
            Text(
                text = description,
                modifier = Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                features.forEach { feature ->
                    SoftPill(text = feature)
                }
            }
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                shape = RoundedCornerShape(17.dp),
                colors = if (primary) {
                    ButtonDefaults.buttonColors()
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                },
            ) {
                Text(action)
            }
        }
    }
}

@Composable
private fun SoftPill(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 1.dp,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
    val isAura = mode == ClientMode.Aura

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandHeader(modifier = Modifier.weight(1f))
            TextButton(onClick = onOpenSettings) {
                Text("设置")
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Text(
                        text = if (isAura) "Aura 模式" else "本地模式",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "书架还在生长，\n但路已经铺好了。",
                    modifier = Modifier.padding(top = 18.dp),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (isAura) {
                        "目录、详情和章节由本地直连核心处理；账号同步、社区和服务器能力会交给 Aura 控制面。"
                    } else {
                        "目录、详情和章节已经可以从本地直连核心获取，账号与下载会继续补齐。"
                    },
                    modifier = Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text(
            text = "这套模式能做什么",
            modifier = Modifier.padding(top = 28.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                val entries = listOf(
                    "社区" to capabilities.community,
                    "投票" to capabilities.polls,
                    "小说" to capabilities.novels,
                    "评论" to capabilities.comments,
                    "收藏分组" to capabilities.favoriteFolders,
                    "服务器下载" to capabilities.serverDownloads,
                    "云端同步" to capabilities.sync,
                )
                entries.chunked(2).forEach { rowEntries ->
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowEntries.forEach { (label, supported) ->
                            CapabilityPill(
                                label = label,
                                supported = supported,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (rowEntries.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, bottom = 12.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Text(
                text = "接下来会把搜索、书架、阅读器和下载真正接到这套核心上。",
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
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
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text("返回")
            }
            Spacer(modifier = Modifier.weight(1f))
        }
        Text(
            text = "设置",
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "先把最重要的一件事放在这里。更多偏好会随功能逐步加入。",
            modifier = Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "运行模式",
            modifier = Modifier.padding(top = 28.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        ModeSettingCard(
            title = "Aura 模式",
            subtitle = "同步历史、设置与社区",
            selected = mode == ClientMode.Aura,
            onClick = { onModeSelected(ClientMode.Aura) },
        )
        ModeSettingCard(
            title = "本地模式",
            subtitle = "直连上游，凭据只在本机",
            selected = mode == ClientMode.Local,
            onClick = { onModeSelected(ClientMode.Local) },
        )
    }
}

@Composable
private fun ModeSettingCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    modifier = Modifier.padding(top = 3.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .border(
                        width = if (selected) 5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape,
                    ),
            )
        }
    }
}

@Composable
private fun CapabilityPill(
    label: String,
    supported: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (supported) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(
                        color = if (supported) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        },
                        shape = CircleShape,
                    ),
            )
            Text(
                text = label,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = if (supported) "支持" else "预留",
                color = if (supported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
