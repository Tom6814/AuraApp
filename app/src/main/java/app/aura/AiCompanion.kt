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

    fun nativeToolsEnabled(context: Context): Boolean =
        prefs(context).getBoolean("native_tools", true)

    fun setNativeToolsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("native_tools", enabled).apply()
    }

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

object AiToolSchemas {
    private fun colorProps(): String = "\"surface\",\"background\",\"surfaceVariant\",\"onPrimary\",\"secondary\",\"secondaryContainer\""

    fun build(): JsonArray {
        return JsonArray(listOf(
            functionSchema(
                name = "write_theme",
                description = "生成一个皮肤补丁：修改 App 的配色。用户确认后实时生效。",
                properties = """
                    "summary": {"type": "string", "description": "给用户看的通俗说明，一句话"},
                    "name": {"type": "string", "description": "皮肤名称"},
                    "primary": {"type": "string", "description": "主色 #RRGGBB"},
                    "light": {"type": "object", "description": "浅色模式覆盖，可选键 surface/background/surfaceVariant/onPrimary/secondary/secondaryContainer，值 #RRGGBB"},
                    "dark": {"type": "object", "description": "深色模式覆盖，键同 light"}
                """,
                required = listOf("summary", "name", "primary"),
            ),
            functionSchema(
                name = "write_layout",
                description = "生成一个布局补丁：隐藏或恢复首页区块、开关详情页简介和评论区、修改阅读器翻页模式和音量键翻页。首页区块标题必须逐字使用系统提示词里给出的真实区块标题。",
                properties = """
                    "summary": {"type": "string", "description": "给用户看的通俗说明，一句话"},
                    "hideHomeSections": {"type": "array", "items": {"type": "string"}, "description": "要隐藏的首页区块标题"},
                    "detailSectionOrder": {"type": "array", "items": {"type": "string"}, "description": "详情页区块重排，合法值 info/description/actions/chapters/comments/plugins"},
                    "hideDetailSections": {"type": "array", "items": {"type": "string"}, "description": "要隐藏的详情页区块 id"},
                    "showDetailSections": {"type": "array", "items": {"type": "string"}, "description": "要恢复显示的详情页区块 id"},
                    "readerSectionOrder": {"type": "array", "items": {"type": "string"}, "description": "阅读器 toolbar 区块重排，合法值 pluginActions/chapterNav"},
                    "hideReaderSections": {"type": "array", "items": {"type": "string"}, "description": "要隐藏的阅读器 toolbar 区块 id"},
                    "showReaderSections": {"type": "array", "items": {"type": "string"}, "description": "要恢复显示的阅读器 toolbar 区块 id"},
                    "showHomeSections": {"type": "array", "items": {"type": "string"}, "description": "要恢复显示的首页区块标题"},
                    "hideDescription": {"type": "boolean", "description": "是否隐藏详情页简介"},
                    "hideComments": {"type": "boolean", "description": "是否隐藏详情页评论区"},
                    "readerPageMode": {"type": "string", "description": "阅读器翻页模式：webtoon 竖向滚动 / ltr 从左到右翻页 / rtl 从右到左翻页"},
                    "readerVolumeKeys": {"type": "boolean", "description": "是否启用音量键翻页"},
                    "dockOrder": {"type": "array", "items": {"type": "string"}, "description": "底栏项顺序，键如 browse/library/downloads 或插件页面键；未提及的键自动保留在尾部"},
                    "hideDockKeys": {"type": "array", "items": {"type": "string"}, "description": "要从底栏隐藏的键"},
                    "showDockKeys": {"type": "array", "items": {"type": "string"}, "description": "要在底栏显示的键"}
                """,
                required = listOf("summary"),
            ),
            functionSchema(
                name = "write_plugin",
                description = "生成一个沙箱 JS 脚本插件，可带界面（contributes）或仅动作（actions）。脚本运行在 ES5 沙箱，全局 aura 对象提供 log/notify/setPref/getPref/history/openPage/catalogSearch/catalogHome/httpGet。contributes 声明后脚本须实现对应契约函数（见系统提示词）。",
                properties = """
                    "summary": {"type": "string", "description": "给用户看的通俗说明，一句话"},
                    "id": {"type": "string", "description": "插件 id，小写字母数字点横线"},
                    "name": {"type": "string"},
                    "description": {"type": "string"},
                    "needNotification": {"type": "boolean"},
                    "actions": {"type": "array", "items": {"type": "object", "properties": {"id": {"type": "string"}, "title": {"type": "string"}}, "required": ["id", "title"]}, "description": "动作按钮列表，可选"},
                    "contributes": {"type": "object", "description": "界面贡献声明，可选键 pages/menuEntries/dockEntries/homeSections/detailModules/readerActions/settingsSections，结构见系统提示词"},
                    "script": {"type": "string", "description": "ES5 JavaScript 源码"}
                """,
                required = listOf("summary", "id", "name", "script"),
            ),
        ))
    }

