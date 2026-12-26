// AuraApp 原生看板娘浏览器环境 shim
// 在 QuickJS 里模拟 player 需要的浏览器子集；WebGL/图像/网络走 __host 桥进 Kotlin。
(function () {
  var host = function (channel, payload) {
    var r = __host_call(channel, payload === undefined ? '' : payload)
    return r
  }

  // ---- 基础时钟 ----
  var performance = { now: function () { return Number(host('perfNow')) } }

  // ---- 定时器：rAF 与 setTimeout 都由宿主帧循环统一驱动 ----
  var timers = []
  var nextTimerId = 1
  var rafCallbacks = []
  function setTimeoutShim(fn, ms) {
    var id = nextTimerId++
    timers.push({ id: id, at: performance.now() + (ms || 0), fn: fn, interval: 0 })
    return id
  }
  function setIntervalShim(fn, ms) {
    var id = nextTimerId++
    timers.push({ id: id, at: performance.now() + (ms || 16), fn: fn, interval: ms || 16 })
    return id
  }
  function clearTimer(id) {
    for (var i = timers.length - 1; i >= 0; i--) if (timers[i].id === id) timers.splice(i, 1)
    for (var j = rafCallbacks.length - 1; j >= 0; j--) if (rafCallbacks[j].__id === id) rafCallbacks.splice(j, 1)
  }
  function requestAnimationFrameShim(fn) {
    fn.__id = nextTimerId++
    rafCallbacks.push(fn)
    return fn.__id
  }
  // 宿主每帧调用：执行到期的 timer 与 rAF 队列
  globalThis.__pumpFrame = function () {
    var now = performance.now()
    for (var i = timers.length - 1; i >= 0; i--) {
      var t = timers[i]
      if (t.at <= now) {
        if (t.interval) { t.at = now + t.interval } else { timers.splice(i, 1) }
        try { t.fn() } catch (e) { host('log', 'timer: ' + (e && e.message || e)) }
      }
    }
    var q = rafCallbacks
    rafCallbacks = []
    for (var k = 0; k < q.length; k++) {
      try { q[k](now) } catch (e) { host('log', 'raf: ' + (e && e.message || e) + ' @ ' + (e && e.stack || '').split('\n').slice(0, 3).join(' | ')) }
    }
    if (globalThis.__glFlush) globalThis.__glFlush() // 帧末一次性落地（定义在 createGLContext 内，经 globalThis 桥出）
    // promise microtask 冲刷：QuickJS 的 promise 是引擎级，job 队列在 eval 返回时自动冲刷
  }

  // ---- localStorage ----
  var localStorage = {
    getItem: function (k) { var v = host('lsGet', String(k)); return v === '' ? null : v },
    setItem: function (k, v) { host('lsSet', JSON.stringify([String(k), String(v)])) },
    removeItem: function (k) { host('lsDel', String(k)) },
  }

  // ---- fetch / Blob / URL（仅覆盖 player 加载模型与纹理的路径）----
  function fetchShim(url) {
    var u = String(url && url.url || url)
    var body = host('fetch', u) // 返回 {status,text?|b64?} JSON
    var meta = {}
    try { meta = JSON.parse(body) } catch (e) { meta = { status: 500, error: String(e) } }
    var ok = meta.status >= 200 && meta.status < 300
    var mk = function (isJson) {
      return Promise.resolve({
        ok: ok,
        status: meta.status,
        headers: { get: function () { return null } },
        text: function () { return Promise.resolve(meta.text || '') },
        json: function () { return Promise.resolve(isJson && meta.text ? JSON.parse(meta.text) : {}) },
        blob: function () {
          return Promise.resolve(makeBlob(meta.b64 || '', meta.mime || 'application/octet-stream'))
        },
        arrayBuffer: function () { return Promise.resolve(b64ToArrayBuffer(meta.b64 || '')) },
      })
    }
    return mk(false)
  }
  function b64ToArrayBuffer(b64) {
    // 热点：模型与纹理二进制。用 host 端解码为紧凑字节数组（number 数组）后封 ArrayBuffer
    var bytes = host('b64decode', b64) // 宿主返回 JSON 数组太浪费——改为二进制通道见下
    // 实际实现：见 makeBlob——多数二进制通过 Blob→createImageBitmap 或直接 arrayBuffer 消费
    // player 对模型文件只用 json/text；纹理走 blob+createImageBitmap。fallback 用 JS atob。
    var bin = atobShim(b64)
    var buf = new ArrayBuffer(bin.length)
    var u8 = new Uint8Array(buf)
    for (var i = 0; i < bin.length; i++) u8[i] = bin.charCodeAt(i)
    return buf
  }
  var B64C = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/'
  // 大载荷专用：base64 直接解码进 Uint8Array，零字符串拼接（atobShim 的 += 是 O(n²) 毒药）
  var B64REV = (function () {
    var t = new Int16Array(128).fill(-1)
    for (var i = 0; i < 64; i++) t[B64C.charCodeAt(i)] = i
    return t
  })()
  function b64ToU8(b64) {
    var len = b64.length
    var pad = b64.charAt(len - 1) === '=' ? (b64.charAt(len - 2) === '=' ? 2 : 1) : 0
    var outLen = (len * 3 >> 2) - pad
    var out = new Uint8Array(outLen)
    var acc = 0, bits = 0, oi = 0
    for (var i = 0; i < len && oi < outLen; i++) {
      var c = b64.charCodeAt(i)
      var v = c < 128 ? B64REV[c] : -1
      if (v < 0) continue
      acc = (acc << 6) | v; bits += 6
      if (bits >= 8) { bits -= 8; out[oi++] = (acc >> bits) & 0xFF }
    }
    return out
  }
  function atobShim(b64) {
    var out = ''
    var bits = 0, acc = 0, n = 0
    for (var i = 0; i < b64.length; i++) {
      var c = B64C.indexOf(b64.charAt(i))
      if (c < 0) continue
      acc = (acc << 6) | c; bits += 6
      if (bits >= 8) { bits -= 8; out += String.fromCharCode((acc >> bits) & 0xFF) }
    }
    return out
  }
  function b64encodeBytes(u8) {
    // 分块数组 join——out += 逐字符是 O(n²) 毒药（顶点流每帧烧 30-150ms）
    var chunks = []
    var chunk = []
    for (var i = 0; i < u8.length; i += 3) {
      var a = u8[i], b = i + 1 < u8.length ? u8[i + 1] : 0, c = i + 2 < u8.length ? u8[i + 2] : 0
      var n = (a << 16) | (b << 8) | c
      chunk.push(B64C[(n >> 18) & 63] + B64C[(n >> 12) & 63] + (i + 1 < u8.length ? B64C[(n >> 6) & 63] : '=') + (i + 2 < u8.length ? B64C[n & 63] : '='))
      if (chunk.length >= 8192) { chunks.push(chunk.join('')); chunk = [] }
    }
    if (chunk.length) chunks.push(chunk.join(''))
    return chunks.join('')
  }

  function makeBlob(b64, mime) {
    return {
      type: mime,
      size: Math.floor(b64.length * 3 / 4),
      __b64: b64,
      arrayBuffer: function () { return Promise.resolve(b64ToArrayBuffer(b64)) },
    }
  }

  // ---- 图像：Image 与 createImageBitmap 都是宿主解码的轻壳 ----
  var nextImageId = 1
  function ImageShim() {
    this.__id = nextImageId++
    this.width = 0
    this.height = 0
    this.naturalWidth = 0
    this.naturalHeight = 0
    this.onload = null
    this.onerror = null
    this.__isAuraImage = true
  }
  Object.defineProperty(ImageShim.prototype, 'src', {
    set: function (u) {
      var self = this
      var url = String(u)
      var r
      if (url.indexOf('blob:aura/') === 0) {
        var b64 = globalThis.__blobLookup(url)
        if (!b64) {
          if (self.onerror) setTimeoutShim(function () { self.onerror(new Error('blob-missing')) }, 0)
          return
        }
        globalThis.__imgN = (globalThis.__imgN || 0) + 1
        host('bootMark', 'tex' + globalThis.__imgN + '-start')
        r = host('imageDecodeB64', b64)
        host('bootMark', 'tex' + globalThis.__imgN + '-decoded')
      } else {
        globalThis.__imgN = (globalThis.__imgN || 0) + 1
        host('bootMark', 'tex' + globalThis.__imgN + '-start')
        r = host('imageDecode', url)
        host('bootMark', 'tex' + globalThis.__imgN + '-decoded')
      }
      try {
        var m = JSON.parse(r)
        if (m.ok) {
          self.width = self.naturalWidth = m.width
          self.height = self.naturalHeight = m.height
          self.__texKey = m.key // 宿主缓存的 RGBA 像素键，texImage2D 直接引用
          // 同步取回像素——2D 网格占用扫描（cellsOf/read2）依赖真实 alpha
          var pb64 = host('imageAlpha', m.key)
          if (pb64) {
            var alpha = b64ToU8(pb64)
            var n = alpha.length
            var px = new Uint8ClampedArray(n * 4)
            for (var pi = 0; pi < n; pi++) px[pi * 4 + 3] = alpha[pi]
            self.__pixels = px
          }
          if (self.onload) setTimeoutShim(function () { self.onload() }, 0)
        } else {
          if (self.onerror) setTimeoutShim(function () { self.onerror(new Error(m.error || 'decode')) }, 0)
        }
      } catch (e) {
        if (self.onerror) setTimeoutShim(function () { self.onerror(e) }, 0)
      }
    },
    get: function () { return '' },
  })
  function createImageBitmapShim(blobOrImage) {
    // blob：webp/png 字节；宿主解码。image：已解码，直接引用。
    if (blobOrImage && blobOrImage.__isAuraImage) {
      return Promise.resolve(blobOrImage)
    }
    if (blobOrImage && blobOrImage.__b64 !== undefined) {
      var r = host('imageDecodeB64', blobOrImage.__b64)
      try {
        var m = JSON.parse(r)
        if (m.ok) {
          var img = new ImageShim()
          img.width = img.naturalWidth = m.width
          img.height = img.naturalHeight = m.height
          img.__texKey = m.key
          var pb64 = host('imageAlpha', m.key)
          if (pb64) {
            var alpha = b64ToU8(pb64)
            var n = alpha.length
            var px = new Uint8ClampedArray(n * 4)
            for (var pi = 0; pi < n; pi++) px[pi * 4 + 3] = alpha[pi]
            img.__pixels = px
          }
          return Promise.resolve(img)
        }
        return Promise.reject(new Error(m.error || 'decode-fail'))
      } catch (e) { return Promise.reject(e) }
    }
    return Promise.reject(new Error('createImageBitmap: unsupported input'))
  }

  // ---- document / window / navigator 最小骨架 ----
  var listeners = {}
  function addEventListenerShim(type, fn) {
    (listeners[type] = listeners[type] || []).push(fn)
  }
  function removeEventListenerShim(type, fn) {
    var l = listeners[type] || []
    for (var i = l.length - 1; i >= 0; i--) if (l[i] === fn) l.splice(i, 1)
  }
  globalThis.__fireEvent = function (type, json) {
    var l = listeners[type] || []
    var ev = json ? JSON.parse(json) : {}
    for (var i = 0; i < l.length; i++) { try { l[i](ev) } catch (e) {} }
  }

  var documentShim = {
    baseURI: 'https://aura.local/',
    hidden: false,
    visibilityState: 'visible',
    createElement: function (tag) {
      if (tag === 'canvas') return createCanvasShim()
      return { style: {}, tagName: String(tag).toUpperCase(), children: [], appendChild: function () {}, setAttribute: function () {} }
    },
    createElementNS: function (ns, tag) { return this.createElement(tag) },
    addEventListener: addEventListenerShim,
    removeEventListener: removeEventListenerShim,
    body: { appendChild: function () {}, style: {} },
    documentElement: { style: {} },
  }

  // ---- canvas 与 WebGL2 外观 ----
  function createCanvasShim() {
    var canvas = {
      width: 300,
      height: 150,
      style: {},
      __isCanvas: true,
      // clientWidth/Height：livliv 尺寸计算依赖（cv.clientWidth*dpr）——CSS 像素=width/dpr 侧无所谓，直接镜像即可
      clientWidth: 300,
      clientHeight: 150,
      addEventListener: addEventListenerShim,
      removeEventListener: removeEventListenerShim,
      getContext: function (kind, attrs) {
        if (kind === 'webgl2' || kind === 'webgl') return createGLContext(canvas)
        if (kind === '2d') return create2DContext(canvas)
        return null
      },
      toDataURL: function () { return 'data:,' },
      setPointerCapture: function () {},
      releasePointerCapture: function () {},
      getBoundingClientRect: function () { return { x: 0, y: 0, left: 0, top: 0, width: canvas.width, height: canvas.height, right: canvas.width, bottom: canvas.height } },
    }
    return canvas
  }

  // 2D context：livliv 网格占用扫描依赖真实像素管线——
  // drawImage(image|canvas, ...) 真实光栅化（含 9 参缩放）、getImageData 真实回读；
  // 其余绘制方法（水印路径等）Proxy 万能 no-op 兜底。
  function ensurePixels(canvas) {
    if (!canvas.__pixels || canvas.__pixels.length !== canvas.width * canvas.height * 4) {
      canvas.__pixels = new Uint8ClampedArray(Math.max(4, canvas.width * canvas.height * 4))
    }
    return canvas.__pixels
  }
  function srcPixels(src) {
    if (!src) return null
    if (src.__pixels) return { d: src.__pixels, w: src.width || src.naturalWidth, h: src.height || src.naturalHeight }
    return null
  }
  function rasterDrawImage(canvas, args) {
        globalThis.__rasT0 = Date.now()
    var src = args[0]
    var sp = srcPixels(src)
    if (!sp) return
    var dst = ensurePixels(canvas)
    var dw = canvas.width, dh = canvas.height
    var sx = 0, sy = 0, sw = sp.w, sh = sp.h, dx = 0, dy = 0, nw = sp.w, nh = sp.h
    if (args.length === 3) {
      dx = args[1]; dy = args[2]
    } else if (args.length === 5) {
      dx = args[1]; dy = args[2]; nw = args[3]; nh = args[4]
    } else if (args.length === 9) {
      sx = args[1]; sy = args[2]; sw = args[3]; sh = args[4]
      dx = args[5]; dy = args[6]; nw = args[7]; nh = args[8]
    }
    // 降采样走近邻快路径：占用扫描链对质量不敏感（细胞 36px 尺度+spread 八向填充兜底），
    // 双线性在 QuickJS 解释执行下是启动期 8.4 秒的真凶——单采样提速约 8-16 倍
    var downscale = nw < sw || nh < sh
    if (downscale) {
      for (var y = 0; y < nh; y++) {
        var ty2 = Math.round(dy + y)
        if (ty2 < 0 || ty2 >= dh) continue
        var syi = Math.max(0, Math.min(sp.h - 1, Math.floor(sy + (y + 0.5) * (sh / nh))))
        var srow = syi * sp.w
        var drow = ty2 * dw
        for (var x = 0; x < nw; x++) {
          var tx2 = Math.round(dx + x)
          if (tx2 < 0 || tx2 >= dw) continue
          var sxi = Math.max(0, Math.min(sp.w - 1, Math.floor(sx + (x + 0.5) * (sw / nw))))
          var si = (srow + sxi) * 4, di = (drow + tx2) * 4
          dst[di] = sp.d[si]; dst[di + 1] = sp.d[si + 1]; dst[di + 2] = sp.d[si + 2]; dst[di + 3] = sp.d[si + 3]
        }
      }
      return
    }
    // 放大/同尺寸：双线性采样（保质量）
    for (var y = 0; y < nh; y++) {
      var ty = Math.round(dy + y)
      if (ty < 0 || ty >= dh) continue
      var v = sy + (y + 0.5) * (sh / nh) - 0.5
      var y0 = Math.max(0, Math.min(sp.h - 1, Math.floor(v)))
      var y1 = Math.max(0, Math.min(sp.h - 1, y0 + 1))
      var fy = v - Math.floor(v)
      for (var x = 0; x < nw; x++) {
        var tx = Math.round(dx + x)
        if (tx < 0 || tx >= dw) continue
        var u = sx + (x + 0.5) * (sw / nw) - 0.5
        var x0 = Math.max(0, Math.min(sp.w - 1, Math.floor(u)))
        var x1 = Math.max(0, Math.min(sp.w - 1, x0 + 1))
        var fx = u - Math.floor(u)
        for (var c = 0; c < 4; c++) {
          var p00 = sp.d[(y0 * sp.w + x0) * 4 + c]
          var p10 = sp.d[(y0 * sp.w + x1) * 4 + c]
          var p01 = sp.d[(y1 * sp.w + x0) * 4 + c]
          var p11 = sp.d[(y1 * sp.w + x1) * 4 + c]
          var top = p00 + (p10 - p00) * fx
          var bot = p01 + (p11 - p01) * fx
          dst[(ty * dw + tx) * 4 + c] = top + (bot - top) * fy
        }
      }
    }
  }
  function create2DContext(canvas) {
    var base = {
      canvas: canvas,
      fillStyle: '#000', strokeStyle: '#000', globalAlpha: 1, globalCompositeOperation: 'source-over',
      lineWidth: 1, lineCap: 'butt', lineJoin: 'miter', font: '10px sans-serif',
      drawImage: function () { rasterDrawImage(canvas, arguments) },
      clearRect: function (x, y, w, h) {
        var dst = ensurePixels(canvas)
        x = x || 0; y = y || 0
        w = w === undefined ? canvas.width : w; h = h === undefined ? canvas.height : h
        for (var yy = y; yy < y + h && yy < canvas.height; yy++) {
          for (var xx = x; xx < x + w && xx < canvas.width; xx++) {
            var o = (yy * canvas.width + xx) * 4
            dst[o] = dst[o + 1] = dst[o + 2] = dst[o + 3] = 0
          }
        }
      },
      getImageData: function (x, y, w, h) {
        var dst = ensurePixels(canvas)
        var out = new Uint8ClampedArray(w * h * 4)
        for (var yy = 0; yy < h; yy++) {
          for (var xx = 0; xx < w; xx++) {
            var sox = x + xx, soy = y + yy
            if (sox >= 0 && sox < canvas.width && soy >= 0 && soy < canvas.height) {
              var so = (soy * canvas.width + sox) * 4
              var oo = (yy * w + xx) * 4
              out[oo] = dst[so]; out[oo + 1] = dst[so + 1]; out[oo + 2] = dst[so + 2]; out[oo + 3] = dst[so + 3]
            }
          }
        }
        return { data: out, width: w, height: h }
      },
      putImageData: function (im, x, y) {
        var dst = ensurePixels(canvas)
        for (var yy = 0; yy < im.height; yy++) {
          for (var xx = 0; xx < im.width; xx++) {
            var tx = x + xx, ty = y + yy
            if (tx >= 0 && tx < canvas.width && ty >= 0 && ty < canvas.height) {
              var so = (yy * im.width + xx) * 4
              var oo = (ty * canvas.width + tx) * 4
              dst[oo] = im.data[so]; dst[oo + 1] = im.data[so + 1]; dst[oo + 2] = im.data[so + 2]; dst[oo + 3] = im.data[so + 3]
            }
          }
        }
      },
      measureText: function () { return { width: 0 } },
      createLinearGradient: function () { return { addColorStop: function () {} } },
      createRadialGradient: function () { return { addColorStop: function () {} } },
      createPattern: function () { return {} },
    }
    return new Proxy(base, {
      get: function (target, prop) {
        if (prop in target) return target[prop]
        var noop = function () {}
        target[prop] = noop
        return noop
      },
      set: function (target, prop, value) { target[prop] = value; return true },
    })
  }

  // ---- WebGL2 外观：方法桥到宿主 ----
  // 对象（buffer/texture/program/shader/vao/fbo/location）全部用正整数句柄
  function createGLContext(canvas) {
    var gl = {
      canvas: canvas,
      __isGL: true,
      drawingBufferWidth: canvas.width,
      drawingBufferHeight: canvas.height,
    }
    // 常量表（WebGL2 子集，与 GLES3 对齐）
    var C = {
      COLOR_BUFFER_BIT: 16384, DEPTH_BUFFER_BIT: 256, STENCIL_BUFFER_BIT: 1024,
      TRIANGLES: 4, TRIANGLE_STRIP: 5, TRIANGLE_FAN: 6, LINES: 1, LINE_STRIP: 3, POINTS: 0,
      ARRAY_BUFFER: 34962, ELEMENT_ARRAY_BUFFER: 34963,
      STATIC_DRAW: 35044, DYNAMIC_DRAW: 35048, STREAM_DRAW: 35040,
      TEXTURE_2D: 3553, TEXTURE0: 33984, TEXTURE1: 33985,
      TEXTURE_MIN_FILTER: 10241, TEXTURE_MAG_FILTER: 10240, TEXTURE_WRAP_S: 10242, TEXTURE_WRAP_T: 10243,
      NEAREST: 9728, LINEAR: 9729, NEAREST_MIPMAP_NEAREST: 9984, LINEAR_MIPMAP_NEAREST: 9985, NEAREST_MIPMAP_LINEAR: 9986, LINEAR_MIPMAP_LINEAR: 9987,
      CLAMP_TO_EDGE: 33071, REPEAT: 10497, MIRRORED_REPEAT: 33648,
      RGBA: 6408, RGB: 6407, RGBA8: 32856, RGB8: 32849, LUMINANCE: 6409, ALPHA: 6406, RED: 6403, R8: 33321,
      UNSIGNED_BYTE: 5121, UNSIGNED_SHORT: 5123, UNSIGNED_INT: 5125, FLOAT: 5126, BYTE: 5120, SHORT: 5122, INT: 5124,
      VERTEX_SHADER: 35633, FRAGMENT_SHADER: 35632,
      COMPILE_STATUS: 35713, LINK_STATUS: 35714,
      BLEND: 3042, SRC_ALPHA: 770, ONE_MINUS_SRC_ALPHA: 771, ONE: 1, ZERO: 0, SRC_COLOR: 768, DST_COLOR: 774,
      DEPTH_TEST: 2929, STENCIL_TEST: 2960, CULL_FACE: 2884, SCISSOR_TEST: 3089, DITHER: 3024,
      LEQUAL: 515, LESS: 513, ALWAYS: 519, EQUAL: 514, NOTEQUAL: 517, GEQUAL: 518, GREATER: 516, NEVER: 512,
      KEEP: 7680, REPLACE: 7681, INCR: 7682, DECR: 7683, INVERT: 5386, INCR_WRAP: 34055, DECR_WRAP: 34056,
      FRAMEBUFFER: 36160, COLOR_ATTACHMENT0: 36064, RENDERBUFFER: 36161,
      UNPACK_ALIGNMENT: 3317, PACK_ALIGNMENT: 3333, UNPACK_PREMULTIPLY_ALPHA_WEBGL: 37441, UNPACK_FLIP_Y_WEBGL: 37440, UNPACK_COLORSPACE_CONVERSION_WEBGL: 37443,
      MAX_TEXTURE_SIZE: 3379, MAX_TEXTURE_IMAGE_UNITS: 34930, MAX_VERTEX_TEXTURE_IMAGE_UNITS: 35660, MAX_COMBINED_TEXTURE_IMAGE_UNITS: 35661, RENDERER: 7937, VENDOR: 7936, VERSION: 7938, SHADING_LANGUAGE_VERSION: 35724,
      FRONT: 1028, BACK: 1029, FRONT_AND_BACK: 1032, CCW: 2305, CW: 2304,
      FALSE: 0, TRUE: 1, NONE: 0,
      UNIFORM_BLOCK_BINDING: 35391, // unused placeholder safe
    }
    for (var k in C) gl[k] = C[k]

    // GL 批量：steady-state 帧内全是 void 调用——攒进批缓冲一次 JNI 冲刷（每帧百次往返是大头）
    var DIRECT = {}
    ;['createBuffer','createTexture','createProgram','createShader','createFramebuffer','createVertexArray',
      'getShaderParameter','getShaderInfoLog','getProgramParameter','getProgramInfoLog','getAttribLocation',
      'getUniformLocation','checkFramebufferStatus','readPixels','getError','getParameter'
    ].forEach(function (m) { DIRECT[m] = true })
    var glBatch = []
    function flushBatch() {
      if (!glBatch.length) return
      var payload = glBatch.join('\n')
      glBatch = []
      host('glBatch', payload)
    }
    globalThis.__glFlush = flushBatch
    function call(method, args) {
      var line = method + '\u0001' + (args === undefined ? '' : args)
      if (DIRECT[method]) {
        flushBatch() // 保序：读值调用前必须先把积压的绘制状态落地
        return host('gl', line)
      }
      glBatch.push(line)
      return ''
    }
    function b64of(data) {
      // typed array / arraybuffer / DataView → base64
      var u8
      if (data instanceof ArrayBuffer) u8 = new Uint8Array(data)
      else if (ArrayBuffer.isView(data)) u8 = new Uint8Array(data.buffer, data.byteOffset, data.byteLength)
      else if (typeof data === 'number') return null // bufferData(size) 形式
      else return null
      return b64encodeBytes(u8)
    }
    function numarr(v) {
      // uniform 向量：typed array / 普通数组 → 逗号分隔
      if (!v) return ''
      var out = []
      for (var i = 0; i < v.length; i++) out.push(v[i])
      return out.join(',')
    }

    // —— 句柄类 ——
    ;['createBuffer','createTexture','createProgram','createShader','createFramebuffer','createVertexArray'].forEach(function (m) {
      gl[m] = function (a) { return Number(call(m, m === 'createShader' ? String(a) : '')) }
    })
    ;['deleteBuffer','deleteTexture','deleteProgram','deleteShader','deleteFramebuffer','deleteVertexArray'].forEach(function (m) {
      gl[m] = function (h) { call(m, String(h || 0)) }
    })
    ;['bindBuffer','bindTexture','bindFramebuffer'].forEach(function (m) {
      gl[m] = function (target, h) {
        return call(m, target + ',' + (h || 0))
      }
    })
    // bindVertexArray 单参数（句柄）——走通用循环会把句柄错绑成 0（livliv 全部件 VAO 坍缩的终审真凶）
    gl.bindVertexArray = function (vao) { call('bindVertexArray', String(vao || 0)) }
    gl.activeTexture = function (u) { call('activeTexture', String(u)) }
    gl.useProgram = function (h) { call('useProgram', String(h || 0)) }

    // —— shader/program ——
    gl.shaderSource = function (h, src) { call('shaderSource', JSON.stringify([h, src])) }
    gl.compileShader = function (h) { call('compileShader', String(h)) }
    gl.getShaderParameter = function (h, pname) { var r = call('getShaderParameter', h + ',' + pname); return r === '1' ? true : r === '0' ? false : r }
    gl.getShaderInfoLog = function (h) { return call('getShaderInfoLog', String(h)) }
    gl.attachShader = function (p, h) { call('attachShader', p + ',' + h) }
    gl.detachShader = function (p, h) { call('detachShader', p + ',' + h) }
    gl.bindAttribLocation = function (p, i, n) { call('bindAttribLocation', JSON.stringify([p, i, n])) }
    gl.linkProgram = function (p) { call('linkProgram', String(p)) }
    gl.getProgramParameter = function (p, pname) { var r = call('getProgramParameter', p + ',' + pname); return r === '1' ? true : r === '0' ? false : r }
    gl.getProgramInfoLog = function (p) { return call('getProgramInfoLog', String(p)) }
    gl.getAttribLocation = function (p, n) { return Number(call('getAttribLocation', JSON.stringify([p, n]))) }
    gl.getUniformLocation = function (p, n) { var i = Number(call('getUniformLocation', JSON.stringify([p, n]))); return i < 0 ? null : i + 1 } // +1 偏移

    // —— buffer ——
    gl.bufferData = function (target, dataOrSize, usage) {
      if (typeof dataOrSize === 'number') return call('bufferData', target + ',' + usage + ',size:' + dataOrSize)
      call('bufferData', target + ',' + usage + ',b64:' + (b64of(dataOrSize) || ''))
    }
    gl.bufferSubData = function (target, offset, data) {
      call('bufferSubData', target + ',' + offset + ',' + (b64of(data) || ''))
    }

    // —— texture ——
    gl.texParameteri = function (t, pname, param) { call('texParameteri', t + ',' + pname + ',' + param) }
    gl.texParameterf = function (t, pname, param) { call('texParameteri', t + ',' + pname + ',' + param) }
    gl.pixelStorei = function (pname, param) {
      // UNPACK_FLIP_Y/PREMULTIPLY/COLORSPACE 是 web 扩展，宿主记录即可
      call('pixelStorei', pname + ',' + param)
    }
    gl.generateMipmap = function (t) { call('generateMipmap', String(t)) }
    gl.texImage2D = function () {
      var a = arguments
      if (a.length === 6) {
        // texImage2D(target,level,internalformat,format,type,source)
        var src = a[5]
        if (src && src.__isAuraImage && src.__texKey) {
          call('texImage2DImage', a[0] + ',' + a[1] + ',' + a[2] + ',' + a[3] + ',' + a[4] + ',' + src.__texKey)
        } else if (src && src.__isCanvas && src.__pixels) {
          // canvas 源（水印合成层）：直接上传 shim 像素——黑矩形修复
          call('texImage2DData', a[0] + ',' + a[1] + ',' + a[2] + ',' + src.width + ',' + src.height + ',0,' + a[3] + ',' + a[4] + ',' + b64encodeBytes(src.__pixels))
        } else {
          call('texImage2DImage', a[0] + ',' + a[1] + ',' + a[2] + ',' + a[3] + ',' + a[4] + ',')
        }
      } else if (a.length === 9) {
        // texImage2D(target,level,internalformat,w,h,border,format,type,pixels)
        var px = a[8]
        if (px === null) {
          call('texImage2DNull', a[0] + ',' + a[1] + ',' + a[2] + ',' + a[3] + ',' + a[4] + ',' + a[5] + ',' + a[6] + ',' + a[7])
        } else {
          call('texImage2DData', a[0] + ',' + a[1] + ',' + a[2] + ',' + a[3] + ',' + a[4] + ',' + a[5] + ',' + a[6] + ',' + a[7] + ',' + (b64of(px) || ''))
        }
      }
    }
    gl.texSubImage2D = function () {
      var a = arguments
      if (a.length === 9) {
        call('texSubImage2D', a[0] + ',' + a[1] + ',' + a[2] + ',' + a[3] + ',' + a[4] + ',' + a[5] + ',' + a[6] + ',' + a[7] + ',' + (b64of(a[8]) || ''))
      }
    }

    // —— vertex ——
    gl.enableVertexAttribArray = function (i) { call('enableVertexAttribArray', String(i)) }
    gl.disableVertexAttribArray = function (i) { call('disableVertexAttribArray', String(i)) }
    gl.vertexAttribPointer = function (i, size, type, norm, stride, offset) {
      call('vertexAttribPointer', [i, size, type, norm ? 1 : 0, stride, offset].join(','))
    }
    gl.vertexAttribDivisor = function (i, d) { call('vertexAttribDivisor', i + ',' + d) }

    // —— uniforms ——
    function uloc(loc) { return typeof loc === 'number' ? loc - 1 : -1 } // 还原宿主索引
    ;['1f','1i','2f','2i','3f','3i','4f','4i'].forEach(function (n) {
      gl['uniform' + n] = function () {
        var a = arguments
        var vals = []
        for (var i = 1; i < a.length; i++) vals.push(a[i])
        call('uniform' + n, uloc(a[0]) + ',' + vals.join(','))
      }
    })
    ;['1fv','1iv','2fv','2iv','3fv','3iv','4fv','4iv'].forEach(function (n) {
      gl['uniform' + n] = function (loc, v) {
        call('uniform' + n, uloc(loc) + ',' + numarr(v))
      }
    })
    ;['Matrix2fv','Matrix3fv','Matrix4fv'].forEach(function (n) {
      gl['uniform' + n] = function (loc, transpose, v) {
        call('uniform' + n, uloc(loc) + ',' + numarr(v))
      }
    })

    // —— draw ——
    gl.drawArrays = function (mode, first, count) { call('drawArrays', mode + ',' + first + ',' + count) }
    gl.drawElements = function (mode, count, type, offset) { call('drawElements', mode + ',' + count + ',' + type + ',' + offset) }
    gl.drawArraysInstanced = function (mode, first, count, inst) { call('drawArraysInstanced', mode + ',' + first + ',' + count + ',' + inst) }
    gl.drawElementsInstanced = function (mode, count, type, offset, inst) { call('drawElementsInstanced', mode + ',' + count + ',' + type + ',' + offset + ',' + inst) }

    // —— state ——
    ;['enable','disable'].forEach(function (m) { gl[m] = function (cap) { call(m, String(cap)) } })
    gl.blendFunc = function (s, d) { call('blendFunc', s + ',' + d) }
    gl.blendFuncSeparate = function (s, d, sa, da) { call('blendFuncSeparate', [s, d, sa, da].join(',')) }
    gl.colorMask = function (r, g, b, a) { call('colorMask', (r ? 1 : 0) + ',' + (g ? 1 : 0) + ',' + (b ? 1 : 0) + ',' + (a ? 1 : 0)) }
    gl.clearColor = function (r, g, b, a) { call('clearColor', r + ',' + g + ',' + b + ',' + a) }
    gl.clear = function (mask) { call('clear', String(mask)) }
    gl.viewport = function (x, y, w, h) { call('viewport', x + ',' + y + ',' + w + ',' + h) }
    gl.scissor = function (x, y, w, h) { call('scissor', x + ',' + y + ',' + w + ',' + h) }
    gl.lineWidth = function (w) { call('lineWidth', String(w)) }
    gl.stencilFunc = function (f, ref, mask) { call('stencilFunc', f + ',' + ref + ',' + mask) }
    gl.stencilOp = function (a, b, c) { call('stencilOp', a + ',' + b + ',' + c) }
    gl.stencilMask = function (m) { call('stencilMask', String(m)) }
    gl.clearStencil = function (s) { call('clearStencil', String(s)) }
    gl.depthFunc = function (f) { call('depthFunc', String(f)) }
    gl.depthMask = function (m) { call('depthMask', m ? '1' : '0') }
    gl.cullFace = function (f) { call('cullFace', String(f)) }
    gl.frontFace = function (f) { call('frontFace', String(f)) }
    gl.framebufferTexture2D = function (t, att, tt, tex, level) { call('framebufferTexture2D', [t, att, tt, tex || 0, level].join(',')) }
    gl.checkFramebufferStatus = function (t) { return Number(call('checkFramebufferStatus', String(t))) }
    gl.readPixels = function (x, y, w, h, format, type, pixels) {
      var r = call('readPixels', x + ',' + y + ',' + w + ',' + h + ',' + format + ',' + type)
      // r 是 base64——写回 typed array
      if (r && pixels) {
        var bin = atobShim(r)
        var u8 = new Uint8Array(pixels.buffer || pixels)
        var off = pixels.byteOffset || 0
        for (var i = 0; i < bin.length && i < u8.length; i++) u8[i] = bin.charCodeAt(i)
      }
    }
    gl.getError = function () { return Number(call('getError', '')) }
    gl.getParameter = function (pname) {
      var r = call('getParameter', String(pname))
      if (pname === C.MAX_TEXTURE_SIZE || pname === C.MAX_TEXTURE_IMAGE_UNITS || pname === C.MAX_COMBINED_TEXTURE_IMAGE_UNITS) return Number(r)
      return r
    }
    gl.getExtension = function (name) {
      if (name === 'WEBGL_debug_renderer_info') {
        return { UNMASKED_RENDERER_WEBGL: 37446, UNMASKED_VENDOR_WEBGL: 37445 }
      }
      if (name === 'EXT_texture_filter_anisotropic') return {}
      return null
    }
    gl.getSupportedExtensions = function () { return ['WEBGL_debug_renderer_info'] }
    gl.isContextLost = function () { return false }
    gl.getContextAttributes = function () { return { alpha: true, antialias: true, depth: true, stencil: true, premultipliedAlpha: true, preserveDrawingBuffer: false } }

    return gl
  }

  // ---- window/globalThis 表面 ----
  var windowShim = {
    devicePixelRatio: Number(host('dpr')) || 2,
    innerWidth: Number(host('viewWidth')) || 360,
    innerHeight: Number(host('viewHeight')) || 200,
    addEventListener: addEventListenerShim,
    removeEventListener: removeEventListenerShim,
    setTimeout: setTimeoutShim,
    setInterval: setIntervalShim,
    clearTimeout: clearTimer,
    clearInterval: clearTimer,
    requestAnimationFrame: requestAnimationFrameShim,
    cancelAnimationFrame: clearTimer,
    performance: performance,
    document: null, // 下面回填
    navigator: { language: 'zh-CN', userAgent: 'AuraNativeMascot/1.0', mediaDevices: null, audioSession: null },
    localStorage: localStorage,
    location: { href: 'https://aura.local/', origin: 'https://aura.local', protocol: 'https:', host: 'aura.local', pathname: '/' },
    AudioContext: undefined,
    webkitAudioContext: undefined,
    Image: ImageShim,
    fetch: fetchShim,
    createImageBitmap: createImageBitmapShim,
    atob: atobShim,
    URL: URLShim,
    Blob: BlobShim,
    OffscreenCanvas: function (w, h) { var c = createCanvasShim(); c.width = w; c.height = h; return c },
  }
  documentShim.defaultView = windowShim
  windowShim.document = documentShim

  // ---- 浏览器内建 stub：AbortController / URL / TextDecoder / crypto / Blob ----
  function AbortSignalShim() { this.aborted = false; this.__l = [] }
  AbortSignalShim.prototype.addEventListener = function (t, f) { if (t === 'abort') this.__l.push(f) }
  AbortSignalShim.prototype.removeEventListener = function () {}
  function AbortControllerShim() { this.signal = new AbortSignalShim() }
  AbortControllerShim.prototype.abort = function () {
    if (this.signal.aborted) return
    this.signal.aborted = true
    for (var i = 0; i < this.signal.__l.length; i++) { try { this.signal.__l[i]() } catch (e) {} }
  }

  // 最小但正确的 URL 解析：够支撑 player 的相对路径解析（./textures/x.webp 相对 model.json）
  function resolvePath(base, rel) {
    if (/^https?:\/\//.test(rel)) return rel
    if (rel.charAt(0) === '/') {
      var m = base.match(/^(https?:\/\/[^/]+)/)
      return (m ? m[1] : '') + rel
    }
    var dir = base.replace(/[?#].*$/, '').replace(/\/[^/]*$/, '/')
    var parts = (dir + rel).split('/')
    var out = []
    for (var i = 0; i < parts.length; i++) {
      var seg = parts[i]
      if (seg === '.') continue
      if (seg === '..') { out.pop(); continue }
      out.push(seg)
    }
    return out.join('/')
  }
  function URLShim(url, base) {
    var u = String(url)
    if (base && !/^https?:\/\//.test(u)) u = resolvePath(String(base), u)
    else if (!/^https?:\/\//.test(u)) u = resolvePath('https://aura.local/', u)
    this.href = u
    var m = u.match(/^(https?):\/\/([^/]+)(\/[^?#]*)?([?][^#]*)?/)
    this.protocol = m ? m[1] + ':' : 'https:'
    this.host = m ? m[2] : 'aura.local'
    this.pathname = (m && m[3]) || '/'
    this.search = (m && m[4]) || ''
    this.origin = this.protocol + '//' + this.host
  }
  // Blob 构造器：把 parts 拼成字节后 base64 存储，与 makeBlob 形状一致
  function BlobShim(parts, opts) {
    var u8s = []
    var total = 0
    ;(parts || []).forEach(function (part) {
      var u8
      if (part instanceof ArrayBuffer) u8 = new Uint8Array(part)
      else if (ArrayBuffer.isView(part)) u8 = new Uint8Array(part.buffer, part.byteOffset, part.byteLength)
      else if (typeof part === 'string') {
        u8 = new Uint8Array(part.length)
        for (var i = 0; i < part.length; i++) u8[i] = part.charCodeAt(i) & 0xFF
      } else u8 = new Uint8Array(0)
      u8s.push(u8)
      total += u8.length
    })
    var all = new Uint8Array(total)
    var off = 0
    u8s.forEach(function (u8) { all.set(u8, off); off += u8.length })
    this.type = (opts && opts.type) || 'application/octet-stream'
    this.size = total
    this.__b64 = b64encodeBytes(all)
    var self = this
    this.arrayBuffer = function () {
      var copy = new Uint8Array(all)
      return Promise.resolve(copy.buffer)
    }
  }

  var blobRegistry = {}
  var nextBlobId = 1
  globalThis.__blobRegister = function (blob) {
    var id = 'blob:aura/' + (nextBlobId++)
    blobRegistry[id] = blob && blob.__b64 !== undefined ? blob.__b64 : ''
    return id
  }
  URLShim.createObjectURL = function (blob) { return globalThis.__blobRegister(blob) }
  URLShim.revokeObjectURL = function (u) { delete blobRegistry[u] }
  globalThis.__blobLookup = function (u) { return blobRegistry[u] }
  URLShim.prototype.toString = function () { return this.href }

  function URLSearchParamsShim(init) {
    this.__map = {}
    var q = String(init || '').replace(/^\?/, '')
    if (q) q.split('&').forEach(function (kv) {
      var p = kv.split('=')
      if (p[0]) this.__map[decodeURIComponent(p[0])] = decodeURIComponent(p[1] || '')
    }, this)
  }
  URLSearchParamsShim.prototype.get = function (k) { return k in this.__map ? this.__map[k] : null }
  URLSearchParamsShim.prototype.set = function (k, v) { this.__map[k] = String(v) }
  URLSearchParamsShim.prototype.has = function (k) { return k in this.__map }

  // UTF-8 解码：模型 json 是 ascii 主导，容错实现即可
  function TextDecoderShim() {}
  TextDecoderShim.prototype.decode = function (buf) {
    var u8 = buf instanceof ArrayBuffer ? new Uint8Array(buf) : new Uint8Array(buf.buffer, buf.byteOffset || 0, buf.byteLength)
    var out = ''
    var i = 0
    while (i < u8.length) {
      var c = u8[i]
      if (c < 0x80) { out += String.fromCharCode(c); i += 1 }
      else if (c < 0xE0) { out += String.fromCharCode(((c & 31) << 6) | (u8[i + 1] & 63)); i += 2 }
      else if (c < 0xF0) { out += String.fromCharCode(((c & 15) << 12) | ((u8[i + 1] & 63) << 6) | (u8[i + 2] & 63)); i += 3 }
      else {
        var cp = ((c & 7) << 18) | ((u8[i + 1] & 63) << 12) | ((u8[i + 2] & 63) << 6) | (u8[i + 3] & 63)
        cp -= 0x10000
        out += String.fromCharCode(0xD800 + (cp >> 10), 0xDC00 + (cp & 1023))
        i += 4
      }
    }
    return out
  }

  var cryptoShim = {
    getRandomValues: function (arr) {
      for (var i = 0; i < arr.length; i++) arr[i] = Math.floor(Math.random() * 256)
      return arr
    },
    randomUUID: function () {
      return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
        var r = Math.random() * 16 | 0
        return (c === 'x' ? r : (r & 3) | 8).toString(16)
      })
    },
  }

  // Path2D：livliv 仅用于品牌水印绘制——stub 存路径串，stroke/fill no-op，不影响角色渲染
  function Path2DShim(d) { this.__d = d || '' }

  globalThis.Path2D = Path2DShim
  globalThis.AbortController = AbortControllerShim
  globalThis.AbortSignal = AbortSignalShim
  globalThis.URL = URLShim
  globalThis.URLSearchParams = URLSearchParamsShim
  globalThis.TextDecoder = TextDecoderShim
  globalThis.crypto = cryptoShim

  // 顶层全局绑定（player 用裸名访问）
  globalThis.window = windowShim
  globalThis.document = documentShim
  globalThis.navigator = windowShim.navigator
  globalThis.performance = performance
  globalThis.localStorage = localStorage
  globalThis.location = windowShim.location
  globalThis.devicePixelRatio = windowShim.devicePixelRatio
  globalThis.innerWidth = windowShim.innerWidth
  globalThis.innerHeight = windowShim.innerHeight
  globalThis.addEventListener = addEventListenerShim
  globalThis.removeEventListener = removeEventListenerShim
  globalThis.setTimeout = setTimeoutShim
  globalThis.setInterval = setIntervalShim
  globalThis.clearTimeout = clearTimer
  globalThis.clearInterval = clearTimer
  globalThis.requestAnimationFrame = requestAnimationFrameShim
  globalThis.cancelAnimationFrame = clearTimer
  globalThis.fetch = fetchShim
  globalThis.Image = ImageShim
  globalThis.createImageBitmap = createImageBitmapShim
  globalThis.atob = atobShim
  globalThis.OffscreenCanvas = windowShim.OffscreenCanvas
  globalThis.__createCanvas = createCanvasShim
})()
