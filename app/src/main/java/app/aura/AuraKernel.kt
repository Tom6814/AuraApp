package app.aura

import android.content.Context
import app.aura.core.kernel.AuraContext
import app.aura.core.kernel.AuraPlugin
import app.aura.core.kernel.ContributionRegistry
import app.aura.core.kernel.PluginContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 应用级内核持有器：一个根上下文 + 贡献点注册表。
 * 内建功能（水印、主题、布局……）以普通插件身份挂载，与第三方插件同权。
 */
object AuraKernel {
    val root = AuraContext()
    val contributions = ContributionRegistry()
    val pageOverrides = app.aura.core.kernel.PageOverrideRegistry()

    private val initMutex = Mutex()
    private var initialized = false

    suspend fun initialize(context: Context) {
        initMutex.withLock {
            if (initialized) return
            root.mount(WatermarkPlugin(context.applicationContext))
            root.start()
            // 重启恢复：已启用的脚本插件重新挂载 fiber，贡献点全部回归
            val host = AndroidPluginHost(context.applicationContext)
            host.installed().forEach { plugin ->
                if (plugin.enabled && plugin.manifest.type == app.aura.core.plugin.PluginType.Script) {
                    PluginKernelBridge.mountPlugin(host, plugin.manifest.id, context.applicationContext)
                }
            }
            initialized = true
        }
    }
}

/**
 * 内建水印清理插件：监听 reader/page-render 瀑布链。
 * 设置开关关闭时直接放行；开启时在链上处理位图。
 * 第三方插件可以注册更早的监听器在它之前拦截——这就是事件链的意义。
 */
class WatermarkPlugin(
    private val appContext: Context,
) : AuraPlugin {
    override val name = "builtin.watermark"

    override suspend fun apply(ctx: PluginContext) {
        ctx.onWaterfall("reader/page-render") { payload, next ->
            val enabled = appContext
                .getSharedPreferences("aura_launch", Context.MODE_PRIVATE)
                .getBoolean("watermark_removal_enabled", false)
            if (!enabled) {
                return@onWaterfall next()
            }
            val page = payload as? ReaderPagePayload ?: return@onWaterfall next()
            if (page.photoId == null) return@onWaterfall next()
            val cleaned = runCatching {
                WatermarkCleaner.removeBottomLeftWatermark(appContext, page.bitmap)
            }.getOrNull() ?: return@onWaterfall next()
            next().let { result ->
                if (result is ReaderPagePayload) result.copy(bitmap = cleaned) else result
            }
        }
    }
}

/** reader/page-render 瀑布链的载荷：位图可被链上任意插件替换。 */
data class ReaderPagePayload(
    val bitmap: android.graphics.Bitmap,
    val photoId: String?,
    val url: String,
)