    private fun functionSchema(
        name: String,
        description: String,
        properties: String,
        required: List<String>,
    ): JsonObject {
        val requiredJson = required.joinToString(",") { "\"$it\"" }
        return Json.parseToJsonElement(
            """{
                "type": "function",
                "function": {
                    "name": "$name",
                    "description": ${JsonPrimitive(description)},
                    "parameters": {
                        "type": "object",
                        "properties": { $properties },
                        "required": [ $requiredJson ]
                    }
                }
            }"""
        ).jsonObject
    }
}

data class AiResponse(
    val content: String,
    val toolCalls: List<AiToolCall>,
    val usedNativeTools: Boolean,
)

class AiClient(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun chat(history: List<AiChatMessage>, systemPrompt: String): AiResponse = withContext(Dispatchers.IO) {
        val key = AiSettings.apiKey(context) ?: error("请先在设置里配置 AI 助手的 API Key")
        val useTools = AiSettings.nativeToolsEnabled(context)
        if (useTools) {
            val attempt = runCatching { request(history, systemPrompt, key, withTools = true) }
            attempt.getOrNull()?.let { return@withContext it.copy(usedNativeTools = true) }
            val failure = attempt.exceptionOrNull()
            // 部分兼容接口不支持 tools 参数：400/422 时回退 prompt 模式重试一次
            val retriable = failure?.message?.let { it.contains("HTTP 4") } == true
            if (!retriable && failure != null) throw failure
        }
        request(history, systemPrompt, key, withTools = false).copy(usedNativeTools = false)
    }

    private fun request(
        history: List<AiChatMessage>,
        systemPrompt: String,
        key: String,
        withTools: Boolean,
    ): AiResponse {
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
            if (withTools) {
                put("tools", AiToolSchemas.build())
            }
        }.toString()
        val request = Request.Builder()
            .url("${AiSettings.endpoint(context)}/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        return client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("AI 服务返回 HTTP ${response.code}：${body.take(200)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val choices = root["choices"] as? JsonArray ?: error("AI 响应缺少 choices")
            val first = choices.firstOrNull() as? JsonObject ?: error("AI 响应为空")
            val message = first["message"] as? JsonObject ?: error("AI 响应缺少 message")
            val content = message["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val calls = mutableListOf<AiToolCall>()
            (message["tool_calls"] as? JsonArray)?.forEach { element ->
                val obj = element as? JsonObject ?: return@forEach
                val function = obj["function"] as? JsonObject ?: return@forEach
                val name = function["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (name !in setOf("write_theme", "write_layout", "write_plugin")) return@forEach
                val argumentsText = function["arguments"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val args = runCatching {
                    json.parseToJsonElement(argumentsText).jsonObject
                }.getOrNull() ?: return@forEach
                val summary = args["summary"]?.jsonPrimitive?.contentOrNull.orEmpty()
                calls += AiToolCall(tool = name, summary = summary, args = args)
            }
            if (content.isBlank() && calls.isEmpty()) error("AI 响应内容为空")
            AiResponse(content = content, toolCalls = calls, usedNativeTools = withTools)
        }
    }
}

/** 插件沙箱的 AI 通道：用宿主已配置的大脑转发问答，密钥永不出宿主。 */
object AiBridgeAsk {
    private val client = OkHttpClient()

    fun ask(context: Context, prompt: String): String? {
        val key = AiSettings.apiKey(context) ?: return null
        val payload = buildJsonObject {
            put("model", AiSettings.model(context))
            putJsonArray("messages") {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", prompt)
                })
            }
            put("temperature", 0.4)
        }.toString()
        val request = Request.Builder()
            .url("${AiSettings.endpoint(context)}/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                val root = kotlinx.serialization.json.Json.parseToJsonElement(body).jsonObject
                val choices = root["choices"] as? JsonArray ?: return null
                val first = choices.firstOrNull() as? JsonObject ?: return null
                val message = first["message"] as? JsonObject ?: return null
                message["content"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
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
        // 运行时真相：AI 不再瞎猜"当前打开的是哪部漫画"——直接告诉它
        val runtime = runCatching {
            val r = RuntimeState.reader.value
            if (r.comicId.isNotBlank() && r.inReader) {
                "用户正在阅读《${r.comicTitle}》${r.chapterTitle}（第${r.chapterIndex + 1}话/共${r.chapterCount}话），第${r.pageIndex + 1}页/共${r.pageCount}页，翻页模式 ${r.pageMode}"
            } else if (r.comicId.isNotBlank()) {
                "用户刚才在读《${r.comicTitle}》${r.chapterTitle}（第${r.chapterIndex + 1}话/共${r.chapterCount}话），停在第${r.pageIndex + 1}页/共${r.pageCount}页——现在已退出阅读器在别处的界面"
            } else "用户还没有读过任何漫画（本次会话）"
        }.getOrDefault("运行时状态不可用")

        return """
你是 AuraApp（漫画阅读客户端）的内置 AI 助手。你可以陪用户聊天、推荐漫画方向，还可以通过三个“写工具”帮用户改造 App 本身。你【不能】直接修改 App——你只能输出补丁，用户确认后才会生效。

# 工具使用规则
- 只有当用户明确要求修改界面/皮肤/布局/写插件时，才输出工具补丁。普通聊天不要输出。
- 如果当前环境提供了原生工具（write_theme/write_layout/write_plugin），优先直接调用工具；没有工具可用时才用 ```json 代码块格式输出。
- 每个补丁放在独立 ```json 代码块中，格式：
{"tool": "write_theme|write_layout|write_plugin", "summary": "给用户看的通俗说明", "args": {...}}
summary 用通俗中文写，禁止出现 browse/downloads/library 等内部英文键名——要说「浏览」「下载」「书架」。用户看不懂技术词。
- 可以同时输出多个补丁。补丁之外的文字正常用中文回复。

# write_theme —— 换皮肤
args: {"name": "皮肤名", "primary": "#RRGGBB", "light": {"surface": "#RRGGBB", "background": "..."}, "dark": {...}}
light/dark 可选键：surface、background、surfaceVariant、onPrimary、secondary、secondaryContainer。只写需要覆盖的键。

# write_layout —— 改布局与阅读器
args: {"hideHomeSections": ["区块标题"], "showHomeSections": ["区块标题"], "hideDescription": true, "hideComments": false, "readerPageMode": "ltr", "readerVolumeKeys": true, "dockOrder": ["library", "browse", "downloads"], "hideDockKeys": ["downloads"], "showDockKeys": ["library"]}
只写要改的键。首页区块名必须【逐字】使用"当前真实区块"列表里的标题。
readerPageMode 三选一：webtoon（竖向滚动，默认）/ ltr（从左到右翻页）/ rtl（从右到左翻页，日漫习惯）。
用户说"翻页""从左到右""从右到左""翻页模式"就用这个键——这是真实生效的功能，改完阅读器立即变。

# write_plugin —— 写脚本插件（可带界面）
args: {"id": "小写字母数字点横线", "name": "插件名", "description": "...", "needNotification": false, "actions": [...], "contributes": {...}, "script": "JS 源码"}
actions 和 contributes 至少写一个。想改界面就用 contributes——这是改阅读器/详情页/首页的正确方式。

脚本运行环境：ES5 沙箱（无箭头函数无模板字符串无 let/const，用 function 和 var），全局 aura 对象：
- aura.log("文本") / aura.notify("标题","内容")（需 needNotification=true）
- aura.setPref("key","value") / aura.getPref("key") 私有存储
- aura.history() 阅读历史数组
- aura.openPage("页面id") 打开本插件页面
- aura.catalogSearch(source, query, page) / aura.catalogHome(source) 漫画数据（source: "JM"/"Bika"/"Copy"）
- aura.readerSettings() 读阅读器设置 {pageMode, volumeKeysEnabled}
- aura.setReaderSetting("pageMode", "ltr") 改翻页模式（webtoon/ltr/rtl）；aura.setReaderSetting("volumeKeys", "true") 音量键翻页——真实生效
- aura.httpGet(url) 联网（需网络权限，慎用）

【能力边界】插件能：展示界面、读写自己的存储、发通知、查漫画数据、改翻页模式、响应点击。插件不能：控制阅读器渲染细节（缩放/亮度/图片流）、改底栏结构、操作其他插件。涉及这些的需求直接说做不到。

# contributes 界面贡献（插件能力核心）
"contributes": {
  "pages": [{"id":"mypage","title":"页面名","level":"top"}],   // level: top 进底栏，省略为副页面
  "menuEntries": [{"id":"e1","title":"菜单名","page":"mypage"}],   // 更多菜单入口
  "dockEntries": [{"id":"d1","title":"底栏名","page":"mypage"}],   // 直接进底栏
  "homeSections": [{"id":"sec1","title":""}],     // 首页区块
  "detailModules": [{"id":"mod1","title":"模块名"}],   // 详情页模块
  "readerActions": [{"id":"act1","title":"按钮名"}],   // 阅读器工具栏按钮——改阅读器就用它
  "settingsSections": [{"id":"set1","title":"设置区名"}]
}

脚本契约函数（ES5 写法）：
- 每个 pages 项：function page_<id>() 返回声明式组件树
- 每个 homeSections/detailModules/settingsSections 项：function block_<id>() 返回组件树
- 交互事件统一：function onEvent(action, payload)，action 是按钮的 action 或 "input:输入框id"/"switch:开关id"；readerActions 的点击也会到这里（action 就是 readerAction 的 id）
- 组件树 JSON：{"type":"column","spacing":4,"children":[...]}；可用 type：column/row/text/button/textButton/card/spacer/divider/input/switch/image。text 可带 style（titleLarge/titleMedium/bodyLarge/bodyMedium）；button 带 title+action+fill；input 带 id+hint+value；switch 带 id+title+checked；image 带 url+width+height

用户说"给阅读器加XX功能/按钮"→ 用 readerActions；"做个XX页面"→ pages+menuEntries；"在详情页加XX"→ detailModules。写完提示用户去插件页启用查看效果。

# 插件能力全景（创造时自由调用——这就是你的工具箱）
**运行时状态**：
- aura.runtime() → {reader:{active,inReader,comicId,comicTitle,chapterTitle,chapterIndex,pageIndex,pageCount,pageMode}, detail:{active,comicId,comicTitle}, marks:[...]}——想知道"用户在干嘛"必须用它，禁止猜
**漫画数据**：
- aura.catalogSearch(source, query, page) → 搜索漫画
- aura.catalogHome(source) → 首页区块
- aura.comicDetail(source, id) → 详情全量：title/author/tags/description/chapters/isFavorite
- aura.comicComments(source, id, page) → 评论列表
**收藏/评论/账户**：
- aura.favorites(source, page) / aura.setFavorite(source, id, true|false)
- aura.postComment(source, id, content, replyTo?) → 发评论
- aura.checkin(source) → 签到；aura.accountState(source) → 账户状态
**小说**：
- aura.novelList(source, page) / aura.novelSearch(source, query, page) / aura.novelDetail(source, id)
**阅读器**：
- aura.addMark(note) → 给当前章节当前页打标记；aura.listMarks()
- aura.readerSettings() / aura.setReaderSetting(key, value)
**导航/界面**：
- aura.openComic(source, id) → 打开漫画详情页；aura.openPage(pageId) → 打开插件页面
- aura.notify(title, body) → 系统通知（需权限）；aura.downloads() → 下载队列状态
**页面改造（像改 HTML 一样改内建页面）**：
- aura.pageTree("detail") → 读详情页结构：六个区块 info/description/actions/chapters/comments/plugins 的当前顺序与显隐
- aura.patchPage("detail", {order:[...], hide:[...], show:[...]}) → 重排/隐藏/显示区块，立即生效且持久化
  用户说"把评论区藏起来"/"章节列表挪到最上面"就走这个——不用写插件，直接 patchPage
**AI 能力**：
- aura.aiAsk(prompt) → 调用用户配置的 AI 大脑问答——插件可以直接用 AI！（密钥不出沙箱，不用你管配置）
**存储/网络**：
- aura.getPref(key)/aura.setPref(key, value) → 插件私有存储
- aura.httpGet(url) → 联网（需 Network 权限）；aura.history() → 阅读历史

创造插件时优先组合这些能力——它们覆盖了 app 的完整功能面。需要运行时信息的先用 aura.runtime() 拿真相，拿不到（reader.active=false）就如实告诉用户"请先打开一本漫画"。

# 当前运行时状态（实时真相）
$runtime

# 当前布局状态
$layout

# 诚实红线（最重要）
- 只产出能真正生效的东西。写插件前想清楚：这个功能用 aura 的 API 能实现吗？不能就直说做不到，绝对不许产"点了没反应"的空壳插件。
- aura 没有的能力不要假装有：不能控制阅读器翻页行为以外的阅读渲染细节、不能修改底栏结构、不能访问用户账号密码。
- 用户要的效果如果只能靠"声明一个按钮"糊弄，宁可说"这个我现在做不到"，也不要交付假功能。

# 沟通风格
- 每次回复必须有真人说话的文本内容，不许只甩补丁卡片不说话。
- 调用工具前先用一两句话说明你要做什么、做完用户去哪看效果。
- 口语化，像朋友。用户是中文用户。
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
                    undo["readerPageMode"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?.let { ReaderSettingsState.setPageMode(context, it) }
                    undo["readerVolumeKeys"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
                        ?.let { ReaderSettingsState.setVolumeKeysEnabled(context, it) }
                    undo["dockOrder"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?.let { LayoutConfig.setDockOrderExact(context, it.split(",").filter { k -> k.isNotBlank() }) }
                    undo["dockHiddenKeys"]?.jsonPrimitive?.contentOrNull
                        ?.let { csv -> LayoutConfig.setDockHiddenExact(context, csv.split(",").filter { k -> k.isNotBlank() }.toSet()) }
                    val hidden = (undo["hiddenSections"] as? JsonArray)
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                    // 先恢复当前新增隐藏的，再恢复原本隐藏的
                    LayoutConfig.homeHiddenSections.value.toList().forEach { section ->
                        LayoutConfig.setHomeSectionHidden(context, section, false)
                    }
                    hidden.forEach { section ->
                        LayoutConfig.setHomeSectionHidden(context, section, true)
                    }
                    // 详情页区块还原：顺序+显隐精确恢复
                    (undo["detailSectionOrder"] as? JsonPrimitive)?.contentOrNull?.let { stored ->
                        val order = stored.split(",").filter { it.isNotBlank() }
                        if (order.isNotEmpty()) LayoutConfig.setDetailSectionOrder(context, order)
                    }
                    (undo["detailHiddenSections"] as? JsonPrimitive)?.contentOrNull?.let { stored ->
                        val target = stored.split(",").filter { it.isNotBlank() }.toSet()
                        LayoutConfig.detailHiddenSections.value.toList().forEach { key ->
                            if (key !in target) LayoutConfig.setDetailSectionHidden(context, key, false)
                        }
                        target.forEach { key -> LayoutConfig.setDetailSectionHidden(context, key, true) }
                    (undo["readerSectionOrder"] as? JsonPrimitive)?.contentOrNull?.let { stored ->
                        val order = stored.split(",").filter { it.isNotBlank() }
                        if (order.isNotEmpty()) LayoutConfig.setReaderSectionOrder(context, order)
                    }
                    (undo["readerHiddenSections"] as? JsonPrimitive)?.contentOrNull?.let { stored ->
                        val target = stored.split(",").filter { it.isNotBlank() }.toSet()
                        LayoutConfig.readerHiddenSections.value.toList().forEach { key ->
                            if (key !in target) LayoutConfig.setReaderSectionHidden(context, key, false)
                        }
                        target.forEach { key -> LayoutConfig.setReaderSectionHidden(context, key, true) }
                    }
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
            put("readerPageMode", ReaderSettingsState.pageMode.value)
            put("readerVolumeKeys", ReaderSettingsState.volumeKeysEnabled.value.toString())
            put("dockOrder", LayoutConfig.dockOrder.value.joinToString(","))
            put("dockHiddenKeys", LayoutConfig.dockHiddenKeys.value.joinToString(","))
            putJsonArray("hiddenSections") {
                LayoutConfig.homeHiddenSections.value.forEach { add(JsonPrimitive(it)) }
            }
            put("detailSectionOrder", LayoutConfig.detailSectionOrder.value.joinToString(","))
            put("detailHiddenSections", LayoutConfig.detailHiddenSections.value.joinToString(","))
            put("readerSectionOrder", LayoutConfig.readerSectionOrder.value.joinToString(","))
            put("readerHiddenSections", LayoutConfig.readerHiddenSections.value.joinToString(","))
        }
        args.boolOpt("hideDescription")?.let { LayoutConfig.setDetailHideDescription(context, it) }
        args.boolOpt("hideComments")?.let { LayoutConfig.setDetailHideComments(context, it) }
        args.str("readerPageMode").takeIf { it.isNotBlank() }?.let { ReaderSettingsState.setPageMode(context, it) }
        args.boolOpt("readerVolumeKeys")?.let { ReaderSettingsState.setVolumeKeysEnabled(context, it) }
        (args["dockOrder"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.takeIf { it.isNotEmpty() }?.let { LayoutConfig.setDockOrder(context, it) }
        (args["hideDockKeys"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setDockKeyHidden(context, it, true) }
        (args["showDockKeys"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setDockKeyHidden(context, it, false) }
        (args["hideHomeSections"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setHomeSectionHidden(context, it, true) }
        (args["showHomeSections"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setHomeSectionHidden(context, it, false) }
        (args["detailSectionOrder"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.filter { it in setOf("info", "description", "actions", "chapters", "comments", "plugins") }
            ?.takeIf { it.isNotEmpty() }
            ?.let { LayoutConfig.setDetailSectionOrder(context, it) }
        (args["hideDetailSections"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setDetailSectionHidden(context, it, true) }
        (args["showDetailSections"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setDetailSectionHidden(context, it, false) }
        (args["readerSectionOrder"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.filter { it in setOf("pluginActions", "chapterNav") }
            ?.takeIf { it.isNotEmpty() }
            ?.let { LayoutConfig.setReaderSectionOrder(context, it) }
        (args["hideReaderSections"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setReaderSectionHidden(context, it, true) }
        (args["showReaderSections"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.forEach { LayoutConfig.setReaderSectionHidden(context, it, false) }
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
        val contributes = args["contributes"] as? JsonObject
        require(actions.isNotEmpty() || (contributes != null && contributes.isNotEmpty())) {
            "插件至少需要动作按钮或界面贡献（contributes）之一"
        }
        actions.forEach { (actionId, _) ->
            require(script.contains("function $actionId") || script.contains("function onAction") || script.contains("function onEvent")) {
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
            if (actions.isNotEmpty()) {
                putJsonArray("actions") {
                    actions.forEach { (actionId, title) ->
                        add(buildJsonObject {
                            put("id", actionId)
                            put("title", title)
                        })
                    }
                }
            }
            if (contributes != null && contributes.isNotEmpty()) {
                put("contributes", contributes)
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
