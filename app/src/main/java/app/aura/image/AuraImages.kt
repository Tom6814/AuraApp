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
import app.aura.core.provider.local.jm.JmApiClient
import app.aura.core.provider.local.jm.JmImageHosts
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
    val bytes = fetchImageBytes(downloadClient, url)
    target.parentFile?.mkdirs()
    val temp = java.io.File(target.parentFile, "${target.name}.tmp")
    temp.writeBytes(bytes)
    check(temp.renameTo(target)) { "无法保存图片" }
}

private fun fetchImageBytes(client: OkHttpClient, url: String): ByteArray {
    val candidates = JmImageHosts.candidateUrls(url)
    var lastError: Exception = java.io.IOException("图片请求失败")
    var retriableError: java.io.IOException? = null
    for (candidate in candidates) {
        try {
            val requestBuilder = Request.Builder()
                .url(candidate)
                .header("User-Agent", JM_USER_AGENT)
            if (candidates.size > 1) {
                requestBuilder
                    .header("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                    .header("X-Requested-With", "com.JMComic3.app")
                    .header("Referer", "https://${JmApiClient.productionDomains.first()}")
                    .header("Accept-Language", "zh-CN,zh;q=0.9,en-US;q=0.8,en;q=0.7")
            }
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (response.isSuccessful) {
                    JmImageHosts.recordSuccess(candidate)
                    return response.body?.bytes() ?: throw java.io.IOException("图片响应为空")
                }
                if (response.code >= 500 || response.code == 429) {
                    throw java.io.IOException("图片服务器繁忙：HTTP ${response.code}")
                }
                throw IllegalStateException("图片请求失败：HTTP ${response.code}")
            }
        } catch (error: java.io.IOException) {
            JmImageHosts.recordFailure(candidate)
            retriableError = error
            lastError = error
        } catch (error: Exception) {
            JmImageHosts.recordFailure(candidate)
            lastError = error
        }
    }
    throw retriableError ?: lastError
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
                fetchImageBytes(client, data.url)
            }
            val imageName = JmDescramble.fileStem(data.url)
            val episodeId = data.photoId?.let(::parseJmId) ?: 0L
            val slices = if (data.needsDescramble()) {
                JmDescramble.segmentationNum(episodeId, data.effectiveScrambleId(), imageName)
            } else {
                0
            }
            val plan = bitmapPlan(bytes, targetWidth()) ?: error("图片格式无法解码")
            val sized = if (slices > 1) {
                decodeDescrambledRegions(bytes, slices, plan) ?: error("图片格式无法解码")
            } else {
                decodeReaderBitmap(bytes, plan.sampleSize) ?: error("图片格式无法解码")
            }
            ReaderImageMetrics.record(data.url, sized.width, sized.height)
            output = if (data.removeWatermark && data.photoId != null) {
                runCatching { WatermarkCleaner.removeBottomLeftWatermark(context, sized) }.getOrDefault(sized)
            } else {
                sized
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
            "jmdec3",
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
            effectiveScrambleId() > 0L &&
            !JmDescramble.isGif(url)
    }

    private fun AuraImageRequest.effectiveScrambleId(): Long =
        scrambleId?.takeIf { it > 0L } ?: JmDescramble.DEFAULT_SCRAMBLE_ID

    private fun targetWidth(): Int {
        val screenWidth = context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val readerWidth = (screenWidth * 1.25f).toInt().coerceIn(720, 1600)
        return when {
            data.photoId != null -> readerWidth
            requestedWidth > 0 -> requestedWidth.coerceAtMost(readerWidth)
            else -> readerWidth
        }
    }

    private data class BitmapPlan(
        val sampleSize: Int,
        val sampledWidth: Int,
        val sampledHeight: Int,
    )

    private fun bitmapPlan(bytes: ByteArray, targetWidth: Int): BitmapPlan? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }
        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= targetWidth) {
            sampleSize *= 2
        }
        return BitmapPlan(
            sampleSize = sampleSize,
            sampledWidth = (bounds.outWidth / sampleSize).coerceAtLeast(1),
            sampledHeight = (bounds.outHeight / sampleSize).coerceAtLeast(1),
        )
    }

    private fun decodeReaderBitmap(bytes: ByteArray, sampleSize: Int): Bitmap? {
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
    }

    /**
     * Decodes each scrambled strip straight into the final size, so peak memory is one strip
     * plus the output instead of the whole full-resolution page. Strip boundaries are computed
     * in full-resolution coordinates, then each strip is scaled into its exact target rect.
     */
    private fun decodeDescrambledRegions(bytes: ByteArray, slices: Int, plan: BitmapPlan): Bitmap? {
        val decoder = android.graphics.BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
            ?: return null
        try {
            val fullWidth = decoder.width
            val fullHeight = decoder.height
            if (fullWidth <= 0 || fullHeight <= 0) return null
            val output = Bitmap.createBitmap(plan.sampledWidth, plan.sampledHeight, Bitmap.Config.RGB_565)
            val canvas = Canvas(output)
            val heightScale = plan.sampledHeight.toFloat() / fullHeight.toFloat()
            val widthScale = plan.sampledWidth.toFloat() / fullWidth.toFloat()
            val remainder = fullHeight % slices
            for (index in 0 until slices) {
                var segmentHeight = fullHeight / slices
                val sourceY = fullHeight - segmentHeight * (index + 1) - remainder
                var outputY = segmentHeight * index
                if (index == 0) {
                    segmentHeight += remainder
                } else {
                    outputY += remainder
                }
                if (segmentHeight <= 0) continue
                val stripOptions = BitmapFactory.Options().apply {
                    inSampleSize = plan.sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val strip = decoder.decodeRegion(Rect(0, sourceY, fullWidth, sourceY + segmentHeight), stripOptions)
                    ?: continue
                val top = Math.round(outputY * heightScale)
                val bottom = Math.round((outputY + segmentHeight) * heightScale)
                val right = Math.round(fullWidth * widthScale)
                canvas.drawBitmap(strip, null, Rect(0, top, right, bottom), null)
                strip.recycle()
            }
            return output
        } finally {
            decoder.recycle()
        }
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

private fun parseJmId(value: String): Long {
    value.toLongOrNull()?.let { return it }
    return Regex("(\\d+)$").find(value)?.value?.toLongOrNull() ?: 0L
}


const val JM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36"
