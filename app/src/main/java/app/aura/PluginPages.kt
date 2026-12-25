package app.aura

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aura.core.kernel.Contribution
import app.aura.core.kernel.ContributionSlots
import app.aura.core.kernel.Fiber
import app.aura.core.kernel.AuraPlugin
import app.aura.core.kernel.PluginContext
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** 页面打开请求：menuEntries 点击后全屏覆盖显示插件页面。 */
data class PluginPageTarget(
    val pluginId: String,
    val pageId: String,
    val title: String,
    /** 页面层级：top 与内建一级页平级（显示底栏）；sub 为副页面（隐藏底栏）。 */
    val level: String = "sub",
)

/**
 * 插件 fiber 桥：脚本插件启用时挂载内核 fiber，
 * manifest contributes 里的声明全部注册为可逆 effect——
 * 禁用/卸载时框架自动撤销，不靠手工清理。
 */
object PluginKernelBridge {
    private val fibers = ConcurrentHashMap<String, Fiber>()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun mountPlugin(host: AndroidPluginHost, pluginId: String, appContext: Context) {
        if (fibers.containsKey(pluginId)) return
        val plugin = host.installed().firstOrNull { it.manifest.id == pluginId } ?: return
        val contributesRaw = plugin.manifest.metadata["contributes"] ?: return
        val contributes = runCatching { json.parseToJsonElement(contributesRaw) as? JsonObject }.getOrNull() ?: return

        val kernelPlugin = object : AuraPlugin {
            override val name = "script.$pluginId"
            override suspend fun apply(ctx: PluginContext) {
                registerContributions(ctx, contributes, pluginId)
            }
        }
        val fiber = AuraKernel.root.mount(kernelPlugin)
        fibers[pluginId] = fiber
    }

    private suspend fun registerContributions(ctx: PluginContext, contributes: JsonObject, pluginId: String) {
        // 页面整页替换：{pageOverrides:[{page:"detail",order:100}]}
        (contributes["pageOverrides"] as? JsonArray)?.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            val pageKey = obj["page"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (pageKey.isBlank()) return@forEach
            val order = obj["order"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 100
            ctx.record(
                AuraKernel.pageOverrides.register(null, pageKey, pluginId, pluginId, order),
            )
        }
        contributes.forEach { (slotKey, value) ->
            if (slotKey == "pageOverrides") return@forEach
            val slot = when (slotKey) {
                "pages" -> ContributionSlots.PAGES
                "menuEntries" -> ContributionSlots.MENU_ENTRIES
                "homeSections" -> ContributionSlots.HOME_SECTIONS
                "detailModules" -> ContributionSlots.DETAIL_MODULES
                "readerActions" -> ContributionSlots.READER_ACTIONS
                "settingsSections" -> ContributionSlots.SETTINGS_SECTIONS
                "dockEntries" -> ContributionSlots.DOCK_ENTRIES
                "sources" -> ContributionSlots.SOURCES
                else -> null
            } ?: return@forEach
            (value as? JsonArray)?.forEach { element ->
                val obj = element as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (id.isBlank()) return@forEach
                val effect = AuraKernel.contributions.contribute(
                    null,
                    Contribution(slot = slot, id = id, pluginId = pluginId, payload = obj),
                )
                ctx.record(effect)
            }
        }
    }

    suspend fun unmountPlugin(pluginId: String) {
        PluginSessionManager.release(pluginId)
        fibers.remove(pluginId)?.let { fiber ->
            AuraKernel.root.unmount(fiber)
        }
    }
}

/** Compose 集成：订阅贡献点插槽变化，返回自增 tick 触发重组。 */
@Composable
fun rememberContributionTick(slot: String): Int {
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(slot) {
        val effect = AuraKernel.contributions.addSlotListener(slot) { tick++ }
        onDispose { effect.dispose() }
    }
    return tick
}


/** 每个启用插件一个共享脚本会话：首页区块/详情模块/设置区块共用。 */
object PluginSessionManager {
    private val sessions = ConcurrentHashMap<String, AuraScriptRuntime.ScriptSession>()

    suspend fun sessionFor(
        host: AndroidPluginHost,
        context: Context,
        pluginId: String,
    ): AuraScriptRuntime.ScriptSession? {
        sessions[pluginId]?.let { return it }
        val loaded = withContext(Dispatchers.Default) { host.loadScriptPlugin(pluginId) } ?: return null
        val bridge = ScriptPluginHostBridge(
            appContext = context.applicationContext,
            pluginId = pluginId,
            permissions = loaded.manifest.permissions,
            sink = { line -> host.appendScriptLog(pluginId, line) },
            historyProvider = {
                val store = AndroidLocalLibraryStore(context.applicationContext)
                JsonArray(
                    store.history().take(50).map { entry ->
                        buildJsonObject {
                            put("comicId", entry.comicId)
                            put("title", entry.comicTitle.orEmpty())
                            put("source", entry.source.name)
                            put("chapterId", entry.chapterId.orEmpty())
                            put("pageIndex", entry.pageIndex)
                            put("updatedAt", entry.updatedAtEpochMillis)
                        }
                    },
                ).toString()
            },
            catalogSearcher = { source, query, page ->
                val provider = AuraProviders.current
                if (provider == null) "[]" else catalogSearchJson(provider, source, query, page)
            },
            catalogHomeProvider = { source ->
                val provider = AuraProviders.current
                if (provider == null) "[]" else catalogHomeJson(provider, source)
            },
        )
        val created = AuraScriptRuntime.ScriptSession(loaded.script, bridge)
        withContext(Dispatchers.Default) { created.start() }
        sessions[pluginId] = created
        return created
    }

