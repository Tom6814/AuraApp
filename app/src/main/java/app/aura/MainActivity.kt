package app.aura

import androidx.compose.material3.rememberModalBottomSheetState

import app.aura.core.kernel.ContributionSlots
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.res.painterResource
import app.aura.core.domain.ClientMode
import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.DeviceInfo
import app.aura.core.domain.ClientProviderBundle
import app.aura.core.domain.ProviderCapabilities
import app.aura.core.provider.aura.AuraApiException
import app.aura.core.provider.aura.AuraProviderFactory
import app.aura.core.provider.local.LocalProviderFactory
import app.aura.ui.theme.AuraAppTheme
import app.aura.ui.theme.AuraThemeMode
import app.aura.ui.theme.AuraThemePreset
import java.util.UUID
import kotlinx.coroutines.launch

private const val AURA_SERVER_BASE_URL = "https://web2.jmco.cc"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("aura_launch", MODE_PRIVATE)
        val ageConfirmed = preferences.getBoolean("age_confirmed", false)
        val watermarkRemovalEnabled = preferences.getBoolean("watermark_removal_enabled", false)
        val storedMode = preferences.getString("selected_mode", null)
            ?.let { value -> runCatching { ClientMode.valueOf(value) }.getOrNull() }
        val storedThemePreset = preferences.getString("theme_preset", null)
            ?.let { value -> runCatching { AuraThemePreset.valueOf(value) }.getOrNull() }
            ?: AuraThemePreset.Paper
        val storedThemeMode = preferences.getString("theme_mode", null)
            ?.let { value -> runCatching { AuraThemeMode.valueOf(value) }.getOrNull() }
            ?: AuraThemeMode.System
        val storedDynamicColor = preferences.getBoolean("dynamic_color", false)
        val storedCustomPrimaryColor = preferences.getLong("theme_custom_primary", 0xFF8F5541)

        setContent {
            var themePreset by remember { mutableStateOf(storedThemePreset) }
            var themeMode by remember { mutableStateOf(storedThemeMode) }
            var dynamicColor by remember { mutableStateOf(storedDynamicColor) }
            var customPrimaryColor by remember { mutableStateOf(storedCustomPrimaryColor) }
            var themeTick by remember { mutableStateOf(0) }
            val storedOverridesFor = remember(themeTick) {
                preferences.getLong("theme_custom_overrides_for", 0L)
            }
            val overrideActive = storedOverridesFor == customPrimaryColor
            val customLightOverrides = remember(themeTick, overrideActive) {
                if (overrideActive) {
                    AndroidPluginHost.decodeThemeOverrides(preferences.getString("theme_custom_light", null))
                } else {
                    emptyMap()
                }
            }
            val customDarkOverrides = remember(themeTick, overrideActive) {
                if (overrideActive) {
                    AndroidPluginHost.decodeThemeOverrides(preferences.getString("theme_custom_dark", null))
                } else {
                    emptyMap()
                }
            }
            AuraAppTheme(
                preset = themePreset,
                themeMode = themeMode,
                dynamicColor = dynamicColor,
                customPrimaryColor = customPrimaryColor,
                customLightOverrides = customLightOverrides,
                customDarkOverrides = customDarkOverrides,
            ) {
                AuraRoot(
                    initialAgeConfirmed = ageConfirmed,
                    initialMode = storedMode,
                    initialWatermarkRemovalEnabled = watermarkRemovalEnabled,
                    onAgeConfirmed = {
                        preferences.edit().putBoolean("age_confirmed", true).apply()
                    },
                    onModeSelected = { mode ->
                        preferences.edit().putString("selected_mode", mode.name).apply()
                    },
                    onWatermarkRemovalChanged = { enabled ->
                        preferences.edit().putBoolean("watermark_removal_enabled", enabled).apply()
                    },
                    themePreset = themePreset,
                    themeMode = themeMode,
                    dynamicColor = dynamicColor,
                    customPrimaryColor = customPrimaryColor,
                    onThemePresetChanged = { preset ->
                        themePreset = preset
                        themeTick++
                        preferences.edit().putString("theme_preset", preset.name).apply()
                    },
                    onThemeModeChanged = { mode ->
                        themeMode = mode
                        preferences.edit().putString("theme_mode", mode.name).apply()
                    },
                    onDynamicColorChanged = { enabled ->
                        dynamicColor = enabled
                        preferences.edit().putBoolean("dynamic_color", enabled).apply()
                    },
                    onCustomPrimaryColorChanged = { color ->
                        customPrimaryColor = color
                        themeTick++
                        preferences.edit().putLong("theme_custom_primary", color).apply()
                    },
                    onAiThemeChanged = {
                        themePreset = preferences.getString("theme_preset", null)
                            ?.let { value -> runCatching { AuraThemePreset.valueOf(value) }.getOrNull() }
                            ?: AuraThemePreset.Paper
                        customPrimaryColor = preferences.getLong("theme_custom_primary", customPrimaryColor)
                        themeTick++
                    },
                )
            }
        }
    }
}

