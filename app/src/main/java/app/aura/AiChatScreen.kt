package app.aura

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.UUID
import kotlinx.coroutines.launch

private data class ChatEntry(
    val role: String,
    val text: String,
    val patches: List<AiPatch> = emptyList(),
)

/** 会话级聊天历史：切 Tab 不丢，进程重建后清空（补丁记录本身持久化）。 */
private object ChatHistoryHolder {
    val entries = mutableStateListOf<ChatEntry>()
}

@Composable
fun AiChatScreen(
    host: AndroidPluginHost,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit,
    onThemePossiblyChanged: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries = ChatHistoryHolder.entries
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var patchVersion by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        AiPatchStore.addListener { patchVersion++ }
    }

    if (!AiSettings.configured(context)) {
        Column(
            modifier = modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "AI 助手还没配置大脑",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "AI 使用 OpenAI 兼容接口（DeepSeek、通义、OpenAI 等都可以）。去设置里填 endpoint、API Key 和模型名就能开始。你的 Key 会用系统 Keystore 加密保存在本地，只发给你配置的接口地址。",
                modifier = Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.padding(top = 20.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("去配置")
            }
        }
        return
    }

    Column(modifier = modifier.fillMaxSize().imePadding()) {
        // LivLiv 看板娘：AI 的具象化身，呼吸眨眼跟随视线，回话时动嘴
        var mascotVisible by remember { mutableStateOf(true) }
        if (mascotVisible) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) {
                        // 点她会随机做个小动作
                        val acts = listOf("nod", "shake", "wave")
                        LivlivMascotController.act(acts.random())
                    },
            ) {
                LivlivMascotView(
                    heightDp = 190,
                    backgroundColorInt = android.graphics.Color.rgb(
                        (MaterialTheme.colorScheme.surface.red * 255).toInt(),
                        (MaterialTheme.colorScheme.surface.green * 255).toInt(),
                        (MaterialTheme.colorScheme.surface.blue * 255).toInt(),
                    ),
                )
                Text(
                    text = "角色：LivLiv（livliv.ai）",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (entries.isEmpty()) {
                item {
                    Text(
                        text = "我是 Aura AI。可以聊天，也可以帮你改造这个 App：换皮肤、调布局、写插件。我改任何东西之前都会先给你看补丁预览，你点“应用”才生效，随时可以撤销。\n\n试试：“给我换一个抹茶绿的皮肤”、“把首页的韩漫更新隐藏掉”、“写一个每小时提醒我看漫画的插件”。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(entries.size) { index ->
                val entry = entries[index]
                if (entry.role == "user") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Surface(
                            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = entry.text,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                } else {
                    Column {
                        if (entry.text.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = entry.text,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        entry.patches.forEach { patch ->
                            AiPatchCard(
                                patch = patch,
                                version = patchVersion,
                                onApply = { current ->
                                    scope.launch {
                                        busy = true
                                        error = null
                                        AiPatchApplier.apply(context, host, current)
                                            .onSuccess { updated ->
                                                AiPatchStore.update(context, updated)
                                                if (updated.tool == "write_theme") onThemePossiblyChanged()
                                            }
                                            .onFailure { error = "应用失败：${it.message}" }
                                        busy = false
                                    }
                                },
                                onRevert = { current ->
                                    scope.launch {
                                        busy = true
                                        error = null
                                        AiPatchApplier.revert(context, host, current)
                                            .onSuccess { updated ->
                                                AiPatchStore.update(context, updated)
                                                if (updated.tool == "write_theme") onThemePossiblyChanged()
                                            }
                                            .onFailure { error = "撤销失败：${it.message}" }
                                        busy = false
                                    }
                                },
                            )
                        }
                    }
                }
            }
            if (busy) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.padding(4.dp), strokeWidth = 2.dp)
                        Text(
                            text = "处理中…",
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        error?.let {
            Text(
                text = it,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("和 AI 说点什么…") },
                shape = RoundedCornerShape(20.dp),
                maxLines = 3,
            )
            Button(
                onClick = {
                    val text = input.trim()
                    if (text.isEmpty() || busy) return@Button
                    input = ""
                    entries += ChatEntry(role = "user", text = text)
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            val history = entries.map { entry ->
                                val patchNotes = entry.patches.joinToString("\n") { patch ->
                                    val live = AiPatchStore.load(context).firstOrNull { it.id == patch.id } ?: patch
                                    val state = if (live.applied) "已应用" else "未应用或已撤销"
                                    "[系统记录] 你此前生成过补丁「${patch.summary}」（工具 ${patch.tool}，id=${patch.id}，当前状态：$state）。不要重复生成相同补丁。"
                                }
                                val content = if (patchNotes.isNotBlank()) {
                                    (entry.text.ifBlank { "（无文字，仅补丁）" }) + "\n" + patchNotes
                                } else entry.text
                                AiChatMessage(role = entry.role, content = content)
                            }
                            val response = AiClient(context).chat(history, AiSystemPrompt.build(context))
                            val (plainText, promptCalls) = AiToolParser.parse(response.content)
                            // 原生 tool_calls 优先；prompt JSON 块作为补充，两者去重
                            val allCalls = (response.toolCalls + promptCalls).distinctBy { call ->
                                call.tool + call.args.toString().hashCode()
                            }
                            val plain = plainText.ifBlank {
                                if (response.content.isNotBlank() && promptCalls.isEmpty()) response.content else plainText
                            }
                            val patches = allCalls.map { call ->
                                AiPatch(
                                    id = UUID.randomUUID().toString().take(8),
                                    tool = call.tool,
                                    summary = call.summary.ifBlank { toolLabel(call.tool) },
                                    args = call.args,
                                    applied = false,
                                    createdAt = System.currentTimeMillis(),
                                )
                            }
                            patches.forEach { AiPatchStore.add(context, it) }
                            entries += ChatEntry(role = "assistant", text = plain, patches = patches)
                            // 看板娘"说话"：嘴型按节奏张合，时长随文本长度
                            launch {
                                val durationMs = (plain.length * 45L).coerceIn(1200L, 4000L)
                                val start = System.currentTimeMillis()
                                while (System.currentTimeMillis() - start < durationMs) {
                                    // 方波开合：正弦波视觉上嘴一直半张不可读——锐利的开/闭交替才有"说话感"
                                    val phase = (System.currentTimeMillis() - start) / 140.0
                                    val level = if (kotlin.math.sin(phase) > 0) 0.9f else 0.05f
                                    LivlivMascotController.speak(level)
                                    kotlinx.coroutines.delay(50)
                                }
                                LivlivMascotController.stopSpeak()
                            }
                            if (entries.size > 1) listState.animateScrollToItem(entries.size - 1)
                        } catch (exception: Exception) {
                            error = exception.message ?: "AI 请求失败"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = input.isNotBlank() && !busy,
                modifier = Modifier.padding(start = 8.dp),
                shape = RoundedCornerShape(20.dp),
            ) {
                Text("发送")
            }
        }
    }
}

private fun toolLabel(tool: String): String = when (tool) {
    "write_theme" -> "皮肤补丁"
    "write_layout" -> "布局补丁"
    "write_plugin" -> "插件补丁"
    else -> "补丁"
}

@Composable
private fun AiPatchCard(
    patch: AiPatch,
    version: Int,
    onApply: (AiPatch) -> Unit,
    onRevert: (AiPatch) -> Unit,
) {
    val context = LocalContext.current
    val current = remember(patch.id, version) {
        AiPatchStore.load(context).firstOrNull { it.id == patch.id } ?: patch
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = toolLabel(current.tool),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = current.summary,
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(modifier = Modifier.padding(top = 8.dp)) {
                if (current.applied) {
                    Text(
                        text = "已应用",
                        modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    TextButton(onClick = { onRevert(current) }) {
                        Text("撤销")
                    }
                } else {
                    Text(
                        text = "待确认",
                        modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    TextButton(onClick = { onApply(current) }) {
                        Text("应用")
                    }
                }
            }
        }
    }
}
