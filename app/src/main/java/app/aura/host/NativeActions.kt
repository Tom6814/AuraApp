package app.aura.host

import app.aura.AuraCore
import app.aura.ai.AiClient
import app.aura.core.domain.ClientMode
import app.aura.core.domain.ComicSummary
import app.aura.core.domain.ContentSource
import app.aura.core.domain.Credentials
import app.aura.core.domain.NovelSummary
import app.aura.core.domain.ReaderSettings
import app.aura.core.domain.SourceInfo
import app.aura.data.JsonCodec
import app.aura.data.array
import app.aura.data.json
import app.aura.data.objects
import app.aura.data.text
import app.aura.download.DownloadEntry
import app.aura.download.DownloadStatus
import app.aura.download.DownloadWorker
import app.aura.download.HistorySyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject

private val JSONObject.source get() = ContentSource.of(getString("source"))
private val JSONObject.page get() = optInt("page", 1).coerceAtLeast(1)

private const val SOURCE = "数据源 id，来自 sources.list"

fun registerNativeActions(actions: ActionRegistry, core: AuraCore) {
    registerCatalog(actions, core)
    registerAccounts(actions, core)
    registerLibrary(actions, core)
    registerDownloads(actions, core)
    registerSystem(actions, core)
}

private fun registerCatalog(actions: ActionRegistry, core: AuraCore) {
    val sources = core.local.sources
    val calls = ScriptCalls(core.events)
    val removals = java.util.concurrent.ConcurrentHashMap<String, () -> Unit>()

    actions.register("sources.list", "列出所有数据源和它们支持的功能") { array(sources.all(), JsonCodec::encode) }

    actions.register(
        "sources.register", "登记插件数据源；请求会以 source.request 事件发给脚本", Effect.Sensitive,
        "id" to "格式为 插件id.名称", "owner" to "插件 id", "title" to "显示名称",
        "features?" to "对象，键为 comics/novels/account/writeComments/accountRequired",
    ) { args ->
        val source = args.source("id")
        val owner = args.getString("owner")
        require(source.id.startsWith("$owner.")) { "数据源 id 必须以 $owner. 开头" }
        val features = args.optJSONObject("features") ?: JSONObject()
        removals.remove(source.id)?.invoke()
        removals[source.id] = sources.register(
            ScriptSource(
                SourceInfo(
                    source = source,
                    title = args.getString("title"),
                    comics = features.optBoolean("comics", true),
                    novels = features.optBoolean("novels"),
                    account = features.optBoolean("account"),
                    writeComments = features.optBoolean("writeComments"),
                    accountRequired = features.optBoolean("accountRequired"),
                    owner = owner,
                ),
                calls,
            ),
        )
        core.events.emit("sources.changed")
    }
    actions.register("sources.unregister", "移除插件数据源", Effect.Sensitive, "id" to "数据源 id") { args ->
        removals.remove(args.getString("id"))?.invoke()
        core.events.emit("sources.changed")
    }
    actions.register(
        "sources.respond", "脚本回应 source.request", Effect.Sensitive,
        "id" to "请求 id", "value?" to "结果", "error?" to "失败原因",
    ) { args ->
        calls.resolve(args.getString("id"), args.opt("value").takeUnless { it == JSONObject.NULL }, args.text("error"))
    }

    actions.register("catalog.home", "首页分区", Effect.Read, "source" to SOURCE) { args ->
        array(core.providers.catalog.home(args.source), JsonCodec::encode)
    }
    actions.register("catalog.search", "搜索漫画", Effect.Read, "source" to SOURCE, "query" to "关键词", "page?" to "页码，从 1 开始") { args ->
        val page = core.providers.catalog.search(args.source, args.getString("query"), args.page)
        JsonCodec.encode(page) { item: ComicSummary -> JsonCodec.encode(item) }
    }
    actions.register("catalog.comic", "漫画详情和章节列表", Effect.Read, "source" to SOURCE, "id" to "漫画 id") { args ->
        JsonCodec.encode(core.providers.catalog.comic(args.source, args.getString("id")))
    }
    actions.register("catalog.comments", "漫画评论", Effect.Read, "source" to SOURCE, "id" to "漫画 id", "page?" to "页码") { args ->
        val page = core.providers.catalog.comments(args.source, args.getString("id"), args.page)
        JsonCodec.encode(page) { JsonCodec.encode(it) }
    }
    actions.register(
        "catalog.chapter", "一话的全部图片；已下载的优先读本地", Effect.Read,
        "source" to SOURCE, "id" to "章节 id", "comicId?" to "漫画 id，用于查找已下载内容",
    ) { args ->
        val id = args.getString("id")
        val entry = args.text("comicId")?.let { core.downloads.find(DownloadEntry.keyOf(args.source, it, id)) }
            ?.takeIf { it.status == DownloadStatus.Done }
        val saved = entry?.let(core.downloads::savedChapter)
        val chapter = saved ?: core.providers.catalog.chapter(args.source, id)
        JsonCodec.encode(chapter).also { result ->
            if (saved != null) result.objects("pages").forEach { page ->
                page.put("localPath", core.downloads.pageFile(entry, page.getInt("index")).path)
            }
        }
    }

    actions.register("novels.list", "小说列表", Effect.Read, "source" to SOURCE, "page?" to "页码") { args ->
        val page = core.providers.novel.list(args.source, args.page)
        JsonCodec.encode(page) { item: NovelSummary -> JsonCodec.encode(item) }
    }
    actions.register("novels.search", "搜索小说", Effect.Read, "source" to SOURCE, "query" to "关键词", "page?" to "页码") { args ->
        val page = core.providers.novel.search(args.source, args.getString("query"), args.page)
        JsonCodec.encode(page) { item: NovelSummary -> JsonCodec.encode(item) }
    }
    actions.register("novels.get", "小说详情和章节列表", Effect.Read, "source" to SOURCE, "id" to "小说 id") { args ->
        JsonCodec.encode(core.providers.novel.novel(args.source, args.getString("id")))
    }
    actions.register("novels.chapter", "小说一章的正文", Effect.Read, "source" to SOURCE, "id" to "章节 id") { args ->
        JsonCodec.encode(core.providers.novel.chapter(args.source, args.getString("id")))
    }
}

