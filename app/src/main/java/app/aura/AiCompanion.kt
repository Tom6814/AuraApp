package app.aura

import android.content.Context
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * AI 助手大脑接入：OpenAI 兼容 /chat/completions。
 * AI 不能直接改 App——它只能产出声明式补丁（皮肤/布局/脚本插件），
 * 补丁在对话中生成预览卡片，用户点“应用”后才走标准插件管道生效，且可撤销。
 */
object AiSettings {
    private const val PREFS = "aura_ai_companion"
    private const val DEFAULT_ENDPOINT = "https://api.deepseek.com/v1"
    private const val DEFAULT_MODEL = "deepseek-chat"

    fun endpoint(context: Context): String =
        prefs(context).getString("endpoint", DEFAULT_ENDPOINT)?.trim()?.trimEnd('/').orEmpty().ifBlank { DEFAULT_ENDPOINT }

    fun model(context: Context): String =
        prefs(context).getString("model", DEFAULT_MODEL)?.trim().orEmpty().ifBlank { DEFAULT_MODEL }

    fun apiKey(context: Context): String? =
        prefs(context).getString("api_key", null)
            ?.let { encoded -> runCatching { CredentialCipher.decrypt(encoded) }.getOrNull() }

    fun configured(context: Context): Boolean = !apiKey(context).isNullOrBlank()

