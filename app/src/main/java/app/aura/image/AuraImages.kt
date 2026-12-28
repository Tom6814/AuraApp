package app.aura.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.fetch.DrawableResult
import coil.fetch.Fetcher
import coil.request.Options
import androidx.compose.runtime.mutableStateMapOf
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class AuraImageRequest(
    val url: String,
    val photoId: String?,
    val scrambleId: Long?,
    val removeWatermark: Boolean = false,
    val localPath: String? = null,
)

fun coverImageRequest(url: String?): AuraImageRequest =
    AuraImageRequest(url = url.orEmpty(), photoId = null, scrambleId = null)

@Volatile
private var sharedLoader: ImageLoader? = null

/** One loader for covers and pages, so they share a memory budget and a connection pool. */
fun auraImageLoader(context: Context): ImageLoader =
    sharedLoader ?: synchronized(ReaderImageMetrics) {
        sharedLoader ?: createLoader(context.applicationContext).also { sharedLoader = it }
    }

private val downloadClient by lazy { OkHttpClient() }

/** Saves the original bytes. Server and network trouble throws IOException and is worth retrying; a refusal is not. */
suspend fun downloadImage(url: String, target: java.io.File) = kotlinx.coroutines.runInterruptible(Dispatchers.IO) {
    val request = Request.Builder().url(url).header("User-Agent", JM_USER_AGENT).build()
    downloadClient.newCall(request).execute().use { response ->
        if (response.code >= 500 || response.code == 429) throw java.io.IOException("图片服务器繁忙：HTTP ${response.code}")
        check(response.isSuccessful) { "图片请求失败：HTTP ${response.code}" }
        val bytes = response.body?.bytes() ?: throw java.io.IOException("图片响应为空")
        target.parentFile?.mkdirs()
        val temp = java.io.File(target.parentFile, "${target.name}.tmp")
        temp.writeBytes(bytes)
        check(temp.renameTo(target)) { "无法保存图片" }
    }
}

private fun createLoader(context: Context): ImageLoader {
    val client = OkHttpClient()
    return ImageLoader.Builder(context)
        .memoryCache {
            MemoryCache.Builder(context)
                .maxSizePercent(0.18)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("image_cache"))
                .maxSizeBytes(96L * 1024L * 1024L)
                .build()
        }
        .components {
            add(JmDescrambleFetcher.Factory(client))
        }
        .build()
}

object ReaderImageMetrics {
    private val widthHeightRatios = mutableStateMapOf<String, Float>()

    fun record(url: String, width: Int, height: Int) {
        if (width > 0 && height > 0) {
            widthHeightRatios[url] = (width.toFloat() / height.toFloat()).coerceIn(0.2f, 1.4f)
        }
    }

    fun widthHeightRatio(url: String): Float? = widthHeightRatios[url]
}

