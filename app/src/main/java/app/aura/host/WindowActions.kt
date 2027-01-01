package app.aura.host

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.aura.MainActivity
import app.aura.data.json
import com.facebook.react.bridge.ActivityEventListener
import com.facebook.react.bridge.BaseActivityEventListener
import com.facebook.react.bridge.ReactApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Actions that need the visible window, so they only exist while the UI does. */
class WindowActions(private val context: ReactApplicationContext) {
    val actions = ActionRegistry()
    private var picking: CompletableDeferred<Uri?>? = null
    private val picker: ActivityEventListener = object : BaseActivityEventListener() {
        override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) {
            if (requestCode == PICK_FILE) picking?.complete(data?.data?.takeIf { resultCode == Activity.RESULT_OK })
        }
    }

    init {
        context.addActivityEventListener(picker)

        actions.register(
            "window.configure", "调整窗口，只改传入的项", Effect.Write,
            "immersive?" to "隐藏系统栏", "keepAwake?" to "保持亮屏",
            "volumeKeys?" to "把音量键变成 reader.volumeKey 事件", "lightBars?" to "系统栏使用深色图标",
            "brightness?" to "屏幕亮度 0 到 1，负数恢复跟随系统",
        ) { args ->
            onActivity { activity ->
                val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                if (args.has("immersive")) {
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (args.getBoolean("immersive")) controller.hide(WindowInsetsCompat.Type.systemBars())
                    else controller.show(WindowInsetsCompat.Type.systemBars())
                }
                if (args.has("keepAwake")) {
                    val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                    if (args.getBoolean("keepAwake")) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
                }
                if (args.has("lightBars")) {
                    controller.isAppearanceLightStatusBars = args.getBoolean("lightBars")
                    controller.isAppearanceLightNavigationBars = args.getBoolean("lightBars")
                    // Android 7 cannot draw dark navigation icons, so it keeps the scrim React Native puts behind them.
                    @Suppress("DEPRECATION")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) activity.window.navigationBarColor = Color.TRANSPARENT
                }
                if (args.has("volumeKeys")) (activity as? MainActivity)?.captureVolumeKeys = args.getBoolean("volumeKeys")
                if (args.has("brightness")) {
                    val attributes = activity.window.attributes
                    attributes.screenBrightness = args.getDouble("brightness").toFloat()
                    activity.window.attributes = attributes
                }
            }
        }

        actions.register("theme.systemColor", "系统壁纸配色的主色，系统不支持时为 null") {
            if (Build.VERSION.SDK_INT < 31) null
            else "#%06X".format(context.getColor(android.R.color.system_accent1_600) and 0xFFFFFF)
        }

        actions.register("files.share", "把文本作为文件分享或保存", Effect.Sensitive, "name" to "文件名", "text" to "内容") { args ->
            val name = args.getString("name").replace(Regex("[\\\\/:*?\"<>|\\n]"), "_").take(80)
            val uri = withContext(Dispatchers.IO) {
                val file = context.cacheDir.resolve("shared").apply { deleteRecursively(); mkdirs() }.resolve(name)
                file.writeText(args.getString("text"))
                FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            }
            onActivity { activity ->
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                activity.startActivity(Intent.createChooser(send, name))
            }
        }

        actions.register("files.pick", "让用户选一个文本文件，返回名称和内容；取消时为 null", Effect.Sensitive) {
            val reply = CompletableDeferred<Uri?>()
            picking?.complete(null)
            picking = reply
            onActivity { activity ->
                val open = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                activity.startActivityForResult(open, PICK_FILE)
            }
            reply.await()?.let { uri ->
                withContext(Dispatchers.IO) {
                    val bytes = checkNotNull(context.contentResolver.openInputStream(uri)) { "无法打开文件" }
                        .use { it.readBytes() }
                    require(bytes.size <= MAX_FILE_BYTES) { "文件太大" }
                    json("name" to (uri.lastPathSegment ?: "file"), "text" to bytes.decodeToString())
                }
            }
        }
    }

    private suspend fun onActivity(block: (Activity) -> Unit) = withContext(Dispatchers.Main) {
        block(context.currentActivity ?: throw ActionException("no_window", "当前没有打开的窗口"))
    }

    private companion object {
        const val PICK_FILE = 4100
        const val MAX_FILE_BYTES = 2 * 1024 * 1024
    }
}
