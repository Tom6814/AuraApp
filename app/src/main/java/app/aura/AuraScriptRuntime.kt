package app.aura

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context as AndroidContext
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.ClassShutter
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.Function
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject

/**
 * 脚本插件沙箱运行时（Rhino 纯 JVM 解释执行）：
 * - 禁止一切 Java 类访问（ClassShutter 全拒）
 * - 解释模式 + 指令数上限，超时/死循环会被终止
 * - 插件只能通过 aura.* 宿主接口触碰系统能力，权限在宿主侧强制校验
 */
object AuraScriptRuntime {

    interface HostBridge {
        fun log(message: String)
        fun notify(title: String, body: String): String
        fun setPref(key: String, value: String)
        fun getPref(key: String): String?

        /** 读取最近阅读历史，JSON 数组字符串。可选能力，默认空。 */
        fun history(): String = "[]"

        /** 受限联网 GET，返回响应体。默认拒绝。 */
        fun httpGet(url: String): String = throw SecurityException("插件没有 NetworkAccess 权限")

        /** 请求打开本插件的某个页面。返回 null 表示已受理。 */
        fun openPage(pageId: String): String? = null

        /** 目录服务：搜索漫画。参数 JSON {source,query,page}，返回结果 JSON。默认空。 */
        fun catalogSearch(payload: String): String = "[]"

        /** 目录服务：首页推荐。参数 JSON {source}，返回区块 JSON。默认空。 */
        fun catalogHome(payload: String): String = "[]"

        /** 阅读器设置 JSON {pageMode, volumeKeysEnabled}。 */
        fun readerSettings(): String = "{}"

        /** 修改阅读器设置。payload JSON {pageMode?|volumeKeysEnabled?}，返回 null 成功。 */
        fun setReaderSetting(payload: String): String? = "宿主不支持阅读器设置"

        /** 加载 WASM 模块（base64）。返回 null 成功，否则错误信息。 */
        fun wasmLoad(key: String, base64: String): String? = "宿主不支持 WASM"

        /** 调用 WASM 导出函数。参数 JSON {key,fn,args:[int]}，返回数值字符串。 */
        fun wasmCall(payload: String): String = "0"

        /** 运行时状态快照 JSON（当前阅读器/标记等）。 */
        fun runtime(): String = "{}"

        /** 给当前章节打标记。payload JSON {note}，返回结果 JSON。 */
        fun addMark(payload: String): String = org.json.JSONObject().put("error", "宿主不支持标记").toString()

        /** 当前章节标记列表 JSON 数组。 */
        fun listMarks(): String = "[]"

        /** 页面结构树 JSON。payload {page}——AI 改页面前先读它。 */
        fun pageTree(payload: String): String = org.json.JSONObject().put("error", "宿主不支持页面树").toString()

        /** 页面结构补丁。payload {page, order?, hide?, show?}——重排/显隐区块。 */
        fun patchPage(payload: String): String = org.json.JSONObject().put("error", "宿主不支持页面补丁").toString()

        /** 漫画详情 JSON。payload {source,id}。 */
        fun comicDetail(payload: String): String = "{}"

        /** 漫画评论 JSON 数组。payload {source,id,page}。 */
        fun comicComments(payload: String): String = "[]"

        /** 收藏列表 JSON。payload {source,page}。 */
        fun favorites(payload: String): String = "[]"

        /** 设置收藏。payload {source,id,favorite}。 */
        fun setFavorite(payload: String): String = "{}"

        /** 调宿主配置的 AI 大脑（密钥不出沙箱）。payload {prompt}，返回 {text} 或 {error}。 */
        fun aiAsk(payload: String): String = org.json.JSONObject().put("error", "宿主不支持 AI").toString()

        /** 发评论。payload {source,id,content,replyTo?}。 */
        fun postComment(payload: String): String = "{}"

        /** 签到。payload {source}。 */
        fun checkin(payload: String): String = "{}"

        /** 账户绑定状态。payload {source}。 */
        fun accountState(payload: String): String = "{}"

        /** 小说列表/搜索/详情。 */
        fun novelList(payload: String): String = "[]"
        fun novelSearch(payload: String): String = "[]"
        fun novelDetail(payload: String): String = "{}"

        /** 打开漫画详情页（导航动作）。payload {source,id}。 */
        fun openComic(payload: String): String? = "宿主不支持导航"

        /** 下载队列状态 JSON。 */
        fun downloads(): String = "[]"
    }

    sealed interface InvokeResult {
        data class Ok(val value: String?) : InvokeResult
        data class Error(val message: String) : InvokeResult
    }