private fun JSONObject.source(name: String) = ContentSource.of(getString(name))

private fun registerAccounts(actions: ActionRegistry, core: AuraCore) {
    actions.register("app.state", "启动状态：版本、模式、年龄确认") {
        json("version" to core.version, "mode" to core.mode?.name?.lowercase(), "ageConfirmed" to core.ageConfirmed)
    }
    actions.register("app.confirmAge", "记录用户已确认年满 18 岁", Effect.Sensitive) { core.ageConfirmed = true }
    actions.register("app.setMode", "切换模式", Effect.Sensitive, "mode" to "aura 或 local") { args ->
        val name = args.getString("mode")
        core.mode = ClientMode.entries.find { it.name.equals(name, ignoreCase = true) }
            ?: throw IllegalArgumentException("没有 $name 模式")
        core.events.emit("mode.changed", json("mode" to name))
        core.syncHistoryLater()
    }

    actions.register("session.user", "当前登录的 Aura 用户名，未登录为 null") { core.auraUser() }
    actions.register("session.login", "登录 Aura", Effect.Sensitive, "username" to "JM 用户名", "password" to "密码") { args ->
        core.login(Credentials(args.getString("username"), args.getString("password"))).also {
            core.events.emit("session.changed", json("user" to it))
            core.syncHistoryLater()
        }
    }
    actions.register("session.startOAuth", "生成浏览器授权登录链接；PKCE 状态保存在本机", Effect.Write) {
        core.beginOAuth()
    }
    actions.register("session.logout", "退出 Aura", Effect.Sensitive) {
        core.logout()
        core.events.emit("session.changed", json("user" to null))
    }

    actions.register("accounts.state", "某个数据源的账号状态和可用功能", Effect.Read, "source" to SOURCE) { args ->
        JsonCodec.encode(core.providers.account.state(args.source))
    }
    actions.register("accounts.link", "登录数据源账号", Effect.Sensitive, "source" to SOURCE, "username" to "用户名", "password" to "密码") { args ->
        val credentials = Credentials(args.getString("username"), args.getString("password"))
        JsonCodec.encode(core.link(args.source, credentials)).also { core.events.emit("accounts.changed", it) }
    }
    actions.register("accounts.unlink", "退出数据源账号", Effect.Sensitive, "source" to SOURCE) { args ->
        core.unlink(args.source)
        core.events.emit("accounts.changed", json("source" to args.source.id, "state" to "unlinked"))
    }
    actions.register("accounts.checkin", "在数据源签到", Effect.Sensitive, "source" to SOURCE) { args ->
        val result = core.providers.account.checkin(args.source)
        json("checkedIn" to result.checkedIn, "message" to result.message)
    }
    actions.register("favorites.list", "账号收藏的漫画", Effect.Read, "source" to SOURCE, "page?" to "页码") { args ->
        val page = core.providers.account.favorites(args.source, args.page)
        JsonCodec.encode(page) { item: ComicSummary -> JsonCodec.encode(item) }
    }
    actions.register("favorites.set", "收藏或取消收藏", Effect.Write, "source" to SOURCE, "id" to "漫画 id", "favorite" to "true 或 false") { args ->
        core.providers.account.setFavorite(args.source, args.getString("id"), args.getBoolean("favorite"))
        core.events.emit("favorites.changed", args)
    }
    actions.register("comments.post", "公开发表评论", Effect.Sensitive, "source" to SOURCE, "id" to "漫画 id", "content" to "内容", "replyTo?" to "要回复的评论 id") { args ->
        core.providers.account.postComment(args.source, args.getString("id"), args.getString("content"), args.text("replyTo"))
    }
}

