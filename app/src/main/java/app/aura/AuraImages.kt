package app.aura

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.Fetcher
import coil.request.Options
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
)

fun auraImageLoader(context: Context): ImageLoader {
    val client = OkHttpClient.Builder().build()
    return ImageLoader.Builder(context)
        .components {
            add(JmDescrambleFetcher.Factory(client))
        }
        .build()
}

private class JmDescrambleFetcher(
    private val data: AuraImageRequest,
    private val context: Context,
    private val client: OkHttpClient,
) : Fetcher {
    override suspend fun fetch(): DrawableResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(data.url)
            .header("User-Agent", JM_USER_AGENT)
            .build()
        val bytes = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("图片请求失败：HTTP ${response.code}")
            }
            response.body?.bytes() ?: error("图片响应为空")
        }
        val decoded = decodeReaderBitmap(bytes)
            ?: error("图片格式无法解码")
        val rearranged = if (data.needsDescramble()) {
            val imageName = data.url.substringAfterLast('/').substringBeforeLast('.')
            val episodeId = data.photoId?.toLongOrNull() ?: 0L
            val slices = segmentationNum(episodeId, data.scrambleId ?: 0L, imageName)
            if (slices > 1) descrambleBitmap(decoded, slices) else decoded
        } else {
            decoded
        }
        val output = if (data.removeWatermark && data.photoId != null) {
            WatermarkCleaner.removeBottomLeftWatermark(context, rearranged)
        } else {
            rearranged
        }
        DrawableResult(
            drawable = BitmapDrawable(context.resources, output),
            isSampled = false,
            dataSource = DataSource.NETWORK,
        )
    }

    private fun AuraImageRequest.needsDescramble(): Boolean {
        return photoId != null &&
            (scrambleId ?: 0L) > 0L &&
            !url.substringAfterLast('/').endsWith(".gif", ignoreCase = true)
    }

    private fun decodeReaderBitmap(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }
        val screenWidth = context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val targetWidth = (screenWidth * 1.25f).toInt().coerceIn(720, 1600)
        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= targetWidth) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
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
            return JmDescrambleFetcher(data, options.context, client)
        }
    }
}

private fun descrambleBitmap(source: Bitmap, slices: Int): Bitmap {
    val width = source.width
    val height = source.height
    val pixels = IntArray(width * height)
    source.getPixels(pixels, 0, width, 0, 0, width, height)
    val output = IntArray(width * height)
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
        System.arraycopy(
            pixels,
            startY * width,
            output,
            outputY * width,
            segmentHeight * width,
        )
        outputY += segmentHeight
    }
    return Bitmap.createBitmap(output, width, height, source.config ?: Bitmap.Config.ARGB_8888)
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

private const val JM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36"