    private const val MAX_INSTRUCTIONS = 1_500_000

    private class SandboxFactory : ContextFactory() {
        override fun makeContext(): Context {
            val cx = super.makeContext()
            cx.optimizationLevel = -1
            cx.instructionObserverThreshold = 50_000
            cx.setClassShutter(ClassShutter { false })
            return cx
        }

        override fun observeInstructionCount(cx: Context, instructionCount: Int) {
            if (instructionCount > MAX_INSTRUCTIONS) {
                throw RuntimeException("脚本执行超限，已终止")
            }
        }
    }

    private val factory = SandboxFactory()

    private const val PRELUDE = """
        var aura = {
            log: function(message) { _host_call('log', String(message)); },
            notify: function(title, body) {
                var result = _host_call('notify', JSON.stringify({title: String(title), body: String(body)}));
                if (result !== null && result !== undefined && result !== 'ok') { throw new Error(String(result)); }
            },
            setPref: function(key, value) { _host_call('setPref', JSON.stringify({key: String(key), value: String(value)})); },
            getPref: function(key) { return _host_call('getPref', String(key)); },
            history: function() {
                var raw = _host_call('history', '');
                try { return JSON.parse(raw || '[]'); } catch (e) { return []; }
            },
            openPage: function(pageId) { return _host_call('openPage', String(pageId)); },
            catalogSearch: function(source, query, page) {
                var raw = _host_call('catalogSearch', JSON.stringify({source: source, query: query, page: page || 1}));
                try { return JSON.parse(raw || '[]'); } catch (e) { return []; }
            },
            wasmLoad: function(key, base64) {
                var result = _host_call('wasmLoad', JSON.stringify({key: key, base64: base64}));
                if (result !== null && result !== undefined && result !== '' && result !== 'ok') { throw new Error(String(result)); }
            },
            wasmCall: function(key, fn, args) {
                var raw = _host_call('wasmCall', JSON.stringify({key: key, fn: fn, args: args || []}));
                return Number(raw || 0);
            },
            catalogHome: function(source) {
                var raw = _host_call('catalogHome', JSON.stringify({source: source}));
                try { return JSON.parse(raw || '[]'); } catch (e) { return []; }
            },
            readerSettings: function() {
                var raw = _host_call('readerSettings', '');
                try { return JSON.parse(raw || '{}'); } catch (e) { return {}; }
            },
            setReaderSetting: function(key, value) {
                var result = _host_call('setReaderSetting', JSON.stringify({key: key, value: value}));
                if (result !== null && result !== undefined && result !== '') { throw new Error(String(result)); }
            },
            runtime: function() {
                var raw = _host_call('runtime', '');
                try { return JSON.parse(raw || '{}'); } catch (e) { return {}; }
            },
            addMark: function(note) {
                var raw = _host_call('addMark', JSON.stringify({note: String(note || '')}));
                try {
                    var r = JSON.parse(raw || '{}');
                    if (r.error) throw new Error(String(r.error));
                    return r;
                } catch (e) { throw new Error(String(e && e.message || e)); }
            },
            listMarks: function() {
                var raw = _host_call('listMarks', '');
                try { return JSON.parse(raw || '[]'); } catch (e) { return []; }
            },
            comicDetail: function(source, id) {
                var raw = _host_call('comicDetail', JSON.stringify({source: source, id: String(id)}));
                try { return JSON.parse(raw || '{}'); } catch (e) { return {}; }
            },
            comicComments: function(source, id, page) {
                var raw = _host_call('comicComments', JSON.stringify({source: source, id: String(id), page: page || 1}));
                try { return JSON.parse(raw || '[]'); } catch (e) { return []; }
            },
            favorites: function(source, page) {
                var raw = _host_call('favorites', JSON.stringify({source: source, page: page || 1}));
                try { return JSON.parse(raw || '[]'); } catch (e) { return []; }
            },
            setFavorite: function(source, id, fav) {
                var raw = _host_call('setFavorite', JSON.stringify({source: source, id: String(id), favorite: !!fav}));
                try { var r = JSON.parse(raw || '{}'); if (r.error) throw new Error(String(r.error)); return r; } catch (e) { throw new Error(String(e && e.message || e)); }
            },
            postComment: function(source, id, content, replyTo) {
                var raw = _host_call('postComment', JSON.stringify({source: source, id: String(id), content: String(content || ''), replyTo: replyTo || null}));
                try { var r = JSON.parse(raw || '{}'); if (r.error) throw new Error(String(r.error)); return r; } catch (e) { throw new Error(String(e && e.message || e)); }
            },
            checkin: function(source) {
                var raw = _host_call('checkin', JSON.stringify({source: source}));
                try { return JSON.parse(raw || '{}'); } catch (e) { return {}; }
            },
            accountState: function(source) {
                var raw = _host_call('accountState', JSON.stringify({source: source}));
                try { return JSON.parse(raw || '{}'); } catch (e) { return {}; }
            },
            novelList: function(source, page) {
                var raw = _host_call('novelList', JSON.stringify({source: source, page: page || 1}));
                try { return JSON.parse(raw || '[]'); } catch (e) { return []; }
            },
            novelSearch: function(source, query, page) {
                var raw = _host_call('novelSearch', JSON.stringify({source: source, query: query, page: page || 1}));
                try { return JSON.parse(raw || '[]'); } catch (e) { return []; }
            },
            novelDetail: function(source, id) {
                var raw = _host_call('novelDetail', JSON.stringify({source: source, id: String(id)}));
                try { return JSON.parse(raw || '{}'); } catch (e) { return {}; }
            },
            openComic: function(source, id) {
                return _host_call('openComic', JSON.stringify({source: source, id: String(id)}));
            },
            downloads: function() {
                var raw = _host_call('downloads', '');
                try { return JSON.parse(raw || '[]'); } catch (e) { return []; }
            },
            aiAsk: function(prompt) {
                var raw = _host_call('aiAsk', JSON.stringify({prompt: String(prompt || '')}));
                try { var r = JSON.parse(raw || '{}'); if (r.error) throw new Error(String(r.error)); return String(r.text || ''); } catch (e) { throw new Error(String(e && e.message || e)); }
            },
            httpGet: function(url) {
                var result = _host_call('httpGet', String(url));
                if (result !== null && result !== undefined && result.indexOf('错误：') === 0) { throw new Error(result); }
                return result;
            }
        };
    """