    fun save(context: Context, endpoint: String, model: String, apiKey: String?) {
        prefs(context).edit()
            .putString("endpoint", endpoint.trim().ifBlank { DEFAULT_ENDPOINT })
            .putString("model", model.trim().ifBlank { DEFAULT_MODEL })
            .putString("api_key", apiKey?.takeIf { it.isNotBlank() }?.let(CredentialCipher::encrypt))
            .apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

data class AiToolCall(
    val tool: String,
    val summary: String,
    val args: JsonObject,
)

data class AiChatMessage(
    val role: String,
    val content: String,
    val toolCalls: List<AiToolCall> = emptyList(),
)

object AiToolParser {
    private val json = Json { ignoreUnknownKeys = true }

    /** 提取 ```json 代码块中的工具调用，返回(纯文本, 工具列表)。 */
    fun parse(content: String): Pair<String, List<AiToolCall>> {
        val calls = mutableListOf<AiToolCall>()
        val text = StringBuilder()
        var cursor = 0
        while (cursor < content.length) {
            val start = content.indexOf("```json", cursor)
            if (start < 0) {
                text.append(content.substring(cursor))
                break
            }
            text.append(content.substring(cursor, start))
            val bodyStart = start + "```json".length
            val end = content.indexOf("```", bodyStart)
            if (end < 0) {
                text.append(content.substring(start))
                break
            }
            val block = content.substring(bodyStart, end).trim()
            runCatching {
                val obj = json.parseToJsonElement(block).jsonObject
                val tool = obj["tool"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (tool in setOf("write_theme", "write_layout", "write_plugin")) {
                    calls += AiToolCall(
                        tool = tool,
                        summary = obj["summary"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        args = (obj["args"] as? JsonObject) ?: buildJsonObject {},
                    )
                }
            }
            cursor = end + 3
        }
        return text.toString().trim() to calls
    }
}

class AiClient(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun chat(history: List<AiChatMessage>, systemPrompt: String): String = withContext(Dispatchers.IO) {
        val key = AiSettings.apiKey(context) ?: error("请先在设置里配置 AI 助手的 API Key")
        val payload = buildJsonObject {
            put("model", AiSettings.model(context))
            putJsonArray("messages") {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                history.takeLast(20).forEach { message ->
                    add(buildJsonObject {
                        put("role", message.role)
                        put("content", message.content)
                    })
                }
            }
            put("temperature", 0.4)
        }.toString()
        val request = Request.Builder()
            .url("${AiSettings.endpoint(context)}/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("AI 服务返回 HTTP ${response.code}：${body.take(200)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val choices = root["choices"] as? JsonArray ?: error("AI 响应缺少 choices")
            val first = choices.firstOrNull() as? JsonObject ?: error("AI 响应为空")
            val message = first["message"] as? JsonObject ?: error("AI 响应缺少 message")
            message["content"]?.jsonPrimitive?.contentOrNull ?: error("AI 响应内容为空")
        }
    }
}

object AiSystemPrompt {
    fun build(context: Context): String {
        val layout = buildString {
            append("首页已隐藏区块：")
            append(LayoutConfig.homeHiddenSections.value.joinToString("、").ifBlank { "无" })
            append("；隐藏简介：${LayoutConfig.detailHideDescription.value}")
            append("；隐藏评论区：${LayoutConfig.detailHideComments.value}")
            val known = LayoutConfig.knownHomeSections.value
            if (known.isNotEmpty()) {
                append("；首页当前真实区块（改布局必须用这些标题）：")
                append(known.joinToString("、"))
            }
        }
        return """
你是 AuraApp（漫画阅读客户端）的内置 AI 助手。你可以陪用户聊天、推荐漫画方向，还可以通过三个“写工具”帮用户改造 App 本身。你【不能】直接修改 App——你只能输出补丁，用户确认后才会生效。

# 工具使用规则
- 只有当用户明确要求修改界面/皮肤/布局/写插件时，才输出工具补丁。普通聊天不要输出。
- 每个补丁放在独立 ```json 代码块中，格式：
{"tool": "write_theme|write_layout|write_plugin", "summary": "给用户看的通俗说明", "args": {...}}
- 可以同时输出多个补丁。补丁之外的文字正常用中文回复。

# write_theme —— 换皮肤
args: {"name": "皮肤名", "primary": "#RRGGBB", "light": {"surface": "#RRGGBB", "background": "..."}, "dark": {...}}
light/dark 可选键：surface、background、surfaceVariant、onPrimary、secondary、secondaryContainer。只写需要覆盖的键。

# write_layout —— 改布局
args: {"hideHomeSections": ["区块标题"], "showHomeSections": ["区块标题"], "hideDescription": true, "hideComments": false}
只写要改的键。首页区块名必须【逐字】使用"当前真实区块"列表里的标题，不要翻译或简繁转换。

# write_plugin —— 写脚本插件
args: {"id": "小写字母数字点横线", "name": "插件名", "description": "...", "needNotification": false, "actions": [{"id": "action_id", "title": "按钮标题"}], "script": "JS 源码"}
脚本运行环境：ES5 沙箱，全局只有 aura 对象：
- aura.log("文本") 写日志
- aura.notify("标题", "内容") 发系统通知（需 needNotification=true 声明权限）
- aura.setPref("key", "value") / aura.getPref("key") 私有存储
脚本必须给 actions 里每个 id 定义同名全局函数，例如 function action_id() { aura.log("hi") }
脚本无网络、无 Java 访问，指令数超限会终止。

# 当前布局状态
$layout

# 风格
- 回复简洁、口语化，像朋友。用户是中文用户。
- 改完样式后主动提示用户去对应页面看效果。
""".trim()
    }
}

/** 一份 AI 补丁的持久记录：用于预览卡片、应用与撤销、审计。 */
data class AiPatch(
    val id: String,
    val tool: String,
    val summary: String,
    val args: JsonObject,
    val applied: Boolean,
    val createdAt: Long,
    /** layout 快照（应用前的状态）；theme/plugin 记录安装出的插件 id。 */
    val undo: JsonObject? = null,
)

object AiPatchStore {
    private const val PREFS = "aura_ai_patches"
    private const val KEY = "records"
    private val json = Json { ignoreUnknownKeys = true }
    private val listeners = mutableListOf<() -> Unit>()

    fun load(context: Context): List<AiPatch> {
        val text = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            (json.parseToJsonElement(text) as JsonArray).mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                AiPatch(
                    id = obj.str("id"),
                    tool = obj.str("tool"),
                    summary = obj.str("summary"),
                    args = (obj["args"] as? JsonObject) ?: return@mapNotNull null,
                    applied = obj["applied"]?.jsonPrimitive?.contentOrNull == "true",
                    createdAt = obj["createdAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                    undo = obj["undo"] as? JsonObject,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun add(context: Context, patch: AiPatch) {
        val all = load(context).filterNot { it.id == patch.id } + patch
        save(context, all.takeLast(30))
    }

    fun update(context: Context, patch: AiPatch) {
        save(context, load(context).map { if (it.id == patch.id) patch else it })
    }

    private fun save(context: Context, patches: List<AiPatch>) {
        val array = JsonArray(patches.map { patch ->
            buildJsonObject {
                put("id", patch.id)
                put("tool", patch.tool)
                put("summary", patch.summary)
                put("args", patch.args)
                put("applied", patch.applied.toString())
                put("createdAt", patch.createdAt.toString())
                patch.undo?.let { put("undo", it) }
            }
        })
        prefs(context).edit().putString(KEY, array.toString()).apply()
        listeners.forEach { it() }
    }

    fun addListener(listener: () -> Unit) {
        if (!listeners.contains(listener)) listeners += listener
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun JsonObject.str(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
}

/** 把 AI 补丁应用到标准插件/布局管道。 */
object AiPatchApplier {

    suspend fun apply(context: Context, host: AndroidPluginHost, patch: AiPatch): Result<AiPatch> {
        return runCatching {
            when (patch.tool) {
                "write_theme" -> applyTheme(context, host, patch)
                "write_layout" -> applyLayout(context, patch)
                "write_plugin" -> applyScriptPlugin(context, host, patch)
                else -> error("未知补丁类型 ${patch.tool}")
            }
        }
    }

    suspend fun revert(context: Context, host: AndroidPluginHost, patch: AiPatch): Result<AiPatch> {
        return runCatching {
            when (patch.tool) {
                "write_theme", "write_plugin" -> {
                    val pluginId = patch.undo?.get("pluginId")?.jsonPrimitive?.contentOrNull
                        ?: error("补丁缺少撤销信息")
                    host.uninstall(pluginId, deleteData = true)
                }
                "write_layout" -> {
                    val undo = patch.undo ?: error("补丁缺少布局快照")
                    LayoutConfig.setDetailHideDescription(context, undo.boolVal("hideDescription"))
                    LayoutConfig.setDetailHideComments(context, undo.boolVal("hideComments"))
                    val hidden = (undo["hiddenSections"] as? JsonArray)
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                    // 先恢复当前新增隐藏的，再恢复原本隐藏的
                    LayoutConfig.homeHiddenSections.value.toList().forEach { section ->
                        LayoutConfig.setHomeSectionHidden(context, section, false)
                    }
                    hidden.forEach { section ->
                        LayoutConfig.setHomeSectionHidden(context, section, true)
                    }
                }
            }
            patch.copy(applied = false)
        }
    }

    private suspend fun applyTheme(context: Context, host: AndroidPluginHost, patch: AiPatch): AiPatch {
        val args = patch.args
        val primary = args.str("primary")
        require(primary.matches(Regex("^#[0-9a-fA-F]{6}$"))) { "primary 必须是 #RRGGBB" }
        val contentHash = (primary + args.str("name")).hashCode().toUInt().toString(16)
        val id = "ai.theme.$contentHash"
        val manifest = buildJsonObject {
            put("format", "aura.theme/v1")
            put("type", "Theme")
            put("runtime", "Declarative")
            put("hostApi", "2026.1")
            put("id", id)
            put("name", args.str("name").ifBlank { "AI 皮肤" })
            put("version", "1.0.0")
            put("author", "Aura AI")
            putJsonArray("permissions") { add(JsonPrimitive("UiContribute")) }
            putJsonObject("theme") {
                put("primary", primary)
                copyOverrides(args, "light")
                copyOverrides(args, "dark")
            }
        }
        val result = host.install(manifest.toString().toByteArray())
        when (result) {
            is app.aura.core.plugin.PluginInstallResult.Failure -> error(result.reason)
            is app.aura.core.plugin.PluginInstallResult.Success -> {
                host.enable(id)
                return patch.copy(
                    applied = true,
                    undo = buildJsonObject { put("pluginId", id) },
                )
            }
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.copyOverrides(args: JsonObject, key: String) {
        val overrides = args[key] as? JsonObject ?: return
        putJsonObject(key) {
            overrides.forEach { (k, v) ->
                val value = v.jsonPrimitive.contentOrNull
                if (value != null && value.matches(Regex("^#[0-9a-fA-F]{6}$"))) {
                    put(k, value)
                }
            }
        }
    }

    private fun applyLayout(context: Context, patch: AiPatch): AiPatch {
        val args = patch.args
        val snapshot = buildJsonObject {
            put("hideDescription", LayoutConfig.detailHideDescription.value.toString())
            put("hideComments", LayoutConfig.detailHideComments.value.toString())
            putJsonArray("hiddenSections") {
                LayoutConfig.homeHiddenSections.value.forEach { add(JsonPrimitive(it)) }
            }
        }
        args.boolOpt("hideDescription")?.let { LayoutConfig.setDetailHideDescription(context, it) }
        args.boolOpt("hideComments")?.let { LayoutConfig.setDetailHideComments(context, it) }
        (args["hideHomeSections"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setHomeSectionHidden(context, it, true) }
        (args["showHomeSections"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setHomeSectionHidden(context, it, false) }
        return patch.copy(applied = true, undo = snapshot)
    }

    private suspend fun applyScriptPlugin(context: Context, host: AndroidPluginHost, patch: AiPatch): AiPatch {
        val args = patch.args
        val rawId = args.str("id").ifBlank { "ai-script" }
        val id = rawId.lowercase().replace(Regex("[^a-z0-9._-]"), "").ifBlank { "ai-script" }
        val script = args.str("script")
        require(script.isNotBlank()) { "插件脚本为空" }
        require(script.length <= 60_000) { "插件脚本过大" }
        val actions = (args["actions"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val actionId = obj.str("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            actionId to obj.str("title").ifBlank { actionId }
        }.orEmpty().distinctBy { it.first }.take(8)
        require(actions.isNotEmpty()) { "插件至少需要一个动作按钮" }
        actions.forEach { (actionId, _) ->
            require(script.contains("function $actionId") || script.contains("function onAction")) {
                "脚本缺少 function $actionId()"
            }
        }
        val needNotification = args.boolOpt("needNotification") == true
        val manifest = buildJsonObject {
            put("format", "aura.script/v1")
            put("type", "Script")
            put("runtime", "JavaScript")
            put("hostApi", "2026.1")
            put("id", id)
            put("name", args.str("name").ifBlank { "AI 插件" })
            put("version", "1.0.0")
            put("author", "Aura AI")
            put("description", args.str("description"))
            put("entry", "main.js")
            if (needNotification) {
                putJsonArray("permissions") { add(JsonPrimitive("SystemNotifications")) }
            }
            putJsonArray("actions") {
                actions.forEach { (actionId, title) ->
                    add(buildJsonObject {
                        put("id", actionId)
                        put("title", title)
                    })
                }
            }
        }
        val zipBytes = buildZip(mapOf("plugin.json" to manifest.toString(), "main.js" to script))
        val result = host.install(zipBytes)
        when (result) {
            is app.aura.core.plugin.PluginInstallResult.Failure -> error(result.reason)
            is app.aura.core.plugin.PluginInstallResult.Success -> {
                host.enable(id)
                return patch.copy(
                    applied = true,
                    undo = buildJsonObject { put("pluginId", id) },
                )
            }
        }
    }

    private fun buildZip(files: Map<String, String>): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun JsonObject.str(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun JsonObject.boolOpt(key: String): Boolean? =
        this[key]?.jsonPrimitive?.contentOrNull?.let {
            when (it.lowercase()) {
                "true" -> true
                "false" -> false
                else -> null
            }
        }

    private fun JsonObject.boolVal(key: String): Boolean = boolOpt(key) ?: false
}
