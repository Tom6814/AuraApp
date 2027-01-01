package app.aura.reader

import android.content.Context
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import app.aura.data.objects
import app.aura.data.text
import app.aura.image.AuraImageRequest
import app.aura.image.auraImageLoader
import org.json.JSONObject

class ReaderView(context: Context) : FrameLayout(context) {
    var onTap: (x: Float, y: Float) -> Unit = { _, _ -> }
    var onPage: (Int) -> Unit = {}

    private var document by mutableStateOf<ReaderDocument?>(null)
    private var jump by mutableStateOf<ReaderJump?>(null)
    private var surfaceColor by mutableStateOf(androidx.compose.ui.graphics.Color(0xFF151110))

    init {
        val imageLoader = auraImageLoader(context)
        val canvas = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                document?.let {
                    ReaderCanvas(
                        document = it,
                        jump = jump,
                        imageLoader = imageLoader,
                        onTap = { x, y -> onTap(x, y) },
                        onPage = { page -> onPage(page) },
                        background = surfaceColor,
                    )
                }
            }
        }
        addView(canvas, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setReaderBackground(color: Int) {
        surfaceColor = androidx.compose.ui.graphics.Color(color)
    }

    fun setDocument(json: String?) {
        document = json?.let(::parse)
    }

    fun setJump(json: String?) {
        jump = json?.let(::JSONObject)?.let { ReaderJump(it.getInt("page"), it.getInt("nonce")) }
    }

    // React Native lays this view out once; children that change later need their own pass.
    override fun requestLayout() {
        super.requestLayout()
        post {
            measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
            )
            layout(left, top, right, bottom)
        }
    }

    private fun parse(json: String): ReaderDocument {
        val root = JSONObject(json)
        val removeWatermark = root.optBoolean("removeWatermark")
        return ReaderDocument(
            key = root.getString("key"),
            initialPage = root.optInt("initialPage"),
            mode = root.optString("mode", "webtoon"),
            prefetch = root.optInt("preloadPages", 3),
            pages = root.objects("pages").map { page ->
                AuraImageRequest(
                    url = page.getString("imageUrl"),
                    photoId = page.text("photoId"),
                    scrambleId = if (page.isNull("scrambleId")) null else page.getLong("scrambleId"),
                    removeWatermark = removeWatermark,
                    localPath = page.text("localPath"),
                )
            },
        )
    }
}