    fun invoke(
        script: String,
        bridge: HostBridge,
        function: String,
        argument: String?,
    ): InvokeResult {
        val cx = factory.enterContext()
        return try {
            val scope = cx.initSafeStandardObjects(null, true)
            val hostFn = object : BaseFunction() {
                override fun call(
                    callCx: Context,
                    callScope: Scriptable,
                    thisObj: Scriptable?,
                    args: Array<out Any?>,
                ): Any? {
                    val name = args.getOrNull(0)?.let(Context::toString) ?: return null
                    val payload = args.getOrNull(1)?.let(Context::toString)
                    return runCatching { dispatch(bridge, name, payload) }
                        .getOrElse { "错误：${it.message ?: "宿主调用失败"}" }
                }
            }
            ScriptableObject.putProperty(scope, "_host_call", hostFn)
            cx.evaluateString(scope, PRELUDE, "prelude.js", 1, null)
            cx.evaluateString(scope, script, "main.js", 1, null)
            var candidate = ScriptableObject.getProperty(scope, function)
            var effectiveArgument = argument
            var useEventConvention = false
            if (candidate !is Function && function != "onAction") {
                candidate = ScriptableObject.getProperty(scope, "onAction")
                effectiveArgument = function
            }
            if (candidate !is Function) {
                // AI 契约与页面会话的统一事件约定：onEvent(action, payload)
                candidate = ScriptableObject.getProperty(scope, "onEvent")
                if (candidate is Function) {
                    useEventConvention = true
                    effectiveArgument = function
                }
            }
            if (candidate !is Function) {
                return InvokeResult.Error("插件没有定义 $function()、onAction() 或 onEvent()")
            }
            val callArgs = if (useEventConvention) arrayOf(effectiveArgument, argument) else arrayOf(effectiveArgument)
            val result = (candidate as Function).call(cx, scope, scope, callArgs)
            InvokeResult.Ok(if (result == org.mozilla.javascript.Undefined.instance) null else result?.toString())
        } catch (error: Throwable) {
            InvokeResult.Error(error.message ?: "脚本执行失败")
        } finally {
            Context.exit()
        }
    }

    // ---------- 页面会话：作用域保活，支持声明式 UI 渲染 ----------