private class JmDescrambleFetcher(
    private val data: AuraImageRequest,
    private val context: Context,
    private val client: OkHttpClient,
    private val requestedWidth: Int,
) : Fetcher {
    override suspend fun fetch(): DrawableResult = withContext(Dispatchers.IO) {
        val cacheKey = processedCacheKey()
        val cached = readProcessedCache(context, cacheKey)
        val output: Bitmap
        var dataSource = DataSource.DISK
        if (cached != null) {
            ReaderImageMetrics.record(data.url, cached.width, cached.height)
            output = cached
        } else {
            dataSource = DataSource.NETWORK
            val localFile = data.localPath?.let { path -> java.io.File(path) }
            val bytes = if (localFile != null && localFile.exists() && localFile.length() > 0) {
                localFile.readBytes()
            } else {
                val request = Request.Builder()
                    .url(data.url)
                    .header("User-Agent", JM_USER_AGENT)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("图片请求失败：HTTP ${response.code}")
                    }
                    response.body?.bytes() ?: error("图片响应为空")
                }
            }
            val decoded = decodeReaderBitmap(bytes, targetWidth())
                ?: error("图片格式无法解码")
            ReaderImageMetrics.record(data.url, decoded.width, decoded.height)
            val rearranged = if (data.needsDescramble()) {
                val imageName = data.url.substringAfterLast('/').substringBeforeLast('.')
                val episodeId = data.photoId?.toLongOrNull() ?: 0L
                val slices = segmentationNum(episodeId, data.scrambleId ?: 0L, imageName)
                if (slices > 1) {
                    val rearrangedBitmap = descrambleBitmap(decoded, slices)
                    if (rearrangedBitmap !== decoded) {
                        decoded.recycle()
                    }
                    rearrangedBitmap
                } else {
                    decoded
                }
            } else {
                decoded
            }
            output = if (data.removeWatermark && data.photoId != null) {
                runCatching { WatermarkCleaner.removeBottomLeftWatermark(context, rearranged) }.getOrDefault(rearranged)
            } else {
                rearranged
            }
            runCatching { writeProcessedCache(context, cacheKey, output) }
        }
        DrawableResult(
            drawable = BitmapDrawable(context.resources, output),
            isSampled = false,
            dataSource = dataSource,
        )
    }

    private fun processedCacheKey(): String {
        val raw = listOf(
            data.url,
            data.scrambleId?.toString().orEmpty(),
            data.photoId.orEmpty(),
            if (data.removeWatermark) "wm1" else "wm0",
            if (data.localPath != null) "local:${java.io.File(data.localPath).lastModified()}" else "net",
            "w${targetWidth() / 256}",
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }.take(32)
    }

    private fun cacheDirectory(context: Context): java.io.File {
        return context.cacheDir.resolve("processed_images").apply { mkdirs() }
    }

    private fun readProcessedCache(context: Context, key: String): Bitmap? {
        val file = java.io.File(cacheDirectory(context), "$key.img")
        if (!file.exists() || file.length() <= 0L) {
            return null
        }
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        file.setLastModified(System.currentTimeMillis())
        return bitmap
    }

    private fun writeProcessedCache(context: Context, key: String, bitmap: Bitmap) {
        val dir = cacheDirectory(context)
        val file = java.io.File(dir, "$key.img")
        val stream = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)
        file.writeBytes(stream.toByteArray())
        trimProcessedCache(dir)
    }

    private fun trimProcessedCache(dir: java.io.File) {
        val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        val cap = 160L * 1024L * 1024L
        for (file in files) {
            if (total <= cap) {
                break
            }
            total -= file.length()
            file.delete()
        }
    }

    private fun AuraImageRequest.needsDescramble(): Boolean {
        return photoId != null &&
            (scrambleId ?: 0L) > 0L &&
            !url.substringAfterLast('/').endsWith(".gif", ignoreCase = true)
    }

    private fun targetWidth(): Int {
        val screenWidth = context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val readerWidth = (screenWidth * 1.25f).toInt().coerceIn(720, 1600)
        return when {
            data.photoId != null -> readerWidth
            requestedWidth > 0 -> requestedWidth.coerceAtMost(readerWidth)
            else -> readerWidth
        }
    }

    private fun decodeReaderBitmap(bytes: ByteArray, targetWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }
        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= targetWidth) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
    }

    class Factory(
        private val client: OkHttpClient,
    ) : Fetcher.Factory<AuraImageRequest> {
        override fun create(
            data: AuraImageRequest,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher {
            val requestedWidth = (options.size.width as? coil.size.Dimension.Pixels)?.px ?: 0
            return JmDescrambleFetcher(data, options.context, client, requestedWidth)
        }
    }
}

private fun descrambleBitmap(source: Bitmap, slices: Int): Bitmap {
    val width = source.width
    val height = source.height
    val output = Bitmap.createBitmap(width, height, source.config ?: Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val remainder = height % slices
    val sliceHeight = height / slices
    var outputY = 0
    for (index in slices - 1 downTo 0) {
        val startY = sliceHeight * index
        var endY = sliceHeight * (index + 1)
        if (index == slices - 1) {
            endY += remainder
        }
        val segmentHeight = endY - startY
        if (segmentHeight <= 0) {
            continue
        }
        canvas.drawBitmap(
            source,
            Rect(0, startY, width, endY),
            Rect(0, outputY, width, outputY + segmentHeight),
            null,
        )
        outputY += segmentHeight
    }
    source.recycle()
    return output
}

private fun segmentationNum(episodeId: Long, scrambleId: Long, imageName: String): Int {
    if (episodeId < scrambleId) {
        return 0
    }
    if (episodeId < 268_850) {
        return 10
    }
    val digest = md5Hex("$episodeId$imageName")
    val keyCode = digest[31].code
    return if (episodeId > 421_926) {
        (keyCode % 8) * 2 + 2
    } else {
        (keyCode % 10) * 2 + 2
    }
}

private fun md5Hex(value: String): String {
    val digest = MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> "%02x".format(byte) }
}

const val JM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36"