private enum class AuraLoginState {
    NotRequired,
    Checking,
    Required,
    Ready,
}

@Composable
fun AuraRoot(
    initialAgeConfirmed: Boolean,
    initialMode: ClientMode?,
    initialWatermarkRemovalEnabled: Boolean,
    onAgeConfirmed: () -> Unit,
    onModeSelected: (ClientMode) -> Unit,
    onWatermarkRemovalChanged: (Boolean) -> Unit,
    themePreset: AuraThemePreset,
    themeMode: AuraThemeMode,
    dynamicColor: Boolean,
    customPrimaryColor: Long,
    onThemePresetChanged: (AuraThemePreset) -> Unit,
    onThemeModeChanged: (AuraThemeMode) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onCustomPrimaryColorChanged: (Long) -> Unit,
    onAiThemeChanged: () -> Unit,
) {
    var ageConfirmed by remember { mutableStateOf(initialAgeConfirmed) }
    var selectedMode by remember { mutableStateOf(initialMode) }
    var watermarkRemovalEnabled by remember { mutableStateOf(initialWatermarkRemovalEnabled) }
    var auraLoginState by remember { mutableStateOf(AuraLoginState.NotRequired) }
    val mode = selectedMode
    val context = LocalContext.current
    val applicationContext = context.applicationContext
    val credentialStore = remember { AndroidLocalCredentialStore(applicationContext) }
    val auraSessionStore = remember { AndroidAuraSessionStore(applicationContext) }
    val catalogCacheStore = remember { AndroidCatalogCacheStore(applicationContext) }
    val libraryStore = remember { AndroidLocalLibraryStore(applicationContext) }
    val localFactory = remember {
        LocalProviderFactory(
            credentialStore = credentialStore,
            catalogCacheStore = catalogCacheStore,
            libraryStore = libraryStore,
        )
    }
    val providers = remember(mode) {
        val base = if (mode == ClientMode.Aura) {
            AuraProviderFactory(
                serverBaseUrl = AURA_SERVER_BASE_URL,
                localDataPlaneFactory = localFactory,
                sessionStore = auraSessionStore,
            ).create()
        } else {
            localFactory.create()
        }
        // 插件数据源：PluginExt 源路由到脚本插件，内建三源原样透传
        val router = PluginSourceRouter(AndroidPluginHost(applicationContext), applicationContext)
        base.withPluginSources(router)
    }
    LaunchedEffect(providers) {
        AuraProviders.current = providers
    }
    val deviceId = remember {
        val devicePreferences = applicationContext.getSharedPreferences("aura_device", android.content.Context.MODE_PRIVATE)
        devicePreferences.getString("device_id", null) ?: UUID.randomUUID().toString().also { id ->
            devicePreferences.edit().putString("device_id", id).apply()
        }
    }
    val appVersion = remember {
        runCatching {
            applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0).versionName
        }.getOrNull() ?: "dev"
    }
    val deviceInfo = remember(deviceId, appVersion) {
        DeviceInfo(
            deviceId = deviceId,
            platform = "android",
            name = Build.MODEL ?: "Android",
            appVersion = appVersion,
        )
    }

    LaunchedEffect(mode) {
        if (mode != ClientMode.Aura) {
            auraLoginState = AuraLoginState.NotRequired
            return@LaunchedEffect
        }
        auraLoginState = AuraLoginState.Checking
        if (auraSessionStore.load() == null) {
            auraLoginState = AuraLoginState.Required
            return@LaunchedEffect
        }
        auraLoginState = try {
            providers.aura?.me()
            AuraLoginState.Ready
        } catch (error: AuraApiException) {
            if (error.unauthorized) AuraLoginState.Required else AuraLoginState.Ready
        } catch (_: Exception) {
            AuraLoginState.Ready
        }
    }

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
                mode == ClientMode.Aura && auraLoginState == AuraLoginState.Checking -> AuraLoginLoadingScreen()
                mode == ClientMode.Aura && auraLoginState != AuraLoginState.Ready -> AuraLoginScreen(
                    providers = providers,
                    device = deviceInfo,
                    bindLocalUpstream = { credentials ->
                        localFactory.create().account.bind(ContentSource.Jm, credentials)
                    },
                    onLoggedIn = { auraLoginState = AuraLoginState.Ready },
                    onUseLocalMode = {
                        selectedMode = ClientMode.Local
                        onModeSelected(ClientMode.Local)
                    },
                )
                else -> HomeScreen(
                    mode = mode,
                    providers = providers,
                    watermarkRemovalEnabled = watermarkRemovalEnabled,
                    onWatermarkRemovalChanged = {
                        watermarkRemovalEnabled = it
                        onWatermarkRemovalChanged(it)
                    },
                    onModeSelected = {
                        selectedMode = it
                        onModeSelected(it)
                    },
                    onAuraLoggedOut = {
                        auraLoginState = AuraLoginState.Required
                    },
                    themePreset = themePreset,
                    themeMode = themeMode,
                    dynamicColor = dynamicColor,
                    customPrimaryColor = customPrimaryColor,
                    onThemePresetChanged = onThemePresetChanged,
                    onThemeModeChanged = onThemeModeChanged,
                    onDynamicColorChanged = onDynamicColorChanged,
                    onCustomPrimaryColorChanged = onCustomPrimaryColorChanged,
                    onAiThemeChanged = onAiThemeChanged,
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
        Image(
            painter = painterResource(R.drawable.ic_launcher),
            contentDescription = "Aura 图标",
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp)),
        )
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
private fun AuraLoginLoadingScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Text(
            text = "正在确认 Aura 登录状态…",
            modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AuraLoginScreen(
    providers: ClientProviderBundle,
    device: DeviceInfo,
    bindLocalUpstream: suspend (Credentials) -> Unit,
    onLoggedIn: () -> Unit,
    onUseLocalMode: () -> Unit,
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        BrandHeader()
        Text(
            text = "登录 JM 账号",
            modifier = Modifier.padding(top = 34.dp),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Aura 会直接向服务端验证你的 JM 账号；验证通过后，服务端会自动准备好对应的 Aura 账号。登录前暂时不能使用浏览、书架、下载和插件功能。",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 14.dp, bottomEnd = 30.dp, bottomStart = 14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it
                        errorMessage = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("JM 用户名") },
                    singleLine = true,
                    enabled = !loading,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    label = { Text("JM 密码") },
                    singleLine = true,
                    enabled = !loading,
                    visualTransformation = PasswordVisualTransformation(),
                )
                errorMessage?.let { message ->
                    Text(
                        text = message,
                        modifier = Modifier.padding(top = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            errorMessage = null
                            try {
                                val aura = providers.aura
                                    ?: throw IllegalStateException("当前模式没有 Aura 控制面")
                                val credentials = Credentials(username.trim(), password)
                                aura.login(credentials, device)
                                // 用同一组 JM 凭据在本地直连登录，让收藏/评论等上游互动立即可用
                                launch {
                                    runCatching { bindLocalUpstream(credentials) }
                                }
                                onLoggedIn()
                            } catch (error: AuraApiException) {
                                errorMessage = error.message ?: "Aura 登录失败"
                            } catch (error: Exception) {
                                errorMessage = error.message ?: "网络或服务暂时不可用"
                            } finally {
                                loading = false
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    enabled = !loading && username.isNotBlank() && password.isNotBlank(),
                    shape = RoundedCornerShape(17.dp),
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(if (loading) "正在登录…" else "登录 JM 账号")
                }
                Text(
                    text = "你的密码只用于本次登录验证，不会在本地明文保存。",
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(
            onClick = onUseLocalMode,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
        ) {
            Text("暂不登录，改用本地模式")
        }
    }
}

private enum class HomeTab(
    val label: String,
    val iconRes: Int,
    val inBottomBar: Boolean = true,
) {
    Browse("浏览", R.drawable.ic_nav_browse),
    Library("书架", R.drawable.ic_nav_library),
    Downloads("下载", R.drawable.ic_nav_download),
    Plugins("插件", R.drawable.ic_nav_plugin, inBottomBar = false),
    Ai("AI 助手", R.drawable.ic_nav_ai, inBottomBar = false),
    Settings("设置", R.drawable.ic_nav_settings, inBottomBar = false),
}

@Composable
private fun HomeScreen(
    mode: ClientMode,
    providers: ClientProviderBundle,
    watermarkRemovalEnabled: Boolean,
    onWatermarkRemovalChanged: (Boolean) -> Unit,
    onModeSelected: (ClientMode) -> Unit,
    onAuraLoggedOut: () -> Unit,
    themePreset: AuraThemePreset,
    themeMode: AuraThemeMode,
    dynamicColor: Boolean,
    customPrimaryColor: Long,
    onThemePresetChanged: (AuraThemePreset) -> Unit,
    onThemeModeChanged: (AuraThemeMode) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onCustomPrimaryColorChanged: (Long) -> Unit,
    onAiThemeChanged: () -> Unit,
) {
    val context = LocalContext.current
    var pluginPageTarget by remember { mutableStateOf<PluginPageTarget?>(null) }
    DisposableEffect(Unit) {
        PluginNavigator.handler = { navPluginId, navPageId ->
            val navTitle = PluginNavigator.titleOf(navPluginId, navPageId) ?: navPageId
            pluginPageTarget = PluginPageTarget(navPluginId, navPageId, navTitle)
        }
        onDispose { PluginNavigator.handler = null }
    }
    var pluginDetailOpen by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(HomeTab.Browse) }
    var readerActive by remember { mutableStateOf(false) }
    var browseDepth by remember { mutableIntStateOf(1) }
    var catalogOpenRequest by remember { mutableStateOf<CatalogOpenRequest?>(null) }
    var moreOpen by remember { mutableStateOf(false) }
    var returnToLibrary by remember { mutableStateOf(false) }
    val immersiveReader = readerActive && selectedTab == HomeTab.Browse
    val browseSubpage = selectedTab == HomeTab.Browse && browseDepth > 1

    DisposableEffect(Unit) {
        ComicNavigator.register { source, id ->
            val src = runCatching { app.aura.core.domain.ContentSource.valueOf(source) }
                .getOrDefault(app.aura.core.domain.ContentSource.Jm)
            catalogOpenRequest = CatalogOpenRequest.Detail(
                app.aura.core.domain.ComicSummary(id = id, source = src, title = "")
            )
            returnToLibrary = false
            selectedTab = HomeTab.Browse
            null
        }
        onDispose { }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab != HomeTab.Browse) {
            readerActive = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (immersiveReader) Modifier else Modifier.systemBarsPadding()),
    ) {
        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                HomeTab.Browse -> CatalogExperience(
                    providers = providers,
                    watermarkRemovalEnabled = watermarkRemovalEnabled,
                    modifier = if (immersiveReader) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp)
                    },
                    openRequest = catalogOpenRequest,
                    onOpenRequestHandled = { catalogOpenRequest = null },
                    onReaderActiveChanged = { readerActive = it },
                    onDepthChanged = { browseDepth = it },
                    onBrowseRootBack = if (returnToLibrary) {
                        {
                            returnToLibrary = false
                            selectedTab = HomeTab.Library
                        }
                    } else {
                        null
                    },
                )
                HomeTab.Library -> LibraryScreen(
                    providers = providers,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    onResume = { comic, chapter, pageIndex ->
                        catalogOpenRequest = CatalogOpenRequest.Resume(comic, chapter, pageIndex)
                        returnToLibrary = true
                        selectedTab = HomeTab.Browse
                    },
                    onOpenComic = { comic ->
                        catalogOpenRequest = CatalogOpenRequest.Detail(comic)
                        returnToLibrary = true
                        selectedTab = HomeTab.Browse
                    },
                )
                HomeTab.Downloads -> DownloadsScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    onOpenChapter = { comic, chapter ->
                        catalogOpenRequest = CatalogOpenRequest.Resume(comic, chapter, 0)
                        selectedTab = HomeTab.Browse
                    },
                )
                HomeTab.Plugins -> PluginScreen(
                    watermarkRemovalEnabled = watermarkRemovalEnabled,
                    onWatermarkRemovalChanged = onWatermarkRemovalChanged,
                    onThemePresetChanged = onThemePresetChanged,
                    onCustomPrimaryColorChanged = onCustomPrimaryColorChanged,
                    onDetailOpenChanged = { pluginDetailOpen = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                )
                HomeTab.Ai -> AiChatScreen(
                    host = remember { AndroidPluginHost(context.applicationContext) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    onOpenSettings = { selectedTab = HomeTab.Settings },
                    onThemePossiblyChanged = onAiThemeChanged,
                )
                HomeTab.Settings -> SettingsScreen(
                    mode = mode,
                    providers = providers,
                    watermarkRemovalEnabled = watermarkRemovalEnabled,
                    onWatermarkRemovalChanged = onWatermarkRemovalChanged,
                    onModeSelected = onModeSelected,
                    onAuraLoggedOut = onAuraLoggedOut,
                    themePreset = themePreset,
                    themeMode = themeMode,
                    dynamicColor = dynamicColor,
                    customPrimaryColor = customPrimaryColor,
                    onThemePresetChanged = onThemePresetChanged,
                    onThemeModeChanged = onThemeModeChanged,
                    onDynamicColorChanged = onDynamicColorChanged,
                    onCustomPrimaryColorChanged = onCustomPrimaryColorChanged,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                )
            }
            if (pluginPageTarget == null && selectedTab != HomeTab.Browse && !moreOpen) {
                androidx.activity.compose.BackHandler { selectedTab = HomeTab.Browse }
            }
            pluginPageTarget?.let { target ->
                androidx.activity.compose.BackHandler { pluginPageTarget = null }
                PluginPageScreen(
                    target = target,
                    host = remember { AndroidPluginHost(context.applicationContext) },
                    onBack = { pluginPageTarget = null },
                )
            }
        }
        if (!immersiveReader && !browseSubpage && !pluginDetailOpen && pluginPageTarget?.level != "sub") {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 3.dp,
            ) {
                // dock 栏编排：内建页与插件页统一按 dockOrder 排序渲染，"更多"永远垫底
                val dockContribTick = rememberContributionTick(ContributionSlots.DOCK_ENTRIES)
                val dockEntries = remember(dockContribTick) {
                    AuraKernel.contributions.contributions(ContributionSlots.DOCK_ENTRIES)
                }
                val builtInKeys = listOf("browse", "library", "downloads")
                val pluginKeys = dockEntries.map { entry ->
                    "plugin:${entry.pluginId}/${entry.payload["page"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { entry.id }}"
                }
                LaunchedEffect(pluginKeys) {
                    LayoutConfig.ensureDockKeys(context, builtInKeys + pluginKeys)
                }
                val hiddenKeys = LayoutConfig.dockHiddenKeys.value
                LayoutConfig.dockOrder.value.forEach { key ->
                    if (key in hiddenKeys) return@forEach
                    when {
                        key == "browse" || key == "library" || key == "downloads" -> {
                            val tab = when (key) {
                                "browse" -> HomeTab.Browse
                                "library" -> HomeTab.Library
                                else -> HomeTab.Downloads
                            }
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = {
                                    returnToLibrary = false
                                    pluginPageTarget = null
                                    selectedTab = tab
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(tab.iconRes),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                            )
                        }
                        key.startsWith("plugin:") -> {
                            val entry = dockEntries.firstOrNull { candidate ->
                                key == "plugin:${candidate.pluginId}/${candidate.payload["page"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { candidate.id }}"
                            } ?: return@forEach
                            val dockTitle = entry.payload["title"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { entry.id }
                            val dockPage = entry.payload["page"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { entry.id }
                            NavigationBarItem(
                                selected = pluginPageTarget?.let { it.pluginId == entry.pluginId && it.pageId == dockPage } == true,
                                onClick = {
                                    pluginPageTarget = PluginPageTarget(entry.pluginId, dockPage, dockTitle, "top")
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_nav_extension),
                                        contentDescription = dockTitle,
                                    )
                                },
                                label = { Text(dockTitle, maxLines = 1) },
                            )
                        }
                    }
                }
                NavigationBarItem(
                    selected = selectedTab == HomeTab.Plugins || selectedTab == HomeTab.Settings || selectedTab == HomeTab.Ai,
                    onClick = { moreOpen = true },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_nav_more),
                            contentDescription = "更多",
                        )
                    },
                    label = { Text("更多") },
                )
            }
        }
    }
    if (moreOpen) {
        MoreSheet(
            onDismiss = { moreOpen = false },
            onOpenTab = { tab ->
                moreOpen = false
                pluginPageTarget = null
                selectedTab = tab
            },
            onOpenPluginPage = { target ->
                moreOpen = false
                pluginPageTarget = target
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreSheet(
    onDismiss: () -> Unit,
    onOpenTab: (HomeTab) -> Unit,
    onOpenPluginPage: (PluginPageTarget) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val sheetScope = rememberCoroutineScope()
    fun closeThen(action: () -> Unit) {
        sheetScope.launch {
            // 先动画收好 sheet 再导航——否则对话框窗口残留不可见地盖在屏幕上吃掉触摸
            runCatching { sheetState.hide() }
            onDismiss()
            action()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(bottom = 28.dp)) {
            Text(
                text = "更多功能",
                modifier = Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "社区、服务器下载等更多入口也会陆续放在这里。",
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HomeTab.entries.filter { !it.inBottomBar }.forEach { tab ->
                Surface(
                    onClick = { closeThen { onOpenTab(tab) } },
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Transparent,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Text(
                            text = tab.label,
                            modifier = Modifier.padding(start = 14.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
            // 贡献点插槽：插件注册的菜单项自动出现，零接线
            val menuTick = rememberContributionTick(ContributionSlots.MENU_ENTRIES)
            val menuEntries = remember(menuTick) {
                AuraKernel.contributions.contributions(ContributionSlots.MENU_ENTRIES)
            }
            menuEntries.forEach { entry ->
                val title = entry.payload["title"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { entry.id }
                val pageId = entry.payload["page"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { entry.id }
                val pageLevel = entry.payload["level"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "sub" }
                Surface(
                    onClick = { closeThen { onOpenPluginPage(PluginPageTarget(entry.pluginId, pageId, title, pageLevel)) } },
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Transparent,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_nav_extension),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Text(
                            text = title,
                            modifier = Modifier.padding(start = 14.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturePlaceholderScreen(
    iconRes: Int,
    title: String,
    body: String,
    bullets: List<String>,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(27.dp),
                    )
                }
                Text(
                    text = title,
                    modifier = Modifier.padding(top = 18.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = body,
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = "已经确定的方向",
            modifier = Modifier.padding(top = 24.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        bullets.forEach { item ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                    Text(
                        text = item,
                        modifier = Modifier.padding(start = 10.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    mode: ClientMode,
    providers: ClientProviderBundle,
    watermarkRemovalEnabled: Boolean,
    onWatermarkRemovalChanged: (Boolean) -> Unit,
    onModeSelected: (ClientMode) -> Unit,
    onAuraLoggedOut: () -> Unit,
    themePreset: AuraThemePreset,
    themeMode: AuraThemeMode,
    dynamicColor: Boolean,
    customPrimaryColor: Long,
    onThemePresetChanged: (AuraThemePreset) -> Unit,
    onThemeModeChanged: (AuraThemeMode) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onCustomPrimaryColorChanged: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = "设置",
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "账户与模式",
            modifier = Modifier.padding(top = 20.dp),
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
        if (mode == ClientMode.Aura) {
            AuraSessionSettingsCard(
                providers = providers,
                onLoggedOut = onAuraLoggedOut,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        AccountSettingsSection(
            providers = providers,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = "外观",
            modifier = Modifier.padding(top = 28.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        ThemeSettingsSection(
            preset = themePreset,
            themeMode = themeMode,
            dynamicColor = dynamicColor,
            customPrimaryColor = customPrimaryColor,
            onPresetChanged = onThemePresetChanged,
            onThemeModeChanged = onThemeModeChanged,
            onDynamicColorChanged = onDynamicColorChanged,
            onCustomPrimaryColorChanged = onCustomPrimaryColorChanged,
            modifier = Modifier.padding(top = 12.dp),
        )
        Text(
            text = "阅读",
            modifier = Modifier.padding(top = 28.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("JM 水印清理", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "阅读时先进行基础透明水印反叠加；AI 精修和下载后台处理会继续补齐。",
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = watermarkRemovalEnabled,
                    onCheckedChange = onWatermarkRemovalChanged,
                )
            }
        }
        Text(
            text = "AI",
            modifier = Modifier.padding(top = 28.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        AiSettingsSection(modifier = Modifier.padding(top = 12.dp))
        Text(
            text = "界面编排",
            modifier = Modifier.padding(top = 28.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        LayoutSettingsSection(modifier = Modifier.padding(top = 12.dp))
        DockArrangeSection(modifier = Modifier.padding(top = 16.dp))
        Text(
            text = "其他",
            modifier = Modifier.padding(top = 28.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        CrashReportSection(modifier = Modifier.padding(top = 12.dp))
        // 贡献点插槽：脚本插件的设置区块
        val settingsContribTick = rememberContributionTick(ContributionSlots.SETTINGS_SECTIONS)
        val settingsContribs = remember(settingsContribTick) {
            AuraKernel.contributions.contributions(ContributionSlots.SETTINGS_SECTIONS)
        }
        if (settingsContribs.isNotEmpty()) {
            Text(
                text = "插件扩展",
                modifier = Modifier.padding(top = 28.dp),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            val settingsContext = LocalContext.current
            val settingsHost = remember { AndroidPluginHost(settingsContext.applicationContext) }
            settingsContribs.forEach { contribution ->
                val sectionTitle = contribution.payload["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                Column(modifier = Modifier.padding(top = 12.dp).fillMaxWidth()) {
                    if (sectionTitle.isNotBlank()) {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    PluginContributionBlock(
                        pluginId = contribution.pluginId,
                        slot = contribution.slot,
                        blockId = contribution.id,
                        host = settingsHost,
                    )
                }
            }
        }
    }
}


@Composable
private fun DockArrangeSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dockContribTick = rememberContributionTick(ContributionSlots.DOCK_ENTRIES)
    val dockEntries = remember(dockContribTick) {
        AuraKernel.contributions.contributions(ContributionSlots.DOCK_ENTRIES)
    }
    fun labelOf(key: String): String = when (key) {
        "browse" -> "浏览"
        "library" -> "书架"
        "downloads" -> "下载"
        else -> {
            val entry = dockEntries.firstOrNull { candidate ->
                key == "plugin:${candidate.pluginId}/${candidate.payload["page"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { candidate.id }}"
            }
            entry?.payload?.get("title")?.jsonPrimitive?.contentOrNull ?: key
        }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "底栏编排",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "调整底栏页面的顺序和显隐。「更多」永远固定在最后。",
            modifier = Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        val order = LayoutConfig.dockOrder.value
        val hidden = LayoutConfig.dockHiddenKeys.value
        order.forEachIndexed { index, key ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labelOf(key),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(
                    onClick = { LayoutConfig.moveDockKey(context, key, -1) },
                    enabled = index > 0,
                ) { Text("上移") }
                TextButton(
                    onClick = { LayoutConfig.moveDockKey(context, key, 1) },
                    enabled = index < order.lastIndex,
                ) { Text("下移") }
                TextButton(onClick = { LayoutConfig.setDockKeyHidden(context, key, key !in hidden) }) {
                    Text(if (key in hidden) "显示" else "隐藏")
                }
            }
        }
    }
}

@Composable
private fun AiSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var endpoint by remember { mutableStateOf(AiSettings.endpoint(context)) }
    var model by remember { mutableStateOf(AiSettings.model(context)) }
    var apiKey by remember { mutableStateOf(AiSettings.apiKey(context).orEmpty()) }
    var saved by remember { mutableStateOf(false) }
    var nativeTools by remember { mutableStateOf(AiSettings.nativeToolsEnabled(context)) }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "AI 助手",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "OpenAI 兼容接口（DeepSeek / 通义 / OpenAI 等）。Key 用系统 Keystore 加密只存本机。",
            modifier = Modifier.padding(top = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = endpoint,
            onValueChange = { endpoint = it; saved = false },
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            label = { Text("接口地址") },
            singleLine = true,
        )
        OutlinedTextField(
            value = model,
            onValueChange = { model = it; saved = false },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            label = { Text("模型") },
            singleLine = true,
        )
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it; saved = false },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            label = { Text("API Key") },
            singleLine = true,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "原生工具调用（模型支持时更稳定）",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Switch(
                checked = nativeTools,
                onCheckedChange = {
                    nativeTools = it
                    AiSettings.setNativeToolsEnabled(context, it)
                },
            )
        }
        Row(
            modifier = Modifier.padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    AiSettings.save(context, endpoint, model, apiKey)
                    saved = true
                },
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("保存")
            }
            if (saved) {
                Text(
                    text = if (apiKey.isBlank()) "已保存（未配置 Key，AI 不可用）" else "已保存",
                    modifier = Modifier.padding(start = 12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun LayoutSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "界面布局",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "隐藏详情页简介",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            Switch(
                checked = LayoutConfig.detailHideDescription.value,
                onCheckedChange = { LayoutConfig.setDetailHideDescription(context, it) },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "隐藏详情页评论区",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            Switch(
                checked = LayoutConfig.detailHideComments.value,
                onCheckedChange = { LayoutConfig.setDetailHideComments(context, it) },
            )
        }
        val hiddenSections = LayoutConfig.homeHiddenSections.value
        if (hiddenSections.isNotEmpty()) {
            Text(
                text = "已隐藏的首页区块：${hiddenSections.joinToString("、")}",
                modifier = Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                hiddenSections.toList().forEach { LayoutConfig.setHomeSectionHidden(context, it, false) }
            }) {
                Text("全部恢复")
            }
        } else {
            Text(
                text = "长按首页区块标题可以隐藏它；隐藏后会在这里显示，可一键恢复。",
                modifier = Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CrashReportSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var crashText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        crashText = runCatching {
            context.filesDir.resolve("last_crash.txt").takeIf { it.exists() }?.readText()
        }.getOrNull()
    }
    if (crashText == null) {
        return
    }
    Column(modifier = modifier) {
        Text(
            text = "崩溃报告",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "上次退出前捕获到一次异常。把这段文字发给开发者可以帮助定位问题。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = crashText.orEmpty().take(1200),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(modifier = Modifier.padding(top = 10.dp)) {
                    TextButton(onClick = {
                        runCatching { context.filesDir.resolve("last_crash.txt").delete() }
                        crashText = null
                    }) {
                        Text("清除")
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSettingsSection(
    preset: AuraThemePreset,
    themeMode: AuraThemeMode,
    dynamicColor: Boolean,
    customPrimaryColor: Long,
    onPresetChanged: (AuraThemePreset) -> Unit,
    onThemeModeChanged: (AuraThemeMode) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onCustomPrimaryColorChanged: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = "外观与皮肤",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "先提供几套完整配色；后续插件皮肤会复用这套主题入口。",
            modifier = Modifier.padding(top = 5.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("亮度", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AuraThemeMode.entries.forEach { mode ->
                        ThemeChoiceChip(
                            text = mode.label,
                            selected = themeMode == mode,
                            modifier = Modifier.weight(1f),
                            onClick = { onThemeModeChanged(mode) },
                        )
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Row(
                        modifier = Modifier.padding(top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("跟随系统材质色", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "打开后会优先使用 Android 动态配色。",
                                modifier = Modifier.padding(top = 3.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = dynamicColor, onCheckedChange = onDynamicColorChanged)
                    }
                }
                Text(
                    text = "皮肤",
                    modifier = Modifier.padding(top = 16.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AuraThemePreset.entries.filter { it != AuraThemePreset.Custom }.forEach { item ->
                        ThemePresetCard(
                            preset = item,
                            selected = preset == item,
                            enabled = !dynamicColor,
                            modifier = Modifier.weight(1f),
                            onClick = { onPresetChanged(item) },
                        )
                    }
                }
                Text(
                    text = "自定义主色",
                    modifier = Modifier.padding(top = 16.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "点一个颜色就会生成完整的浅色/深色皮肤。",
                    modifier = Modifier.padding(top = 3.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        0xFF8F5541,
                        0xFF99465F,
                        0xFF5C7446,
                        0xFF486A8A,
                        0xFF6E579C,
                        0xFF9A6A2F,
                        0xFF2F7470,
                        0xFF535862,
                    ).forEach { color ->
                        CustomColorDot(
                            color = color,
                            selected = preset == AuraThemePreset.Custom && customPrimaryColor == color,
                            enabled = !dynamicColor,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onCustomPrimaryColorChanged(color)
                                onPresetChanged(AuraThemePreset.Custom)
                            },
                        )
                    }
                }
                var customHex by remember(customPrimaryColor) {
                    mutableStateOf("%06X".format(customPrimaryColor and 0xFFFFFF))
                }
                var customHexError by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = customHex,
                        onValueChange = { value ->
                            customHex = value.removePrefix("#").take(6).uppercase()
                            customHexError = false
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !dynamicColor,
                        singleLine = true,
                        label = { Text("十六进制颜色") },
                        prefix = { Text("#") },
                        isError = customHexError,
                        supportingText = {
                            if (customHexError) {
                                Text("请输入 6 位颜色，例如 6E579C")
                            }
                        },
                    )
                    TextButton(
                        onClick = {
                            val color = customHex.toLongOrNull(16)
                            if (color == null || customHex.length != 6) {
                                customHexError = true
                            } else {
                                onCustomPrimaryColorChanged(0xFF000000 or color)
                                onPresetChanged(AuraThemePreset.Custom)
                            }
                        },
                        enabled = !dynamicColor,
                        modifier = Modifier.padding(start = 8.dp),
                    ) {
                        Text("应用")
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomColorDot(
    color: Long,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = Color.Transparent,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(2.dp)
                .size(28.dp)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (enabled && selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = CircleShape,
                )
                .padding(4.dp)
                .background(Color(color).copy(alpha = if (enabled) 1f else 0.45f), CircleShape),
        )
    }
}

@Composable
private fun ThemeChoiceChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(15.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(vertical = 9.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ThemePresetCard(
    preset: AuraThemePreset,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.border(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            shape = RoundedCornerShape(16.dp),
        ),
        shape = RoundedCornerShape(16.dp),
        color = if (enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(Color(preset.swatch), CircleShape),
            )
            Text(
                text = preset.label,
                modifier = Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun AuraSessionSettingsCard(
    providers: ClientProviderBundle,
    onLoggedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var username by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(providers) {
        runCatching { username = providers.aura?.me()?.username }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Aura 登录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = username?.let { "已登录 $it" } ?: "正在读取账号…",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let {
                    Text(
                        text = it,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            providers.aura?.logout()
                            onLoggedOut()
                        } catch (exception: Exception) {
                            error = exception.message ?: "退出登录失败"
                        } finally {
                            busy = false
                        }
                    }
                },
            ) {
                Text(if (busy) "退出中…" else "退出")
            }
        }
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
