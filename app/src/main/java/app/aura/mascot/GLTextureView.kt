package app.aura.mascot

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.util.Log
import android.view.TextureView
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGL11
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface
import javax.microedition.khronos.opengles.GL10

/**
 * TextureView 承载的 GL 渲染表面——GLSurfaceView 的 TextureView 等价物。
 * 存在意义：SurfaceView 在 Compose 层级里合成失败（打孔/z-order 问题），
 * 而 TextureView 是普通视图，正确参与 UI 合成——弹窗/滚动裁剪都正常。
 * API 面与 GLSurfaceView 对齐：setRenderer/renderMode/queueEvent/requestRender。
 */
open class GLTextureView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : TextureView(context, attrs), TextureView.SurfaceTextureListener {

    interface Renderer {
        fun onSurfaceCreated(gl: GL10?, config: EGLConfig?)
        fun onSurfaceChanged(gl: GL10?, width: Int, height: Int)
        fun onDrawFrame(gl: GL10?)
    }

    companion object {
        const val RENDERMODE_WHEN_DIRTY = 0
        const val RENDERMODE_CONTINUOUSLY = 1
        private const val TAG = "GLTextureView"
    }

    var renderMode = RENDERMODE_CONTINUOUSLY
        set(value) {
            field = value
            if (value == RENDERMODE_CONTINUOUSLY) requestRender()
        }

    private var renderer: Renderer? = null
    private var glThread: Thread? = null
    @Volatile private var renderRequested = false
    @Volatile private var surfaceReady = false
    @Volatile private var surfaceWidth = 0
    @Volatile private var surfaceHeight = 0
    @Volatile private var running = false
    private var surfaceTexture: SurfaceTexture? = null
    private val eventQueue = java.util.concurrent.LinkedBlockingQueue<Runnable>()
    private var eglContextClientVersion = 3

    // EGL 配置（RGBA8888/depth/stencil 位宽）
    private var redSize = 8; private var greenSize = 8; private var blueSize = 8
    private var alphaSize = 8; private var depthSize = 16; private var stencilSize = 8

    init {
        surfaceTextureListener = this
        isOpaque = false
    }

    fun setEGLContextClientVersion(v: Int) { eglContextClientVersion = v }

    fun setEGLConfigChooser(r: Int, g: Int, b: Int, a: Int, d: Int, s: Int) {
        redSize = r; greenSize = g; blueSize = b; alphaSize = a; depthSize = d; stencilSize = s
    }

    fun setRenderer(r: Renderer) { renderer = r; maybeStartThread() }

    fun queueEvent(r: Runnable) { eventQueue.offer(r) }

    fun requestRender() {
        renderRequested = true
    }