    class ScriptSession(
        private val script: String,
        private val bridge: HostBridge,
    ) {
        private var cx: Context? = null
        private var scope: Scriptable? = null
        private val executor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "aura-script-session").apply { isDaemon = true }
        }

        fun start(): String? = runOnThread {
            val context = factory.enterContext()
            val scopeObj = context.initSafeStandardObjects(null, true)
            ScriptableObject.putProperty(scopeObj, "_host_call", buildHostFn())
            context.evaluateString(scopeObj, PRELUDE, "prelude.js", 1, null)
            context.evaluateString(scopeObj, script, "main.js", 1, null)
            cx = context
            scope = scopeObj
            null
        }

        /** 调用指定函数并把返回值 JSON 化。 */
        fun callJson(functionName: String, argument: String?): String? = runOnThread {
            val context = cx ?: return@runOnThread null
            val scopeObj = scope ?: return@runOnThread null
            val candidate = ScriptableObject.getProperty(scopeObj, functionName)
            if (candidate !is Function) return@runOnThread null
            val result = candidate.call(context, scopeObj, scopeObj, arrayOf(argument))
            ScriptableObject.putProperty(scopeObj, "__page_result", result)
            val json = context.evaluateString(
                scopeObj,
                "JSON.stringify(typeof __page_result === 'undefined' ? null : __page_result)",
                "stringify.js",
                1,
                null,
            )
            json?.toString()
        }

        /** 双参版本：onEvent(action, payload) 这类契约用。 */
        fun callJson2(functionName: String, arg1: String?, arg2: String?): String? = runOnThread {
            val context = cx ?: return@runOnThread null
            val scopeObj = scope ?: return@runOnThread null
            val candidate = ScriptableObject.getProperty(scopeObj, functionName)
            if (candidate !is Function) return@runOnThread null
            val result = candidate.call(context, scopeObj, scopeObj, arrayOf(arg1, arg2))
            ScriptableObject.putProperty(scopeObj, "__page_result", result)
            val json = context.evaluateString(
                scopeObj,
                "JSON.stringify(typeof __page_result === 'undefined' ? null : __page_result)",
                "stringify.js",
                1,
                null,
            )
            json?.toString()
        }

        fun callJson3(functionName: String, arg1: String?, arg2: String?, arg3: String?): String? = runOnThread {
            val context = cx ?: return@runOnThread null
            val scopeObj = scope ?: return@runOnThread null
            val candidate = ScriptableObject.getProperty(scopeObj, functionName)
            if (candidate !is Function) return@runOnThread null
            val result = candidate.call(context, scopeObj, scopeObj, arrayOf(arg1, arg2, arg3))
            ScriptableObject.putProperty(scopeObj, "__page_result", result)
            val json = context.evaluateString(
                scopeObj,
                "JSON.stringify(typeof __page_result === 'undefined' ? null : __page_result)",
                "stringify.js",
                1,
                null,
            )
            json?.toString()
        }

        fun hasFunction(functionName: String): Boolean = runOnThread {
            val scopeObj = scope ?: return@runOnThread false
            ScriptableObject.getProperty(scopeObj, functionName) is Function
        } ?: false

        fun close() {
            executor.shutdown()
        }

        private fun <T> runOnThread(block: () -> T): T? {
            return runCatching {
                executor.submit<T> { block() }.get(10, java.util.concurrent.TimeUnit.SECONDS)
            }.getOrNull()
        }

        private fun buildHostFn(): BaseFunction {
            return object : BaseFunction() {
                override fun call(
                    callCx: Context,
                    callScope: Scriptable,
                    thisObj: Scriptable?,
                    args: Array<out Any?>,
                ): Any? {
                    val name = args.getOrNull(0)?.let(Context::toString) ?: return null
                    val payload = args.getOrNull(1)?.let(Context::toString)
                    return runCatching { dispatch(bridge, name, payload) }
                        .getOrElse { "错误：${it.message ?: "宿主调用失败"}" }
                }
            }
        }
    }

    private fun dispatch(bridge: HostBridge, name: String, payload: String?): String? {
        return when (name) {
            "log" -> {
                bridge.log(payload.orEmpty())
                null
            }
            "notify" -> {
                val json = org.json.JSONObject(payload ?: "{}")
                bridge.notify(json.optString("title"), json.optString("body"))
            }
            "setPref" -> {
                val json = org.json.JSONObject(payload ?: "{}")
                bridge.setPref(json.optString("key"), json.optString("value"))
                null
            }
            "getPref" -> bridge.getPref(payload.orEmpty())
            "history" -> bridge.history()
            "httpGet" -> bridge.httpGet(payload.orEmpty())
            "openPage" -> bridge.openPage(payload.orEmpty())
            "wasmLoad" -> {
                val json = org.json.JSONObject(payload ?: "{}")
                bridge.wasmLoad(json.optString("key"), json.optString("base64"))
            }
            "wasmCall" -> bridge.wasmCall(payload.orEmpty())
            "catalogSearch" -> bridge.catalogSearch(payload.orEmpty())
            "catalogHome" -> bridge.catalogHome(payload.orEmpty())
            "readerSettings" -> bridge.readerSettings()
            "setReaderSetting" -> bridge.setReaderSetting(payload.orEmpty())
            "runtime" -> bridge.runtime()
            "addMark" -> bridge.addMark(payload.orEmpty())
            "listMarks" -> bridge.listMarks()
            "comicDetail" -> bridge.comicDetail(payload.orEmpty())
            "comicComments" -> bridge.comicComments(payload.orEmpty())
            "favorites" -> bridge.favorites(payload.orEmpty())
            "setFavorite" -> bridge.setFavorite(payload.orEmpty())
            "aiAsk" -> bridge.aiAsk(payload.orEmpty())
            "postComment" -> bridge.postComment(payload.orEmpty())
            "checkin" -> bridge.checkin(payload.orEmpty())
            "accountState" -> bridge.accountState(payload.orEmpty())
            "novelList" -> bridge.novelList(payload.orEmpty())
            "novelSearch" -> bridge.novelSearch(payload.orEmpty())
            "novelDetail" -> bridge.novelDetail(payload.orEmpty())
            "openComic" -> bridge.openComic(payload.orEmpty()).orEmpty()
            "downloads" -> bridge.downloads()
            else -> "未知宿主接口：$name"
        }
    }
}

