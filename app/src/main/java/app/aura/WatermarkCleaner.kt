package app.aura

import android.content.Context
import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.roundToInt

object WatermarkPluginMetrics {
    private val processedCount = AtomicLong(0)
    private val skippedCount = AtomicLong(0)

    @Volatile
    var lastDetectionScore: Double? = null
        private set

    @Volatile
    var lastEventAtEpochMillis: Long? = null
        private set

    fun recordProcessed(score: Double) {
        processedCount.incrementAndGet()
        record(score)
    }

    fun recordSkipped(score: Double) {
        skippedCount.incrementAndGet()
        record(score)
    }

    fun snapshot(): Triple<Long, Long, Double?> {
        return Triple(processedCount.get(), skippedCount.get(), lastDetectionScore)
    }

    private fun record(score: Double) {
        lastDetectionScore = score
        lastEventAtEpochMillis = System.currentTimeMillis()
    }
}

object WatermarkCleaner {
    private const val TEMPLATE_WIDTH = 230
    private const val TEMPLATE_HEIGHT = 70
    private const val DETECTION_THRESHOLD = 0.30

    @Volatile
    private var cachedTemplate: WatermarkTemplate? = null

    fun removeBottomLeftWatermark(context: Context, source: Bitmap): Bitmap {
        val template = template(context) ?: return source
        if (source.width < template.width || source.height < template.height) {
            return source
        }
        val output = if (source.isMutable) {
            source
        } else {
            source.copy(source.config ?: Bitmap.Config.ARGB_8888, true)
        } ?: return source

        val roiWidth = template.width
        val roiHeight = template.height
        val roi = IntArray(roiWidth * roiHeight)
        output.getPixels(roi, 0, roiWidth, 0, output.height - roiHeight, roiWidth, roiHeight)
        val detectionScore = watermarkCorrelation(roi, template)
        if (detectionScore < DETECTION_THRESHOLD) {
            WatermarkPluginMetrics.recordSkipped(detectionScore)
            return source
        }
        for (index in roi.indices) {
            val alpha = template.alpha[index].coerceIn(0f, 1f)
            if (alpha <= 0f) {
                continue
            }
            val denominator = max(1f - alpha, 1e-5f)
            val watermarkColor = template.color[index].coerceIn(0f, 255f)
            val pixel = roi[index]
            val a = pixel ushr 24
            val r = inverseChannel((pixel shr 16) and 0xff, alpha, watermarkColor, denominator)
            val g = inverseChannel((pixel shr 8) and 0xff, alpha, watermarkColor, denominator)
            val b = inverseChannel(pixel and 0xff, alpha, watermarkColor, denominator)
            roi[index] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        output.setPixels(roi, 0, roiWidth, 0, output.height - roiHeight, roiWidth, roiHeight)
        WatermarkPluginMetrics.recordProcessed(detectionScore)
        return output
    }

    private fun watermarkCorrelation(roi: IntArray, template: WatermarkTemplate): Double {
        val width = template.width
        val height = template.height
        val gray = FloatArray(width * height)
        for (index in roi.indices) {
            val pixel = roi[index]
            gray[index] = (((pixel shr 16) and 0xff) + ((pixel shr 8) and 0xff) + (pixel and 0xff)) / 3f
        }
        val background = FloatArray(width * height)
        val window = FloatArray(15 * 15)
        for (y in 0 until height) {
            for (x in 0 until width) {
                var count = 0
                for (dy in -7..7) {
                    val yy = (y + dy).coerceIn(0, height - 1)
                    for (dx in -7..7) {
                        val xx = (x + dx).coerceIn(0, width - 1)
                        window[count] = gray[yy * width + xx]
                        count++
                    }
                }
                window.sort(0, count)
                background[y * width + x] = window[count / 2]
            }
        }

        var count = 0
        var sumR = 0.0
        var sumE = 0.0
        for (index in gray.indices) {
            val alpha = template.alpha[index]
            if (alpha > 0.03f) {
                val residual = gray[index] - background[index]
                val expected = alpha * (template.color[index] - background[index])
                sumR += residual
                sumE += expected
                count++
            }
        }
        if (count < 20) {
            return 0.0
        }
        val meanR = sumR / count
        val meanE = sumE / count
        var numerator = 0.0
        var normR = 0.0
        var normE = 0.0
        for (index in gray.indices) {
            val alpha = template.alpha[index]
            if (alpha > 0.03f) {
                val residual = gray[index] - background[index]
                val expected = alpha * (template.color[index] - background[index])
                val centeredR = residual - meanR
                val centeredE = expected - meanE
                numerator += centeredR * centeredE
                normR += centeredR * centeredR
                normE += centeredE * centeredE
            }
        }
        if (normR <= 1e-12 || normE <= 1e-12) {
            return 0.0
        }
        return numerator / kotlin.math.sqrt(normR * normE)
    }

    private fun inverseChannel(observed: Int, alpha: Float, color: Float, denominator: Float): Int {
        return ((observed - alpha * color) / denominator)
            .coerceIn(0f, 255f)
            .roundToInt()
    }

    private fun template(context: Context): WatermarkTemplate? {
        cachedTemplate?.let { return it }
        synchronized(this) {
            cachedTemplate?.let { return it }
            val loaded = runCatching { loadTemplate(context) }.getOrNull()
            cachedTemplate = loaded
            return loaded
        }
    }

    private fun loadTemplate(context: Context): WatermarkTemplate {
        val entries = mutableMapOf<String, ByteArray>()
        context.assets.open("watermark.npz").use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries[entry.name] = zip.readBytes()
                    zip.closeEntry()
                }
            }
        }
        val alpha = parseNpyFloats(entries.getValue("alpha.npy"))
        val color = parseNpyFloats(entries.getValue("color.npy"))
        require(alpha.second == listOf(TEMPLATE_HEIGHT, TEMPLATE_WIDTH)) { "unexpected alpha shape" }
        require(color.second == listOf(TEMPLATE_HEIGHT, TEMPLATE_WIDTH)) { "unexpected color shape" }
        return WatermarkTemplate(
            width = TEMPLATE_WIDTH,
            height = TEMPLATE_HEIGHT,
            alpha = alpha.first,
            color = color.first,
        )
    }

    private fun parseNpyFloats(bytes: ByteArray): Pair<FloatArray, List<Int>> {
        require(bytes.size >= 10 && bytes.copyOfRange(0, 6).contentEquals(byteArrayOf(-109, 78, 85, 77, 80, 89))) {
            "invalid npy magic"
        }
        val major = bytes[6].toInt()
        val headerLength: Int
        val headerStart: Int
        when (major) {
            1 -> {
                headerLength = (bytes[8].toInt() and 0xff) or ((bytes[9].toInt() and 0xff) shl 8)
                headerStart = 10
            }
            2, 3 -> {
                headerLength = ByteBuffer.wrap(bytes, 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
                headerStart = 12
            }
            else -> error("unsupported npy version")
        }
        val headerEnd = headerStart + headerLength
        val header = String(bytes, headerStart, headerLength, Charsets.US_ASCII)
        require(header.contains("'descr': '<f4'")) { "expected little-endian f32" }
        require(!header.contains("'fortran_order': True")) { "fortran order unsupported" }
        val shapeText = Regex("'shape'\\s*:\\s*\\((.*?)\\)").find(header)?.groupValues?.get(1)
            ?: error("missing npy shape")
        val shape = shapeText.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { it.toInt() }
        val count = shape.fold(1) { acc, dimension -> acc * dimension }
        val buffer = ByteBuffer.wrap(bytes, headerEnd, count * 4).order(ByteOrder.LITTLE_ENDIAN)
        val values = FloatArray(count)
        repeat(count) { values[it] = buffer.float }
        return values to shape
    }

    private data class WatermarkTemplate(
        val width: Int,
        val height: Int,
        val alpha: FloatArray,
        val color: FloatArray,
    )
}
