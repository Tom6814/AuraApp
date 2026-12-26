package app.aura

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * LivLiv 看板娘：WebGL2 角色播放器跑在 WebView 里。
 * 角色：Aoi（LivLiv 精选角色，livliv.ai，署名见设置页）；
 * 播放器 Apache-2.0，角色许可见 assets/livliv/CHARACTER-LICENSE.md。
 */
object LivlivMascotController {
    @Volatile
    var webView: WebView? = null

    /** 原生引擎活跃时非空——WebView 不可用/失败的降级通路（如 Android 8 手表无 WebView）。 */
    @Volatile
    var nativeView: NativeMascotView? = null

    @Volatile
    var useNative = false

    @Volatile
    var ready = mutableIntStateOf(0)

    private fun eval(js: String) {
        if (useNative) return
        val view = webView ?: return
        view.post {
            runCatching { view.evaluateJavascript(js, null) }
        }
    }

    /** 说话嘴型：level 0..1。 */
    fun speak(level: Float) {
        if (useNative) {
            val v = nativeView ?: return
            v.post { if (level <= 0f) v.stopSpeak() else v.speakLevel(level) }
        } else eval("window.auraMascot && auraMascot.speak($level)")
    }

    fun stopSpeak() {
        if (useNative) nativeView?.post { nativeView?.stopSpeak() }
        else eval("window.auraMascot && auraMascot.stopSpeak()")
    }

    fun expression(id: String) {
        if (!useNative) eval("window.auraMascot && auraMascot.expression('$id')")
    }

    fun act(id: String) {
        if (useNative) nativeView?.post { nativeView?.poke() }
        else eval("window.auraMascot && auraMascot.act('$id')")
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LivlivMascotView(
    modifier: Modifier = Modifier,
    heightDp: Int = 200,
    backgroundColorInt: Int = android.graphics.Color.rgb(247, 240, 232),
) {
    val error = remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            LivlivMascotController.webView = null
        }
    }

    val mascotContext = androidx.compose.ui.platform.LocalContext.current
    val forceNative = remember {
        mutableStateOf(
            mascotContext
                .getSharedPreferences("aura_native_mascot", android.content.Context.MODE_PRIVATE)
                .getBoolean("forceNative", false)
        )
    }
    val readyAtStart = remember { LivlivMascotController.ready.intValue }

    // WebView 超时未就绪（8 秒无 ready 信号）或报错 → 判定 WebView 通路不可用，切原生引擎
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(8000)
        if (!forceNative.value &&
            LivlivMascotController.ready.intValue == readyAtStart &&
            LivlivMascotController.webView != null
        ) {
            android.util.Log.i("LivlivMascot", "WebView 8s 无 ready——切换原生引擎")
            forceNative.value = true
        }
    }
    androidx.compose.runtime.LaunchedEffect(error.value) {
        if (error.value != null) forceNative.value = true
    }

    if (forceNative.value) {
        LivlivMascotController.useNative = true
        // 模型加载 6-8 秒期必须给反馈——死空白是最大易用性缺陷（UX 评审刺②）
        val modelReady = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            while (!modelReady.value) {
                modelReady.value = LivlivMascotController.nativeView?.isModelReady() == true
                kotlinx.coroutines.delay(300)
            }
        }
        androidx.compose.foundation.layout.Box(
            modifier = modifier
                .fillMaxWidth()
                .height(heightDp.dp),
        ) {
            AndroidView(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(heightDp.dp),
                factory = { context ->
                    NativeMascotView(context).apply {
                        LivlivMascotController.nativeView = this
                        setOnTouchListener { _, ev ->
                            if (ev.action == android.view.MotionEvent.ACTION_DOWN) {
                                LivlivMascotController.act("")
                            }
                            true
                        }
                    }
                },
            )
            if (!modelReady.value) {
                androidx.compose.foundation.layout.Row(
                    modifier = androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.Center),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = androidx.compose.ui.Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    androidx.compose.material3.Text(
                        "  看板娘加载中…",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }
    LivlivMascotController.useNative = false

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp),
        factory = { context ->
            WebView(context).apply {
                WebView.setWebContentsDebuggingEnabled(true)
                settings.javaScriptEnabled = true
                settings.allowFileAccess = true
                settings.allowContentAccess = true
                // WebGL+透明 WebView 在部分设备上合成异常——用主题底色做实底
                setBackgroundColor(backgroundColorInt)
                
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onMascotReady() {
                        post { LivlivMascotController.ready.intValue++ }
                    }

                    @JavascriptInterface
                    fun onMascotDiag(message: String) {
                        android.util.Log.i("LivlivMascot", "diag: $message")
                    }

                    @JavascriptInterface
                    fun onMascotError(message: String) {
                        post { error.value = message }
                    }
                }, "AuraHost")
                // file:// 下 ES module 会被 CORS 拦截——AssetLoader 走 https 虚拟域
                webViewClient = object : android.webkit.WebViewClient() {
                    private val assetLoader = androidx.webkit.WebViewAssetLoader.Builder()
                        .addPathHandler(
                            "/assets/",
                            androidx.webkit.WebViewAssetLoader.AssetsPathHandler(context),
                        )
                        .build()

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: android.webkit.WebResourceRequest,
                    ): android.webkit.WebResourceResponse? {
                        return assetLoader.shouldInterceptRequest(request.url)
                    }
                }
                loadUrl("https://appassets.androidplatform.net/assets/livliv/index.html?bg=" + String.format("%06x", backgroundColorInt and 0xFFFFFF))
                LivlivMascotController.webView = this
            }
        },
    )
}