private fun registerLibrary(actions: ActionRegistry, core: AuraCore) {
    actions.register("history.list", "阅读历史，最近的在前") { array(core.providers.library.history(), JsonCodec::encode) }
    actions.register(
        "history.save", "保存阅读进度", Effect.Write,
        "source" to SOURCE, "comicId" to "漫画 id", "chapterId?" to "章节 id", "pageIndex?" to "从 0 开始的页码",
        "progress?" to "本话进度 0 到 1", "comicTitle?" to "漫画名", "chapterTitle?" to "章节名",
        "chapterIndex?" to "章节序号", "coverUrl?" to "封面",
    ) { args ->
        val entry = JsonCodec.history(args)
        core.providers.library.saveHistory(entry)
        core.events.emit("history.changed", JsonCodec.encode(entry))
        core.syncHistoryLater()
    }
    actions.register("history.remove", "从本机删除一条历史；Aura 模式下次同步可能会再出现", Effect.Sensitive, "source" to SOURCE, "comicId" to "漫画 id") { args ->
        core.library.removeHistory(args.source, args.getString("comicId"))
        core.events.emit("history.changed", args)
    }
    actions.register("reader.settings", "阅读设置") {
        JsonCodec.encode(core.providers.library.readerSettings()).put("removeWatermark", core.removeWatermark)
    }
    actions.register(
        "reader.configure", "修改阅读设置，只改传入的项", Effect.Write,
        "pageMode?" to "webtoon 竖向滚动 / ltr 从左到右 / rtl 从右到左", "volumeKeys?" to "音量键翻页",
        "preloadPages?" to "预加载页数 1 到 12", "removeWatermark?" to "清理 JM 水印",
    ) { args ->
        val old = core.providers.library.readerSettings()
        val mode = args.text("pageMode") ?: old.pageMode
        require(mode in setOf("webtoon", "ltr", "rtl")) { "没有 $mode 阅读方式" }
        core.providers.library.saveReaderSettings(
            ReaderSettings(
                brightness = old.brightness,
                volumeKeysEnabled = args.optBoolean("volumeKeys", old.volumeKeysEnabled),
                preloadPages = args.optInt("preloadPages", old.preloadPages).coerceIn(1, 12),
                pageMode = mode,
            ),
        )
        core.removeWatermark = args.optBoolean("removeWatermark", core.removeWatermark)
        core.events.emit("reader.settingsChanged")
    }
}

