package app.aura

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLES30
import android.util.AttributeSet
import android.util.Log
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import com.whl.quickjs.wrapper.QuickJSContext
import com.whl.quickjs.wrapper.JSCallFunction

/**
 * 纯原生 livliv 看板娘：GLSurfaceView + QuickJS + GLES3。
 * 为无 WebView 的设备（如 Android 8 手表）提供不依赖系统 WebView 的渲染通路。
 * JS 侧环境由 assets/livliv-native/shim.js 提供，player 本体是 esbuild IIFE bundle。
 * 所有 JS 求值与 GL 调用都发生在 GL 线程——QuickJSContext 有单线程约束。
 */
class NativeMascotView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GLTextureView(context, attrs) {

    private val renderer = MascotRenderer(context.applicationContext)
    private var frameTicker: Runnable? = null

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 8) // stencil 8 位必需：livliv 用 stencil 蒙版裁剪网格部件
        // TextureView 正确参与 Compose 合成——不浮于弹窗之上、滚动裁剪正常（SurfaceView 路线已废弃）
        setRenderer(renderer)
        // 帧率封顶 30fps：QuickJS 解释执行每帧网格形变是主成本（60fps 下 pinned 单核），
        // 看板娘动画 30fps 足够流畅，CPU 占用减半——手表可行性的生死线
        renderMode = RENDERMODE_WHEN_DIRTY
        frameTicker = object : Runnable {
            override fun run() {
                requestRender()
                postDelayed(this, 33)
            }
        }
        post(frameTicker)
    }

    fun poke() {
        queueEvent { renderer.evalOnGlThread("globalThis.__mascotAct && globalThis.__mascotAct()") }
    }

    fun speakLevel(level: Float) {
        queueEvent { renderer.evalOnGlThread("globalThis.__mascotSpeak && globalThis.__mascotSpeak($level)") }
    }

    fun stopSpeak() {
        queueEvent { renderer.evalOnGlThread("globalThis.__mascotSpeak && globalThis.__mascotSpeak(0)") }
    }

    fun isModelReady(): Boolean = renderer.modelReady

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
    }

    // ---------------------------------------------------------------------

    private class MascotRenderer(private val appContext: Context) : GLTextureView.Renderer {
        @Volatile var modelReady = false
        private var js: QuickJSContext? = null
        private var jsFailed: String? = null
        private val imageCache = ConcurrentHashMap<String, ByteArray>()
        private val alphaCache = ConcurrentHashMap<String, ByteArray>()
        private val imageUsedByGl = ConcurrentHashMap.newKeySet<String>()
        private val imageUsedByPixels = ConcurrentHashMap.newKeySet<String>()
        @Volatile private var unpackFlipY = false
        private val imageDims = ConcurrentHashMap<String, IntArray>()
        private var nextTexKey = 1
        private var startNanos = System.nanoTime()
        private var viewW = 1
        private var viewH = 1
        private var initDone = false

        fun evalOnGlThread(script: String) {
            val ctx = js ?: return
            runCatching { ctx.evaluate(script) }
        }

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            startNanos = System.nanoTime()
            initDone = false
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            viewW = width
            viewH = height
            if (!initDone && jsFailed == null) {
                initDone = true
                bootJs()
            }
        }

        private var frameCount = 0

        override fun onDrawFrame(gl: GL10?) {
            val ctx = js
            if (ctx == null) {
                GLES20.glClearColor(0f, 0f, 0f, 0f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                return
            }
            runCatching {
                ctx.evaluate("globalThis.__pumpFrame && globalThis.__pumpFrame()")
            }.onFailure {
                Log.w(TAG, "pumpFrame: ${it.message}")
            }

            frameCount++
            if (!modelReady && frameCount % 15 == 0) {
                // JS 侧就绪标志回传：加载完成后隐藏加载占位（占位常驻 regression 修复）
                val ready = runCatching { ctx.evaluate("String(globalThis.__modelReady === true)") }.getOrNull()
                if (ready == "true") modelReady = true
            }
            if (frameCount % 90 == 30) {
                // 帧缓冲探针：中心+四角像素与 glError——判断"画了没呈现"还是"根本没画"
                val buf = ByteBuffer.allocateDirect(4)
                val probes = listOf(
                    viewW / 2 to viewH / 2,
                    viewW / 4 to viewH / 2,
                    viewW / 2 to viewH / 4,
                    100 to (viewH - 100), // 红三角内部（readPixels 左下角原点——屏幕左上=高 y）
                )
                val out = StringBuilder()
                for ((x, y) in probes) {
                    buf.position(0)
                    GLES20.glReadPixels(x, y, 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
                    val r = buf.get(0).toInt() and 0xFF
                    val g = buf.get(1).toInt() and 0xFF
                    val b = buf.get(2).toInt() and 0xFF
                    val a = buf.get(3).toInt() and 0xFF
                    out.append("($x,$y)=rgba$r,$g,$b,$a ")
                }
                val hist = glCallCounts.entries.sortedByDescending { it.value }
                    .take(14).joinToString(" ") { "${it.key}:${it.value}" }
                val samples = glSamples.entries.joinToString(" ") { "${it.key}=[${it.value}]" }
                Log.i(TAG, "probe f$frameCount err=${GLES20.glGetError()} $out| $hist | $samples")
            }
        }

        // ---- JS 启动 ----
        private fun bootJs() {
            try {
                com.whl.quickjs.android.QuickJSLoader.init()
                val ctx = QuickJSContext.create()
                ctx.setMaxStackSize(2 * 1024 * 1024)
                // 宿主桥：__host_call(channel, payload)
                ctx.globalObject.setProperty("__host_call", JSCallFunction { args ->
                    val channel = args.getOrNull(0)?.toString() ?: ""
                    val payload = args.getOrNull(1)?.toString() ?: ""
                    try {
                        hostCall(channel, payload)
                    } catch (e: Exception) {
                        Log.w(TAG, "host $channel: ${e.message}")
                        ""
                    }
                })
                js = ctx
                val shim = readAsset("livliv-native/shim.js")
                ctx.evaluate(shim, "shim.js")
                val bundle = readAsset("livliv-native/bundle.js")
                ctx.evaluate(bundle, "bundle.js")
                val dpr = appContext.resources.displayMetrics.density.coerceAtMost(2f)
                val cssW = (viewW / dpr).toInt().coerceAtLeast(2)
                val cssH = (viewH / dpr).toInt().coerceAtLeast(2)
                val init = """
                    (function () {
                      var canvas = globalThis.__createCanvas()
                      // 浏览器语义：width 位图物理像素、clientWidth CSS 布局尺寸——独立，player 自会算 clientWidth*dpr
                      canvas.clientWidth = $cssW
                      canvas.clientHeight = $cssH
                      canvas.width = $cssW
                      canvas.height = $cssH
                      globalThis.__stage = canvas
                      var P = globalThis.livliv && (globalThis.livliv.Player || (globalThis.livliv.default && globalThis.livliv.default.Player))
                      if (!P) { __host_call('log', 'no Player export'); return }
                      var player = new P(canvas)
                      player.view.head = true
                      player.view.zoom = 1.35
                      // 性能关键：头部取景下身体全部件屏外——bodyHidden 连形变计算一起跳过（CPU 大头）
                      player.bodyHidden = true
                      globalThis.player = player
                      globalThis.__mascotSpeak = function (lv) { player.params.mouthOpen = Math.max(0, Math.min(1, lv || 0)) }
                      globalThis.__mascotAct = function () {
                        try {
                          var exprs = ['smile', 'shy', 'angry', 'sad']
                          var dir = Math.random() < 0.5 ? -1 : 1
                          player.poke(0.5 + dir * 0.12, 0.3 + Math.random() * 0.15, 1.6)
                          player.setExpression(exprs[Math.floor(Math.random() * exprs.length)])
                          setTimeout(function () { try { player.setExpression(null) } catch (e) {} }, 2600)
                        } catch (e) {}
                      }
                      __host_call('bootMark', 'load-start')
                      player.load('./character/model.json').then(function () {
                        globalThis.__modelReady = true
                        __host_call('bootMark', 'load-done')
                        __host_call('log', 'native model ready')
                      }).catch(function (e) {
                        __host_call('log', 'model load fail: ' + (e && e.message || e))
                      })
                    })()
                """.trimIndent()
                ctx.evaluate(init, "init.js")
            } catch (e: Exception) {
                jsFailed = e.message
                Log.e(TAG, "boot failed", e)
            }
        }

        // ---- 宿主通道 ----
        private fun hostCall(channel: String, payload: String): String {
            return when (channel) {
                "perfNow" -> ((System.nanoTime() - startNanos) / 1_000_000L).toString()
                "log" -> { Log.d(TAG, payload); "" }
                "bootMark" -> { Log.i(TAG, "bootMark $payload"); "" }
                "dpr" -> appContext.resources.displayMetrics.density.coerceAtMost(2f).toString()
                "viewWidth" -> viewW.toString()
                "viewHeight" -> viewH.toString()
                "lsGet" -> mascotPrefs().getString("ls:" + payload, null) ?: ""
                "lsSet" -> {
                    val pair = org.json.JSONArray(payload)
                    mascotPrefs().edit().putString("ls:" + pair.getString(0), pair.getString(1)).apply()
                    ""
                }
                "lsDel" -> { mascotPrefs().edit().remove("ls:" + payload).apply(); "" }
                "fetch" -> hostFetch(payload)
                "imageDecode" -> hostImageDecode(payload, null)
                "imageDecodeB64" -> hostImageDecode(null, payload)
                "imageAlpha" -> {
                    // 占用扫描只读 alpha——1/4 体积专线（ shim 端再扩成 RGBA 布局）
                    val data = alphaCache[payload]
                    imageUsedByPixels.add(payload)
                    if (imageUsedByGl.contains(payload)) {
                        imageCache.remove(payload)
                        alphaCache.remove(payload)
                    }
                    if (data != null) android.util.Base64.encodeToString(data, android.util.Base64.NO_WRAP) else ""
                }
                "gl" -> hostGl(payload)
                "glBatch" -> {
                    // 批量帧：行=method\u0001args，逐行分发（单次 JNI 替代每帧百余次）
                    for (line in payload.split('\n')) {
                        if (line.isNotEmpty()) hostGl(line)
                    }
                    ""
                }
                else -> ""
            }
        }

        private fun mascotPrefs() =
            appContext.getSharedPreferences("aura_native_mascot", Context.MODE_PRIVATE)

        // 网格晶格密度：12 满质量 / 24 / 36 性能甜点（已验证线性：36=20-23fps，质量静态无辨）
        private fun latticeSetting() = mascotPrefs().getInt("lattice", 36)

        private fun readAsset(path: String): String =
            appContext.assets.open(path).bufferedReader().readText()

        private fun hostFetch(url: String): String {
            // player 的模型/纹理路径是 './character/...'——映射到 assets/livliv/
            val path = url.substringBefore('?').substringBefore('#')
                .removePrefix("https://aura.local/")
                .removePrefix("./").removePrefix("/")
                .let { if (it.startsWith("character/") || it.startsWith("player/")) "livliv/$it" else it }
            return try {
                val bytes = appContext.assets.open(path).readBytes()
                val mime = when {
                    path.endsWith(".json") -> "application/json"
                    path.endsWith(".webp") -> "image/webp"
                    path.endsWith(".png") -> "image/png"
                    else -> "application/octet-stream"
                }
                val obj = org.json.JSONObject().put("status", 200).put("mime", mime)
                if (mime == "application/json") {
                    var text = String(bytes, Charsets.UTF_8)
                    if (path.endsWith("model.json")) {
                        // 性能生死线：网格晶格 12→24px，顶点数降 4 倍——QuickJS 解释执行形变是帧成本唯一大头
                        text = runCatching {
                            val mj = org.json.JSONObject(text)
                            val rig = mj.optJSONObject("rig") ?: org.json.JSONObject().also { mj.put("rig", it) }
                            if (!rig.has("lattice")) rig.put("lattice", latticeSetting())
                            // 水印 logo 全由 Path2D 描边绘制——shim 无法实现描边原语，
                            // 残缺渲染成白环糊在角色脸上（用户实拍瑕疵），原生通路禁用水印层
                            runCatching {
                                val meta = mj.optJSONObject("meta")
                                if (meta != null) {
                                    val wm = meta.optJSONObject("watermark")
                                    if (wm != null) wm.put("kind", "none") else meta.put("watermark", org.json.JSONObject().put("kind", "none"))
                                } else {
                                    mj.put("watermark", org.json.JSONObject.NULL)
                                }
                            }
                            mj.toString()
                        }.getOrDefault(text)
                    }
                    obj.put("text", text)
                } else {
                    obj.put("b64", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
                }
                obj.toString()
            } catch (e: Exception) {
                org.json.JSONObject().put("status", 404).put("text", "").toString()
            }
        }

        private fun hostImageDecode(url: String?, b64: String?): String {
            return try {
                val bytes = when {
                    b64 != null -> android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    else -> {
                        val path = (url ?: "").substringBefore('?').substringBefore('#')
                            .removePrefix("https://aura.local/")
                            .removePrefix("./").removePrefix("/")
                            .let { if (it.startsWith("character/") || it.startsWith("player/")) "livliv/$it" else it }
                        appContext.assets.open(path).readBytes()
                    }
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: return org.json.JSONObject().put("ok", false).put("error", "decode-null").toString()
                val w = bmp.width; val h = bmp.height
                val pixels = IntArray(w * h)
                bmp.getPixels(pixels, 0, w, 0, 0, w, h)
                bmp.recycle()
                val rgba = ByteArray(w * h * 4)
                for (i in pixels.indices) {
                    val p = pixels[i]
                    val a = p ushr 24
                    // livliv 用预乘 alpha 混合（ONE, ONE_MINUS_SRC_ALPHA + UNPACK_PREMULTIPLY）——
                    // getPixels 给的是直 alpha，边缘半透明像素不预乘会泛白（嘴/眼白环瑕疵真凶）
                    rgba[i * 4] = ((p shr 16 and 0xFF) * a / 255).toByte()
                    rgba[i * 4 + 1] = ((p shr 8 and 0xFF) * a / 255).toByte()
                    rgba[i * 4 + 2] = ((p and 0xFF) * a / 255).toByte()
                    rgba[i * 4 + 3] = a.toByte()
                }
                val alpha = ByteArray(w * h)
                for (i in 0 until w * h) alpha[i] = rgba[i * 4 + 3]
                val key = "tex" + (nextTexKey++)
                imageCache[key] = rgba
                alphaCache[key] = alpha
                imageDims[key] = intArrayOf(w, h)
                org.json.JSONObject().put("ok", true).put("width", w).put("height", h).put("key", key).toString()
            } catch (e: Exception) {
                org.json.JSONObject().put("ok", false).put("error", e.message ?: "err").toString()
            }
        }

        // ---- GL 桥：method\u0001args 已在 shim 拼好，这里 method 与参数仍用 \u0001 分隔 ----
        private val glCallCounts = ConcurrentHashMap<String, Int>()
        private val shaderTypes = ConcurrentHashMap<Int, Int>()
        private val glSamples = ConcurrentHashMap<String, String>()

        private fun hostGl(payload: String): String {
            val sep = payload.indexOf('\u0001')
            if (sep < 0) return ""
            val method = payload.substring(0, sep)
            glCallCounts.merge(method, 1, Int::plus)
            if ((method == "uniform4f" || method == "uniformMatrix4fv" || method == "drawElements" || method == "viewport")
                && (glCallCounts[method] ?: 0) % 500 == 1
            ) {
                glSamples[method] = payload.take(120)
            }
            val args = payload.substring(sep + 1)
            val parts = if (args.isEmpty()) listOf() else args.split(",")
            return try {
                glDispatch(method, args, parts)
            } catch (e: Exception) {
                Log.w(TAG, "gl $method: ${e.message}")
                ""
            }
        }

        private fun ints(parts: List<String>, from: Int = 0): IntArray =
            IntArray(parts.size - from) { parts[it + from].toIntOrNull() ?: 0 }

        private fun floats(csv: String): FloatArray =
            if (csv.isEmpty()) floatArrayOf() else csv.split(",").map { it.toFloatOrNull() ?: 0f }.toFloatArray()

        private fun glDispatch(method: String, raw: String, parts: List<String>): String {
            when (method) {
                // —— 句柄创建/删除：GLES 的名字本身就是 int，直通 ——
                "createBuffer" -> { val a = IntArray(1); GLES20.glGenBuffers(1, a, 0); return a[0].toString() }
                "createTexture" -> { val a = IntArray(1); GLES20.glGenTextures(1, a, 0); return a[0].toString() }
                "createProgram" -> return GLES20.glCreateProgram().toString()
                "createShader" -> {
                    val h = GLES20.glCreateShader(raw.toInt())
                    shaderTypes[h] = raw.toInt()
                    return h.toString()
                }
                "createFramebuffer" -> { val a = IntArray(1); GLES20.glGenFramebuffers(1, a, 0); return a[0].toString() }
                "createVertexArray" -> { val a = IntArray(1); GLES30.glGenVertexArrays(1, a, 0); return a[0].toString() }
                "deleteBuffer" -> GLES20.glDeleteBuffers(1, intArrayOf(raw.toIntOrNull() ?: 0), 0)
                "deleteTexture" -> GLES20.glDeleteTextures(1, intArrayOf(raw.toIntOrNull() ?: 0), 0)
                "deleteProgram" -> GLES20.glDeleteProgram(raw.toIntOrNull() ?: 0)
                "deleteShader" -> GLES20.glDeleteShader(raw.toIntOrNull() ?: 0)
                "deleteFramebuffer" -> GLES20.glDeleteFramebuffers(1, intArrayOf(raw.toIntOrNull() ?: 0), 0)
                "deleteVertexArray" -> GLES30.glDeleteVertexArrays(1, intArrayOf(raw.toIntOrNull() ?: 0), 0)
                "bindBuffer" -> GLES20.glBindBuffer(parts[0].toInt(), parts[1].toInt())
                "bindTexture" -> GLES20.glBindTexture(parts[0].toInt(), parts[1].toInt())
                "bindFramebuffer" -> GLES20.glBindFramebuffer(parts[0].toInt(), parts[1].toInt())
                "bindVertexArray" -> GLES30.glBindVertexArray(raw.toIntOrNull() ?: 0)
                "activeTexture" -> GLES20.glActiveTexture(raw.toInt())
                "useProgram" -> GLES20.glUseProgram(raw.toIntOrNull() ?: 0)
                // —— shader/program ——
                "shaderSource" -> {
                    val arr = org.json.JSONArray(raw)
                    val handle = arr.getInt(0)
                    var src = arr.getString(1)
                    // （涂红/顶点替换实验已完成判决并移除——纯净管线）
                    GLES20.glShaderSource(handle, src)
                }
                "compileShader" -> {
                    val h = raw.toInt()
                    GLES20.glCompileShader(h)
                    val status = IntArray(1)
                    GLES20.glGetShaderiv(h, GLES20.GL_COMPILE_STATUS, status, 0)
                    if (status[0] == 0) {
                        Log.w(TAG, "shader compile FAIL: ${GLES20.glGetShaderInfoLog(h)?.take(300)}")
                    }
                }
                "getShaderParameter" -> {
                    val p = raw.split(",")
                    val out = IntArray(1)
                    GLES20.glGetShaderiv(p[0].toInt(), p[1].toInt(), out, 0)
                    return if (out[0] != 0) "1" else "0"
                }
                "getShaderInfoLog" -> return GLES20.glGetShaderInfoLog(raw.toInt()) ?: ""
                "attachShader" -> { val p = ints(parts); GLES20.glAttachShader(p[0], p[1]) }
                "detachShader" -> { val p = ints(parts); GLES20.glDetachShader(p[0], p[1]) }
                "bindAttribLocation" -> {
                    val arr = org.json.JSONArray(raw)
                    GLES20.glBindAttribLocation(arr.getInt(0), arr.getInt(1), arr.getString(2))
                }
                "linkProgram" -> {
                    val p2 = raw.toInt()
                    GLES20.glLinkProgram(p2)
                    val status = IntArray(1)
                    GLES20.glGetProgramiv(p2, GLES20.GL_LINK_STATUS, status, 0)
                    if (status[0] == 0) {
                        Log.w(TAG, "program link FAIL: ${GLES20.glGetProgramInfoLog(p2)?.take(300)}")
                    }
                }
                "getProgramParameter" -> {
                    val p = raw.split(",")
                    val out = IntArray(1)
                    GLES20.glGetProgramiv(p[0].toInt(), p[1].toInt(), out, 0)
                    return if (out[0] != 0) "1" else "0"
                }
                "getProgramInfoLog" -> return GLES20.glGetProgramInfoLog(raw.toInt()) ?: ""
                "getAttribLocation" -> {
                    val arr = org.json.JSONArray(raw)
                    return GLES20.glGetAttribLocation(arr.getInt(0), arr.getString(1)).toString()
                }
                "getUniformLocation" -> {
                    val arr = org.json.JSONArray(raw)
                    return GLES20.glGetUniformLocation(arr.getInt(0), arr.getString(1)).toString()
                }
                // —— buffer ——
                "bufferData" -> {
                    val target = parts[0].toInt(); val usage = parts[1].toInt()
                    val dataPart = parts.drop(2).joinToString(",")
                    if (dataPart.startsWith("size:")) {
                        GLES20.glBufferData(target, dataPart.removePrefix("size:").toInt(), null, usage)
                    } else {
                        val bytes = android.util.Base64.decode(dataPart.removePrefix("b64:"), android.util.Base64.DEFAULT)
                        val buf = ByteBuffer.allocateDirect(bytes.size).put(bytes)
                        buf.position(0)
                        GLES20.glBufferData(target, bytes.size, buf, usage)
                    }
                }
                "bufferSubData" -> {
                    val target = parts[0].toInt(); val offset = parts[1].toInt()
                    val bytes = android.util.Base64.decode(parts.drop(2).joinToString(","), android.util.Base64.DEFAULT)
                    val buf = ByteBuffer.allocateDirect(bytes.size).put(bytes)
                    buf.position(0)
                    GLES20.glBufferSubData(target, offset, bytes.size, buf)
                    // 顶点位置流探针：每 300 次采样前 4 个 float（位置应为纹理空间几百~两千量级）
                    val cnt = (glCallCounts["bufferSubData"] ?: 0)
                    if (cnt % 300 == 1 && bytes.size >= 16) {
                        val fb = ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                        val f = FloatArray(4); fb.get(f)
                        Log.i(TAG, "posStream #$cnt: ${f.joinToString(",") { "%.1f".format(it) }}")
                    }
                }
                // —— texture ——
                "texParameteri" -> GLES20.glTexParameteri(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
                "pixelStorei" -> {
                    val pname = parts[0].toInt()
                    val rawParam = parts.getOrNull(1) ?: "0"
                    val param = when (rawParam) {
                        "true" -> 1
                        "false" -> 0
                        else -> rawParam.toIntOrNull() ?: 0
                    }
                    when (pname) {
                        GLES20.GL_UNPACK_ALIGNMENT, GLES20.GL_PACK_ALIGNMENT -> GLES20.glPixelStorei(pname, param)
                        37440 -> unpackFlipY = param != 0 // UNPACK_FLIP_Y_WEBGL：web 专有，上传时由宿主模拟
                        // PREMULTIPLY_ALPHA/COLORSPACE_CONVERSION 忽略
                    }
                }
                "generateMipmap" -> GLES20.glGenerateMipmap(raw.toInt())
                "texImage2DImage" -> {
                    val key = parts.getOrNull(5) ?: ""
                    val data = imageCache[key]
                    val dims = imageDims[key]
                    if (data != null && dims != null) {
                        val upload = if (unpackFlipY) {
                            val w = dims[0]; val h = dims[1]; val row = w * 4
                            val flipped = ByteArray(data.size)
                            for (y in 0 until h) {
                                System.arraycopy(data, y * row, flipped, (h - 1 - y) * row, row)
                            }
                            flipped
                        } else data
                        val buf = ByteBuffer.allocateDirect(upload.size).put(upload); buf.position(0)
                        // 注意：web 默认 UNPACK_FLIP_Y=false 时纹理方向与位图一致——livliv 自己处理 flip，直接上传
                        GLES20.glTexImage2D(parts[0].toInt(), parts[1].toInt(), GLES20.GL_RGBA, dims[0], dims[1], 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
                        imageUsedByGl.add(key)
                        if (imageUsedByPixels.contains(key)) imageCache.remove(key) // 两个消费者都用完才释放
                    }
                }
                "texImage2DNull" -> {
                    GLES20.glTexImage2D(parts[0].toInt(), parts[1].toInt(), parts[2].toInt(), parts[3].toInt(), parts[4].toInt(), 0, parts[6].toInt(), parts[7].toInt(), null)
                }
                "texImage2DData" -> {
                    val bytes = android.util.Base64.decode(parts.drop(8).joinToString(","), android.util.Base64.DEFAULT)
                    val buf = ByteBuffer.allocateDirect(bytes.size).put(bytes); buf.position(0)
                    GLES20.glTexImage2D(parts[0].toInt(), parts[1].toInt(), parts[2].toInt(), parts[3].toInt(), parts[4].toInt(), 0, parts[6].toInt(), parts[7].toInt(), buf)
                }
                "texSubImage2D" -> {
                    val bytes = android.util.Base64.decode(parts.drop(8).joinToString(","), android.util.Base64.DEFAULT)
                    val buf = ByteBuffer.allocateDirect(bytes.size).put(bytes); buf.position(0)
                    GLES20.glTexSubImage2D(parts[0].toInt(), parts[1].toInt(), parts[2].toInt(), parts[3].toInt(), parts[4].toInt(), parts[5].toInt(), parts[6].toInt(), parts[7].toInt(), buf)
                }
                // —— vertex ——
                "enableVertexAttribArray" -> GLES20.glEnableVertexAttribArray(raw.toInt())
                "disableVertexAttribArray" -> GLES20.glDisableVertexAttribArray(raw.toInt())
                "vertexAttribPointer" -> {
                    val p = ints(parts)
                    GLES20.glVertexAttribPointer(p[0], p[1], p[2], p[3] != 0, p[4], p[5])
                }
                "vertexAttribDivisor" -> { val p = ints(parts); GLES30.glVertexAttribDivisor(p[0], p[1]) }
                // —— uniforms ——
                else -> return glUniformOrDrawOrState(method, raw, parts)
            }
            return ""
        }

        private fun glUniformOrDrawOrState(method: String, raw: String, parts: List<String>): String {
            when {
                method.startsWith("uniform") -> {
                    val loc = parts[0].toInt()
                    val rest = parts.drop(1)
                    when (method.removePrefix("uniform")) {
                        "1f" -> GLES20.glUniform1f(loc, rest[0].toFloat())
                        "2f" -> GLES20.glUniform2f(loc, rest[0].toFloat(), rest[1].toFloat())
                        "3f" -> GLES20.glUniform3f(loc, rest[0].toFloat(), rest[1].toFloat(), rest[2].toFloat())
                        "4f" -> GLES20.glUniform4f(loc, rest[0].toFloat(), rest[1].toFloat(), rest[2].toFloat(), rest[3].toFloat())
                        "1i" -> GLES20.glUniform1i(loc, rest[0].toInt())
                        "2i" -> GLES20.glUniform2i(loc, rest[0].toInt(), rest[1].toInt())
                        "3i" -> GLES20.glUniform3i(loc, rest[0].toInt(), rest[1].toInt(), rest[2].toInt())
                        "4i" -> GLES20.glUniform4i(loc, rest[0].toInt(), rest[1].toInt(), rest[2].toInt(), rest[3].toInt())
                        "1fv" -> { val v = floats(rest.joinToString(",")); GLES20.glUniform1fv(loc, v.size, v, 0) }
                        "2fv" -> { val v = floats(rest.joinToString(",")); GLES20.glUniform2fv(loc, v.size / 2, v, 0) }
                        "3fv" -> { val v = floats(rest.joinToString(",")); GLES20.glUniform3fv(loc, v.size / 3, v, 0) }
                        "4fv" -> { val v = floats(rest.joinToString(",")); GLES20.glUniform4fv(loc, v.size / 4, v, 0) }
                        "1iv" -> { val v = ints(rest); GLES20.glUniform1iv(loc, v.size, v, 0) }
                        "2iv" -> { val v = ints(rest); GLES20.glUniform2iv(loc, v.size / 2, v, 0) }
                        "3iv" -> { val v = ints(rest); GLES20.glUniform3iv(loc, v.size / 3, v, 0) }
                        "4iv" -> { val v = ints(rest); GLES20.glUniform4iv(loc, v.size / 4, v, 0) }
                        "Matrix2fv" -> { val v = floats(rest.joinToString(",")); GLES20.glUniformMatrix2fv(loc, v.size / 4, false, v, 0) }
                        "Matrix3fv" -> { val v = floats(rest.joinToString(",")); GLES20.glUniformMatrix3fv(loc, v.size / 9, false, v, 0) }
                        "Matrix4fv" -> { val v = floats(rest.joinToString(",")); GLES20.glUniformMatrix4fv(loc, v.size / 16, false, v, 0) }
                    }
                }
                method == "drawArrays" -> { val p = ints(parts); GLES20.glDrawArrays(p[0], p[1], p[2]) }
                method == "drawElements" -> { val p = ints(parts); GLES20.glDrawElements(p[0], p[1], p[2], p[3]) }
                method == "drawArraysInstanced" -> { val p = ints(parts); GLES30.glDrawArraysInstanced(p[0], p[1], p[2], p[3]) }
                method == "drawElementsInstanced" -> { val p = ints(parts); GLES30.glDrawElementsInstanced(p[0], p[1], p[2], p[3], p[4]) }
                method == "enable" -> {
                    // 二分诊断：stencil 通道全吞（builder 标记，定位隐形根因后回退）
                    if (raw.toInt() != GLES20.GL_STENCIL_TEST) GLES20.glEnable(raw.toInt())
                }
                method == "disable" -> GLES20.glDisable(raw.toInt())
                method == "blendFunc" -> { val p = ints(parts); GLES20.glBlendFunc(p[0], p[1]) }
                method == "blendFuncSeparate" -> { val p = ints(parts); GLES20.glBlendFuncSeparate(p[0], p[1], p[2], p[3]) }
                method == "colorMask" -> { val p = ints(parts); GLES20.glColorMask(p[0] != 0, p[1] != 0, p[2] != 0, p[3] != 0) }
                method == "clearColor" -> {
                    val f = raw.split(",").map { it.toFloatOrNull() ?: 0f }
                    GLES20.glClearColor(f[0], f[1], f[2], f[3])
                }
                method == "clear" -> GLES20.glClear(raw.toInt())
                method == "viewport" -> { val p = ints(parts); GLES20.glViewport(p[0], p[1], p[2], p[3]) }
                method == "scissor" -> { val p = ints(parts); GLES20.glScissor(p[0], p[1], p[2], p[3]) }
                method == "lineWidth" -> GLES20.glLineWidth(raw.toFloatOrNull() ?: 1f)
                method == "stencilFunc" -> { val p = ints(parts); GLES20.glStencilFunc(p[0], p[1], p[2]) }
                method == "stencilOp" -> { val p = ints(parts); GLES20.glStencilOp(p[0], p[1], p[2]) }
                method == "stencilMask" -> GLES20.glStencilMask(raw.toInt())
                method == "clearStencil" -> GLES20.glClearStencil(raw.toInt())
                method == "depthFunc" -> GLES20.glDepthFunc(raw.toInt())
                method == "depthMask" -> GLES20.glDepthMask(raw == "1")
                method == "cullFace" -> GLES20.glCullFace(raw.toInt())
                method == "frontFace" -> GLES20.glFrontFace(raw.toInt())
                method == "framebufferTexture2D" -> { val p = ints(parts); GLES20.glFramebufferTexture2D(p[0], p[1], p[2], p[3], p[4]) }
                method == "checkFramebufferStatus" -> return GLES20.glCheckFramebufferStatus(raw.toInt()).toString()
                method == "readPixels" -> {
                    val p = ints(parts)
                    val size = p[2] * p[3] * 4
                    val buf = ByteBuffer.allocateDirect(size)
                    GLES20.glReadPixels(p[0], p[1], p[2], p[3], p[4], p[5], buf)
                    val bytes = ByteArray(size)
                    buf.get(bytes)
                    return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                }
                method == "getError" -> return GLES20.glGetError().toString()
                method == "getParameter" -> {
                    val pname = raw.toInt()
                    return when (pname) {
                        GLES20.GL_MAX_TEXTURE_SIZE, GLES20.GL_MAX_TEXTURE_IMAGE_UNITS,
                        GLES20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS, GLES30.GL_MAX_VERTEX_TEXTURE_IMAGE_UNITS -> {
                            val out = IntArray(1)
                            GLES20.glGetIntegerv(pname, out, 0)
                            out[0].toString()
                        }
                        GLES20.GL_RENDERER -> GLES20.glGetString(GLES20.GL_RENDERER) ?: ""
                        GLES20.GL_VENDOR -> GLES20.glGetString(GLES20.GL_VENDOR) ?: ""
                        GLES20.GL_VERSION -> GLES20.glGetString(GLES20.GL_VERSION) ?: ""
                        else -> "0"
                    }
                }
            }
            return ""
        }
    }

    companion object {
        private const val TAG = "NativeMascot"
    }
}