    fun release(pluginId: String) {
        sessions.remove(pluginId)?.close()
    }
}

/**
 * 内容型贡献块渲染器：插件往首页/详情/设置贡献的声明式区块。
 * 脚本约定：block_<id>() 或 renderBlock(slot, id) 返回组件树；onEvent(action) 处理事件。
 */
@Composable
fun PluginContributionBlock(
    pluginId: String,
    slot: String,
    blockId: String,
    host: AndroidPluginHost,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tree by remember(pluginId, blockId) { mutableStateOf<JsonObject?>(null) }
    var sessionHolder by remember(pluginId) { mutableStateOf<AuraScriptRuntime.ScriptSession?>(null) }

    fun render(activeSession: AuraScriptRuntime.ScriptSession) {
        // JS 标识符不能有连字符：id 里的非字母数字一律转为下划线再查函数
        val fnId = blockId.replace(Regex("[^A-Za-z0-9_]"), "_")
        val jsonText = activeSession.callJson("block_$fnId", null)
            ?: activeSession.callJson("renderBlock", "$slot/$blockId")
        tree = jsonText?.let {
            runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull()
        }
    }

    DisposableEffect(pluginId, blockId) {
        val job = scope.launch {
            val activeSession = PluginSessionManager.sessionFor(host, context.applicationContext, pluginId)
                ?: return@launch
            withContext(Dispatchers.Default) { render(activeSession) }
            sessionHolder = activeSession
        }
        onDispose { job.cancel() }
    }

    tree?.let { currentTree ->
        androidx.compose.material3.Surface(
            modifier = modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Box(modifier = Modifier.padding(14.dp)) {
                DeclarativeRenderer.Render(currentTree) { action, payload ->
                    val activeSession = sessionHolder ?: return@Render
                    scope.launch {
                        withContext(Dispatchers.Default) {
                            activeSession.callJson2("onEvent", action, payload)
                            if (!action.startsWith("input:") && !action.startsWith("switch:")) {
                                render(activeSession)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 插件页面宿主：创建脚本会话，渲染声明式组件树，事件回传到脚本。 */
@Composable
fun PluginPageScreen(
    target: PluginPageTarget,
    host: AndroidPluginHost,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tree by remember(target.pluginId, target.pageId) { mutableStateOf<JsonObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var renderTick by remember { mutableIntStateOf(0) }
    val session = remember(target.pluginId) {
        mutableStateOf<AuraScriptRuntime.ScriptSession?>(null)
    }

    fun renderPage(activeSession: AuraScriptRuntime.ScriptSession) {
        val pageFnId = target.pageId.replace(Regex("[^A-Za-z0-9_]"), "_")
        val jsonText = activeSession.callJson("page_$pageFnId", null)
            ?: activeSession.callJson("renderPage", target.pageId)
        if (jsonText != null) {
            val parsed = runCatching {
                Json.parseToJsonElement(jsonText) as? JsonObject
            }.getOrNull()
            if (parsed != null) {
                tree = parsed
                error = null
            } else {
                error = "页面没有返回有效的界面树"
            }
        } else {
            error = "脚本没有定义 page_${target.pageId}() 或 renderPage()"
        }
    }

    DisposableEffect(target.pluginId, target.pageId) {
        val job = scope.launch {
            val loaded = withContext(Dispatchers.Default) { host.loadScriptPlugin(target.pluginId) }
            if (loaded == null) {
                error = "插件加载失败"
                return@launch
            }
            val bridge = ScriptPluginHostBridge(
                appContext = context.applicationContext,
                pluginId = target.pluginId,
                permissions = loaded.manifest.permissions,
                sink = { line -> host.appendScriptLog(target.pluginId, line) },
                historyProvider = {
                    val store = AndroidLocalLibraryStore(context.applicationContext)
                    val entries = store.history()
                    JsonArray(entries.take(50).map { entry ->
                        buildJsonObject {
                            put("comicId", entry.comicId)
                            put("title", entry.comicTitle.orEmpty())
                            put("source", entry.source.name)
                            put("chapterId", entry.chapterId.orEmpty())
                            put("pageIndex", entry.pageIndex)
                            put("updatedAt", entry.updatedAtEpochMillis)
                        }
                    }).toString()
                },
            )
            val activeSession = AuraScriptRuntime.ScriptSession(loaded.script, bridge)
            withContext(Dispatchers.Default) {
                activeSession.start()
                renderPage(activeSession)
            }
            session.value = activeSession
        }
        onDispose {
            job.cancel()
            session.value?.close()
            session.value = null
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBack)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_nav_back),
                        contentDescription = "返回",
                    )
                }
                Text(
                    text = target.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                when {
                    error != null -> Text(
                        text = error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    tree == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    else -> {
                        @Suppress("UNNECESSARY_SAFE_CALL")
                        val currentTree = tree!!
                        DeclarativeRenderer.Render(currentTree) { action, payload ->
                            val activeSession = session.value ?: return@Render
                            scope.launch {
                                withContext(Dispatchers.Default) {
                                    activeSession.callJson2("onEvent", action, payload)
                                    if (!action.startsWith("input:") && !action.startsWith("switch:")) {
                                        renderPage(activeSession)
                                    }
                                }
                                renderTick++
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 当前激活的 Provider 集合——脚本桥 aura.catalog 的数据面入口。 */
object AuraProviders {
    @Volatile
    var current: app.aura.core.domain.ClientProviderBundle? = null
}

internal fun comicSummaryJson(comic: app.aura.core.domain.ComicSummary): kotlinx.serialization.json.JsonObject =
    buildJsonObject {
        put("id", comic.id)
        put("title", comic.title)
        put("source", comic.source.name)
        put("coverUrl", comic.coverUrl.orEmpty())
        put("author", comic.author.orEmpty())
    }

internal fun catalogSearchJson(provider: app.aura.core.domain.ClientProviderBundle, source: String, query: String, page: Int): String {
    val contentSource = runCatching { app.aura.core.domain.ContentSource.valueOf(source) }.getOrNull()
        ?: app.aura.core.domain.ContentSource.Jm
    val result = kotlinx.coroutines.runBlocking {
        provider.catalog.search(contentSource, query, page)
    }
    return JsonObject(
        mapOf(
            "page" to kotlinx.serialization.json.JsonPrimitive(result.page),
            "hasMore" to kotlinx.serialization.json.JsonPrimitive(result.hasMore),
            "items" to JsonArray(result.items.map(::comicSummaryJson)),
        ),
    ).toString()
}

internal fun catalogHomeJson(provider: app.aura.core.domain.ClientProviderBundle, source: String): String {
    val contentSource = runCatching { app.aura.core.domain.ContentSource.valueOf(source) }.getOrNull()
        ?: app.aura.core.domain.ContentSource.Jm
    val sections = kotlinx.coroutines.runBlocking { provider.catalog.home(contentSource) }
    return JsonArray(
        sections.map { section ->
            buildJsonObject {
                put("id", section.id)
                put("title", section.title)
                put("comics", JsonArray(section.comics.take(12).map(::comicSummaryJson)))
            }
        },
    ).toString()
}

/** 页面替换监听：override 注册/撤销时触发重组。 */
@Composable
fun rememberPageOverrideTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val effect = AuraKernel.pageOverrides.addListener { tick++ }
        onDispose { effect.dispose() }
    }
    return tick
}

/**
 * 页面替换宿主：插件顶替内建页面时，用脚本会话渲染它的声明式实现。
 * 脚本侧契约：override_<pageKey>(contextJson) 返回组件树；事件走 onEvent。
 */
@Composable
fun PluginOverrideScreen(
    pluginId: String,
    pageKey: String,
    contextJson: String,
    host: AndroidPluginHost,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tree by remember(pluginId, pageKey) { mutableStateOf<JsonObject?>(null) }
    var sessionHolder by remember(pluginId) { mutableStateOf<AuraScriptRuntime.ScriptSession?>(null) }

    fun render(activeSession: AuraScriptRuntime.ScriptSession) {
        val fnId = pageKey.replace(Regex("[^A-Za-z0-9_]"), "_")
        val jsonText = activeSession.callJson("override_$fnId", contextJson)
        tree = jsonText?.let {
            runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull()
        }
    }

    DisposableEffect(pluginId, pageKey) {
        val job = scope.launch {
            val activeSession = PluginSessionManager.sessionFor(host, context.applicationContext, pluginId)
                ?: return@launch
            withContext(Dispatchers.Default) { render(activeSession) }
            sessionHolder = activeSession
        }
        onDispose { job.cancel() }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        tree?.let { currentTree ->
            DeclarativeRenderer.Render(currentTree) { action, payload ->
                val activeSession = sessionHolder ?: return@Render
                scope.launch {
                    withContext(Dispatchers.Default) {
                        activeSession.callJson2("onEvent", action, payload)
                        if (!action.startsWith("input:") && !action.startsWith("switch:")) {
                            render(activeSession)
                        }
                    }
                }
            }
        } ?: run {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}
