package app.aura

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

    @Volatile
    var ready = mutableIntStateOf(0)

    private fun eval(js: String) {
        val view = webView ?: return
        view.post {
            runCatching { view.evaluateJavascript(js, null) }
        }
    }

    /** 说话嘴型：level 0..1。 */
    fun speak(level: Float) = eval("window.auraMascot && auraMascot.speak($level)")

    fun stopSpeak() = eval("window.auraMascot && auraMascot.stopSpeak()")

    fun expression(id: String) = eval("window.auraMascot && auraMascot.expression('$id')")

    fun act(id: String) = eval("window.auraMascot && auraMascot.act('$id')")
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