/** 脚本插件的宿主能力实现：权限在这里强制校验。 */
class ScriptPluginHostBridge(
    private val appContext: AndroidContext,
    private val pluginId: String,
    private val permissions: Set<app.aura.core.plugin.PluginPermission>,
    private val sink: (String) -> Unit,
    private val historyProvider: (suspend () -> String)? = null,
    private val catalogSearcher: (suspend (source: String, query: String, page: Int) -> String)? = null,
    private val catalogHomeProvider: (suspend (source: String) -> String)? = null,
) : AuraScriptRuntime.HostBridge {

    override fun httpGet(url: String): String {
        val granted = app.aura.core.plugin.PluginPermission.Network in permissions ||
            app.aura.core.plugin.PluginPermission.NetworkAnyHost in permissions
        if (!granted) {
            throw SecurityException("插件没有 Network 权限")
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw SecurityException("只允许 http/https 请求")
        }
        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        val request = okhttp3.Request.Builder()
            .url(url)
            .header("User-Agent", "AuraApp-Plugin/1.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw java.io.IOException("上游返回 ${response.code}")
            }
            val body = response.body?.bytes() ?: return ""
            if (body.size > 2 * 1024 * 1024) {
                throw java.io.IOException("响应超过 2MiB 限制")
            }
            return body.decodeToString()
        }
    }

    override fun catalogSearch(payload: String): String {
        val searcher = catalogSearcher ?: return "[]"
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                searcher(json.optString("source", "JM"), json.optString("query"), json.optInt("page", 1))
            }
        }.getOrDefault("[]")
    }

    override fun catalogHome(payload: String): String {
        val provider = catalogHomeProvider ?: return "[]"
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking { provider(json.optString("source", "JM")) }
        }.getOrDefault("[]")
    }

    private fun parseSource(raw: String): app.aura.core.domain.ContentSource {
        return runCatching { app.aura.core.domain.ContentSource.valueOf(raw) }
            .getOrDefault(app.aura.core.domain.ContentSource.Jm)
    }

    override fun comicDetail(payload: String): String {
        val provider = AuraProviders.current ?: return "{}"
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                val d = provider.catalog.comic(parseSource(json.optString("source", "Jm")), json.optString("id"))
                val chapters = org.json.JSONArray()
                d.chapters.forEach { c ->
                    chapters.put(org.json.JSONObject().put("id", c.id).put("title", c.title))
                }
                org.json.JSONObject()
                    .put("id", d.summary.id)
                    .put("title", d.summary.title)
                    .put("author", d.summary.author ?: "")
                    .put("coverUrl", d.summary.coverUrl ?: "")
                    .put("tags", org.json.JSONArray(d.summary.tags))
                    .put("description", d.description ?: "")
                    .put("isFavorite", d.isFavorite ?: false)
                    .put("chapters", chapters)
                    .toString()
            }
        }.getOrElse { org.json.JSONObject().put("error", it.message ?: "详情获取失败").toString() }
    }

    override fun comicComments(payload: String): String {
        val provider = AuraProviders.current ?: return "[]"
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                val page = provider.catalog.comments(parseSource(json.optString("source", "Jm")), json.optString("id"), json.optInt("page", 1))
                val array = org.json.JSONArray()
                page.items.forEach { c ->
                    array.put(org.json.JSONObject()
                        .put("id", c.id).put("author", c.author).put("content", c.content)
                        .put("createdAt", c.createdAt ?: "").put("likes", c.likes).put("replyCount", c.replyCount))
                }
                array.toString()
            }
        }.getOrElse { "[]" }
    }

    override fun favorites(payload: String): String {
        val provider = AuraProviders.current ?: return "[]"
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                val page = provider.account.favorites(parseSource(json.optString("source", "Jm")), json.optInt("page", 1))
                val array = org.json.JSONArray()
                page.items.forEach { c ->
                    array.put(org.json.JSONObject().put("id", c.id).put("title", c.title).put("author", c.author ?: ""))
                }
                array.toString()
            }
        }.getOrElse { "[]" }
    }

    override fun setFavorite(payload: String): String {
        val provider = AuraProviders.current
            ?: return org.json.JSONObject().put("error", "数据源未就绪").toString()
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                provider.account.setFavorite(parseSource(json.optString("source", "Jm")), json.optString("id"), json.optBoolean("favorite"))
                org.json.JSONObject().put("ok", true).toString()
            }
        }.getOrElse { org.json.JSONObject().put("error", it.message ?: "收藏操作失败").toString() }
    }

    override fun postComment(payload: String): String {
        val provider = AuraProviders.current
            ?: return org.json.JSONObject().put("error", "数据源未就绪").toString()
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                provider.account.postComment(
                    parseSource(json.optString("source", "Jm")),
                    json.optString("id"),
                    json.optString("content"),
                    json.optString("replyTo").takeIf { it.isNotBlank() && it != "null" },
                )
                org.json.JSONObject().put("ok", true).toString()
            }
        }.getOrElse { org.json.JSONObject().put("error", it.message ?: "评论发布失败").toString() }
    }

    override fun checkin(payload: String): String {
        val provider = AuraProviders.current
            ?: return org.json.JSONObject().put("error", "数据源未就绪").toString()
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                val result = provider.account.checkin(parseSource(json.optString("source", "Jm")))
                org.json.JSONObject().put("ok", true).put("message", result.toString()).toString()
            }
        }.getOrElse { org.json.JSONObject().put("error", it.message ?: "签到失败").toString() }
    }

    override fun accountState(payload: String): String {
        val provider = AuraProviders.current ?: return "{}"
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                provider.account.state(parseSource(json.optString("source", "Jm"))).toString()
            }
        }.getOrDefault("{}")
    }

    override fun novelList(payload: String): String {
        val provider = AuraProviders.current ?: return "[]"
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                val page = provider.novel.list(parseSource(json.optString("source", "Jm")), json.optInt("page", 1))
                val array = org.json.JSONArray()
                page.items.forEach { n ->
                    array.put(org.json.JSONObject().put("id", n.id).put("title", n.title))
                }
                array.toString()
            }
        }.getOrDefault("[]")
    }

    override fun novelSearch(payload: String): String {
        val provider = AuraProviders.current ?: return "[]"
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                val page = provider.novel.search(parseSource(json.optString("source", "Jm")), json.optString("query"), json.optInt("page", 1))
                val array = org.json.JSONArray()
                page.items.forEach { n ->
                    array.put(org.json.JSONObject().put("id", n.id).put("title", n.title))
                }
                array.toString()
            }
        }.getOrDefault("[]")
    }

    override fun novelDetail(payload: String): String {
        val provider = AuraProviders.current ?: return "{}"
        val json = org.json.JSONObject(payload)
        return runCatching {
            kotlinx.coroutines.runBlocking {
                val d = provider.novel.novel(parseSource(json.optString("source", "Jm")), json.optString("id"))
                org.json.JSONObject().put("title", d.toString().take(200)).toString()
            }
        }.getOrDefault("{}")
    }

    override fun downloads(): String {
        return runCatching {
            AndroidDownloadStore.queueJson(appContext)
        }.getOrDefault("[]")
    }

    override fun aiAsk(payload: String): String {
        val prompt = runCatching { org.json.JSONObject(payload).optString("prompt") }.getOrDefault("")
        if (prompt.isBlank()) return org.json.JSONObject().put("error", "prompt 为空").toString()
        if (prompt.length > 4000) return org.json.JSONObject().put("error", "prompt 过长").toString()
        return runCatching {
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeout(30_000) {
                    val text = AiBridgeAsk.ask(appContext, prompt)
                    if (text != null) org.json.JSONObject().put("text", text).toString()
                    else org.json.JSONObject().put("error", "AI 未配置或请求失败").toString()
                }
            }
        }.getOrElse { org.json.JSONObject().put("error", it.message ?: "AI 调用失败").toString() }
    }

    override fun runtime(): String = RuntimeState.snapshotJson(appContext)

    override fun addMark(payload: String): String {
        return try {
            val note = org.json.JSONObject(payload).optString("note")
            require(note.isNotBlank()) { "标记内容为空" }
            val result = RuntimeState.addMark(appContext, note)
            // 平台级反馈：标记成功必须让用户看得见——零反馈会被当成坏了
            val page = result.optInt("pageIndex") + 1
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(appContext, "已标记第 $page 页", android.widget.Toast.LENGTH_SHORT).show()
            }
            result.toString()
        } catch (e: Exception) {
            org.json.JSONObject().put("error", e.message ?: "标记失败").toString()
        }
    }

    override fun listMarks(): String = RuntimeState.marksJson(appContext).toString()

    override fun pageTree(payload: String): String {
        val page = org.json.JSONObject(payload.ifBlank { "{}" }).optString("page")
        return when (page) {
            "reader" -> org.json.JSONObject()
                .put("page", "reader")
                .put("order", org.json.JSONArray(LayoutConfig.readerSectionOrder.value.toList()))
                .put("hidden", org.json.JSONArray(LayoutConfig.readerHiddenSections.value.toList()))
                .put("sections", org.json.JSONArray()
                    .put(org.json.JSONObject().put("id", "pluginActions").put("label", "插件动作行"))
                    .put(org.json.JSONObject().put("id", "chapterNav").put("label", "章节导航行")))
                .toString()
            "detail" -> org.json.JSONObject()
                .put("page", "detail")
                .put("order", org.json.JSONArray(LayoutConfig.detailSectionOrder.value.toList()))
                .put("hidden", org.json.JSONArray(LayoutConfig.detailHiddenSections.value.toList()))
                .put("sections", org.json.JSONArray()
                    .put(org.json.JSONObject().put("id", "info").put("label", "封面与标题"))
                    .put(org.json.JSONObject().put("id", "description").put("label", "简介"))
                    .put(org.json.JSONObject().put("id", "actions").put("label", "操作按钮（收藏/评论跳转）"))
                    .put(org.json.JSONObject().put("id", "chapters").put("label", "章节列表"))
                    .put(org.json.JSONObject().put("id", "comments").put("label", "评论区"))
                    .put(org.json.JSONObject().put("id", "plugins").put("label", "插件模块区")))
                .toString()
            else -> org.json.JSONObject().put("error", "页面 $page 尚未解构——目前支持：detail/reader").toString()
        }
    }

    override fun patchPage(payload: String): String {
        val json = org.json.JSONObject(payload.ifBlank { "{}" })
        val page = json.optString("page")
        val validSections: Set<String>
        val applyOrder: (List<String>) -> Unit
        val applyHidden: (String, Boolean) -> Unit
        val currentOrder: List<String>
        when (page) {
            "detail" -> {
                validSections = setOf("info", "description", "actions", "chapters", "comments", "plugins")
                applyOrder = { LayoutConfig.setDetailSectionOrder(appContext, it) }
                applyHidden = { key, hidden -> LayoutConfig.setDetailSectionHidden(appContext, key, hidden) }
                currentOrder = LayoutConfig.detailSectionOrder.value
            }
            "reader" -> {
                validSections = setOf("pluginActions", "chapterNav")
                applyOrder = { LayoutConfig.setReaderSectionOrder(appContext, it) }
                applyHidden = { key, hidden -> LayoutConfig.setReaderSectionHidden(appContext, key, hidden) }
                currentOrder = LayoutConfig.readerSectionOrder.value
            }
            else -> return org.json.JSONObject().put("error", "页面 $page 尚未解构——目前支持：detail/reader").toString()
        }
        val orderArr = json.optJSONArray("order")
        if (orderArr != null) {
            val order = (0 until orderArr.length()).map { orderArr.getString(it) }
            val cleaned = order.filter { it in validSections }
            if (cleaned.isNotEmpty()) {
                applyOrder(cleaned)
            }
        }
        json.optJSONArray("hide")?.let { arr ->
            for (i in 0 until arr.length()) {
                applyHidden(arr.getString(i), true)
            }
        }
        json.optJSONArray("show")?.let { arr ->
            for (i in 0 until arr.length()) {
                applyHidden(arr.getString(i), false)
            }
        }
        return org.json.JSONObject().put("ok", true)
            .put("order", org.json.JSONArray(currentOrder.toList()))
            .toString()
    }

    override fun readerSettings(): String {
        return org.json.JSONObject()
            .put("pageMode", ReaderSettingsState.pageMode.value)
            .put("volumeKeysEnabled", ReaderSettingsState.volumeKeysEnabled.value)
            .toString()
    }

    override fun setReaderSetting(payload: String): String? {
        val json = org.json.JSONObject(payload.ifBlank { "{}" })
        return when (json.optString("key")) {
            "pageMode" -> {
                val mode = json.optString("value")
                if (mode in setOf("webtoon", "ltr", "rtl")) {
                    ReaderSettingsState.setPageMode(appContext, mode)
                    null
                } else "未知翻页模式：$mode（可选 webtoon/ltr/rtl）"
            }
            "volumeKeys" -> {
                ReaderSettingsState.setVolumeKeysEnabled(appContext, json.optString("value") == "true")
                null
            }
            else -> "未知阅读器设置项：${json.optString("key")}"
        }
    }

    override fun wasmLoad(key: String, base64: String): String? {
        return runCatching {
            val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
            AuraWasmRuntime.load("$pluginId:$key", bytes)
            null
        }.getOrElse { it.message ?: "WASM 加载失败" }
    }

    override fun wasmCall(payload: String): String {
        val json = org.json.JSONObject(payload)
        val argsJson = json.optJSONArray("args")
        val args = LongArray(argsJson?.length() ?: 0) { index -> argsJson?.optLong(index) ?: 0L }
        return runCatching {
            AuraWasmRuntime.call("$pluginId:${json.optString("key")}", json.optString("fn"), args).toString()
        }.getOrElse { "0" }
    }

    override fun openPage(pageId: String): String? {
        PluginNavigator.open(pluginId, pageId)
        return null
    }

    override fun openComic(payload: String): String? {
        val json = org.json.JSONObject(payload)
        return ComicNavigator.open(json.optString("source", "Jm"), json.optString("id"))
    }

    override fun history(): String {
        val provider = historyProvider ?: return "[]"
        return runCatching {
            kotlinx.coroutines.runBlocking { provider() }
        }.getOrDefault("[]")
    }

    override fun log(message: String) {
        sink(message.take(500))
    }

    override fun notify(title: String, body: String): String {
        if (app.aura.core.plugin.PluginPermission.SystemNotifications !in permissions) {
            return "插件没有 SystemNotifications 权限"
        }
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return "系统通知服务不可用"
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return "App 还没有通知权限；请在系统设置里允许 AuraApp 通知"
            }
        }
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel("plugin", "插件通知", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val notification = NotificationCompat.Builder(appContext, "plugin")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title.ifBlank { "插件通知" }.take(80))
            .setContentText(body.take(240))
            .setAutoCancel(true)
            .build()
        manager.notify((pluginId.hashCode() and 0xFFFF) + (System.currentTimeMillis() % 1000).toInt(), notification)
        return "ok"
    }

    override fun setPref(key: String, value: String) {
        if (key.length > 64 || value.length > 2048) {
            return
        }
        prefs().edit().putString(key, value).apply()
    }

    override fun getPref(key: String): String? = prefs().getString(key, null)

    private fun prefs() = appContext.getSharedPreferences("aura_plugin_data_$pluginId", AndroidContext.MODE_PRIVATE)
}

/** 漫画详情导航全局分发：UI 层注册 handler，插件 aura.openComic 走到这里。 */
object ComicNavigator {
    @Volatile
    private var handler: ((source: String, id: String) -> String?)? = null

    fun register(handlerFunc: (source: String, id: String) -> String?) {
        handler = handlerFunc
    }

    fun open(source: String, id: String): String? {
        val h = handler ?: return "导航未就绪"
        return h(source, id)
    }
}

/** 插件导航全局分发：UI 层注册处理器，脚本 aura.openPage 走到这里。 */
object PluginNavigator {
    @Volatile
    var handler: ((pluginId: String, pageId: String) -> Unit)? = null

    /** 从贡献注册表解析页面标题（统一各入口显示）。 */
    fun titleOf(pluginId: String, pageId: String): String? {
        val pages = AuraKernel.contributions.contributions(app.aura.core.kernel.ContributionSlots.PAGES)
        val match = pages.firstOrNull { it.pluginId == pluginId && it.id == pageId }
        return match?.payload?.get("title")?.jsonPrimitive?.contentOrNull
    }

    fun open(pluginId: String, pageId: String) {
        val callback = handler ?: return
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            callback(pluginId, pageId)
        }
    }
}
