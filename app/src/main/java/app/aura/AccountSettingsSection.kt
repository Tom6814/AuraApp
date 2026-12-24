package app.aura

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.UpstreamAccountState
import app.aura.core.domain.UpstreamLinkState
import kotlinx.coroutines.launch

@Composable
fun AccountSettingsSection(
    providers: ClientProviderBundle,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "上游账号",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "本地模式的账号凭据只在这台设备上使用；登录态会用 Android Keystore 加密保存。",
            modifier = Modifier.padding(top = 5.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        UpstreamAccountLoginCard(
            providers = providers,
            source = ContentSource.Bika,
            title = "哔咔账号",
            unsignedHint = "哔咔搜索和阅读需要登录",
            modifier = Modifier.padding(top = 12.dp),
        )
        UpstreamAccountLoginCard(
            providers = providers,
            source = ContentSource.Jm,
            title = "JM 账号",
            unsignedHint = "JM 可匿名浏览；登录后可使用账号能力",
            modifier = Modifier.padding(top = 12.dp),
        )
        UpstreamAccountLoginCard(
            providers = providers,
            source = ContentSource.Copy,
            title = "拷贝账号",
            unsignedHint = "拷贝漫画可匿名浏览；登录后可使用收藏能力",
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun UpstreamAccountLoginCard(
    providers: ClientProviderBundle,
    source: ContentSource,
    title: String,
    unsignedHint: String,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var accountState by remember { mutableStateOf<UpstreamAccountState?>(null) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun refreshState() {
        accountState = providers.account.state(source)
    }

    LaunchedEffect(providers) {
        runCatching { refreshState() }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = when (accountState?.state) {
                            UpstreamLinkState.Linked -> "已登录 ${accountState?.maskedUsername.orEmpty()}"
                            UpstreamLinkState.Expired -> "登录已过期"
                            else -> unsignedHint
                        },
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (accountState?.state == UpstreamLinkState.Linked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                if (accountState?.state == UpstreamLinkState.Linked) {
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                try {
                                    providers.account.unbind(source)
                                    refreshState()
                                } catch (exception: Exception) {
                                    error = exception.message ?: "退出登录失败"
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    ) {
                        Text("退出")
                    }
                }
            }

            if (accountState?.state != UpstreamLinkState.Linked) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    singleLine = true,
                    label = { Text("邮箱 / 用户名") },
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("密码") },
                )
                Button(
                    enabled = !busy && username.isNotBlank() && password.isNotBlank(),
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                providers.account.bind(
                                    source,
                                    Credentials(username.trim(), password),
                                )
                                password = ""
                                refreshState()
                            } catch (exception: Exception) {
                                error = exception.message ?: "登录失败"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(if (busy) "正在登录…" else "登录")
                }
            }
            error?.let {
                Text(
                    text = it,
                    modifier = Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