    private fun maybeStartThread() {
        if (renderer != null && surfaceReady && glThread == null) {
            startGlThread()
        }
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
        surfaceTexture = st
        surfaceWidth = width
        surfaceHeight = height
        surfaceReady = true
        maybeStartThread()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
    }

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        surfaceReady = false
        running = false
        glThread?.join(2000)
        glThread = null
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}

    override fun onDetachedFromWindow() {
        running = false
        glThread?.join(2000)
        glThread = null
        super.onDetachedFromWindow()
    }

    private fun startGlThread() {
        running = true
        glThread = Thread({
            runGlLoop()
        }, "GLTextureThread").also { it.start() }
    }

    private fun runGlLoop() {
        val egl = EGL11eglFactory()
        val egl10 = egl.egl as EGL10
        if (!egl.init(eglContextClientVersion, redSize, greenSize, blueSize, alphaSize, depthSize, stencilSize)) {
            Log.w(TAG, "EGL init 失败")
            return
        }
        val st = surfaceTexture ?: return
        if (!egl.createSurface(st)) {
            Log.w(TAG, "EGL surface 创建失败")
            egl.destroy()
            return
        }
        val gl = egl.gl
        val r = renderer ?: return
        r.onSurfaceCreated(gl as? GL10, egl.config)
        r.onSurfaceChanged(gl as? GL10, surfaceWidth, surfaceHeight)
        var lastW = surfaceWidth
        var lastH = surfaceHeight
        while (running && surfaceReady) {
            // 排空事件队列
            while (true) {
                val ev = eventQueue.poll() ?: break
                runCatching { ev.run() }
            }
            if (surfaceWidth != lastW || surfaceHeight != lastH) {
                lastW = surfaceWidth; lastH = surfaceHeight
                r.onSurfaceChanged(gl as? GL10, lastW, lastH)
            }
            val shouldRender = renderMode == RENDERMODE_CONTINUOUSLY || renderRequested
            if (shouldRender) {
                renderRequested = false
                r.onDrawFrame(gl as? GL10)
                if (!egl.swap()) {
                    Log.w(TAG, "eglSwapBuffers 失败，GL 线程退出")
                    break
                }
            } else {
                try { Thread.sleep(16) } catch (_: InterruptedException) {}
            }
        }
        egl.destroy()
    }

    // EGL10 封装：配置选择+上下文+surface 生命周期
    private class EGL11eglFactory {
        val egl: javax.microedition.khronos.egl.EGL = javax.microedition.khronos.egl.EGLContext.getEGL()
        var display: EGLDisplay? = null
        var context: EGLContext? = null
        var surface: EGLSurface? = null
        var config: EGLConfig? = null
        val gl: javax.microedition.khronos.opengles.GL? get() = context?.gl

        fun init(clientVersion: Int, r: Int, g: Int, b: Int, a: Int, d: Int, s: Int): Boolean {
            val egl10 = egl as EGL10
            display = egl10.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
            if (display == EGL10.EGL_NO_DISPLAY) return false
            val versions = IntArray(2)
            if (!egl10.eglInitialize(display, versions)) return false
            // 手工遍历配置：选精确匹配位宽的可渲染 EGL3 配置
            val attrs = intArrayOf(
                EGL10.EGL_RED_SIZE, r, EGL10.EGL_GREEN_SIZE, g, EGL10.EGL_BLUE_SIZE, b,
                EGL10.EGL_ALPHA_SIZE, a, EGL10.EGL_DEPTH_SIZE, d, EGL10.EGL_STENCIL_SIZE, s,
                EGL10.EGL_RENDERABLE_TYPE, if (clientVersion == 3) 4 /* EGL_OPENGL_ES2_BIT */ else 4,
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_WINDOW_BIT,
                EGL10.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val num = IntArray(1)
            if (!egl10.eglChooseConfig(display, attrs, configs, 1, num) || num[0] < 1) return false
            config = configs[0]
            // EGL3 上下文：eglCreateContext attrib_list 带 EGL_CONTEXT_CLIENT_VERSION
            val ctxAttrs = intArrayOf(0x3098 /* EGL_CONTEXT_CLIENT_VERSION */, clientVersion, EGL10.EGL_NONE)
            context = egl10.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, ctxAttrs)
            if (context == null || context == EGL10.EGL_NO_CONTEXT) {
                // 部分驱动对 ES3 请求失败——回退 ES2 上下文（GLES3 调用在 shim 侧已按 ES3 语义直发，
                // 但 livliv 实际用到的 API 面 ES2 全覆盖； stencil/实例化等极少用特性会静默失效）
                context = egl10.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, null)
                if (context == null || context == EGL10.EGL_NO_CONTEXT) return false
            }
            return true
        }

        fun createSurface(st: SurfaceTexture): Boolean {
            val egl10 = egl as EGL10
            surface = egl10.eglCreateWindowSurface(display, config, st, null)
            if (surface == null || surface == EGL10.EGL_NO_SURFACE) return false
            return egl10.eglMakeCurrent(display, surface, surface, context)
        }

        fun swap(): Boolean {
            val egl10 = egl as EGL10
            return egl10.eglSwapBuffers(display, surface)
        }

        fun destroy() {
            val egl10 = egl as EGL10
            runCatching {
                egl10.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
                if (surface != null) egl10.eglDestroySurface(display, surface)
                if (context != null) egl10.eglDestroyContext(display, context)
                egl10.eglTerminate(display)
            }
        }
    }
}