private fun registerDownloads(actions: ActionRegistry, core: AuraCore) {
    val store = core.downloads
    actions.register("downloads.list", "全部下载任务") { array(store.all(), DownloadEntry::toJson) }
    actions.register("downloads.add", "下载若干章节", Effect.Write, "comic" to "漫画摘要对象", "chapters" to "章节对象数组") { args ->
        val comic = args.getJSONObject("comic")
        val summary = JsonCodec.comic(comic, comic.source)
        args.objects("chapters").map { JsonCodec.chapter(it) }.forEach { chapter ->
            store.enqueue(
                DownloadEntry(
                    source = summary.source, comicId = summary.id, comicTitle = summary.title,
                    coverUrl = summary.coverUrl, chapterId = chapter.id, chapterTitle = chapter.title,
                    chapterIndex = chapter.index,
                ),
            )
        }
        DownloadWorker.start(core.context)
    }
    actions.register("downloads.pause", "暂停下载", Effect.Write, "key" to "任务 key") { args -> store.pause(args.getString("key")) }
    actions.register("downloads.resume", "继续下载", Effect.Write, "key" to "任务 key") { args ->
        store.resume(args.getString("key"))
        DownloadWorker.start(core.context)
    }
    actions.register("downloads.remove", "删除任务和已下载的图片", Effect.Sensitive, "key" to "任务 key") { args ->
        store.delete(args.getString("key"))
    }
}

private fun registerSystem(actions: ActionRegistry, core: AuraCore) {
    val ai = AiClient(core.context)
    actions.register("ai.settings", "AI 接口设置，不含 Key") { ai.settings() }
    actions.register("ai.configure", "保存 AI 接口设置", Effect.Sensitive, "endpoint" to "接口地址", "model" to "模型", "apiKey?" to "省略则保留原来的") { args ->
        ai.save(args.getString("endpoint"), args.getString("model"), if (args.has("apiKey")) args.optString("apiKey") else null)
    }
    actions.register("ai.complete", "向用户配置的模型发一次请求", Effect.Sensitive, "messages" to "OpenAI 格式消息", "tools?" to "OpenAI 格式工具") { args ->
        ai.complete(args.getJSONArray("messages"), args.optJSONArray("tools"))
    }

    actions.register("storage.read", "读取界面存储的 JSON 文本", Effect.Read, "key" to "键") { args -> core.state.read(args.getString("key")) }
    actions.register("storage.write", "写入界面存储，value 为空则删除", Effect.Sensitive, "key" to "键", "value?" to "JSON 文本") { args ->
        core.state.write(args.getString("key"), if (args.isNull("value")) null else args.getString("value"))
    }
    actions.register("storage.keys", "列出存储键", Effect.Read, "prefix" to "前缀") { args -> array(core.state.keys(args.getString("prefix"))) { it } }

    val crash = core.context.filesDir.resolve("last_crash.txt")
    actions.register("diagnostics.crash", "上次崩溃的报告") { if (crash.exists()) crash.readText() else null }
    actions.register("diagnostics.clearCrash", "清除崩溃报告", Effect.Write) { crash.delete() }
}

private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Hands leftover progress to the system so it is sent even if the app is closed. */
fun AuraCore.syncHistoryLater() {
    if (mode == ClientMode.Aura) background.launch { if (!flushHistory()) HistorySyncWorker.start(context) }
}
