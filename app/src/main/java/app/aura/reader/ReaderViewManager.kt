package app.aura.reader

import android.content.Context
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import app.aura.AuraImageRequest
import app.aura.auraImageLoader
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.WritableMap
import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.UIManagerHelper
import com.facebook.react.uimanager.annotations.ReactProp
import com.facebook.react.uimanager.events.Event
import org.json.JSONObject

class ReaderView(context: Context) : FrameLayout(context) {
    private var document by mutableStateOf<ReaderDocument?>(null)
    private var jump by mutableStateOf<ReaderJump?>(null)
    private val imageLoader = auraImageLoader(context.applicationContext)
    private val compose = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            document?.let {
                ReaderCanvas(
                    document = it,
                    jump = jump,
                    imageLoader = imageLoader,
                    onTap = { x, y ->
                        emit("topReaderTap") {
                            putDouble("x", x.toDouble())
                            putDouble("y", y.toDouble())
                        }
                    },
                    onPage = { page -> emit("topReaderPage") { putInt("page", page) } },
                )
            }
        }
    }

    init {
        addView(compose, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setDocument(json: String?) {
        document = json?.let(::parseDocument)
    }

    fun setJump(json: String?) {
        jump = json?.let { JSONObject(it) }?.let { ReaderJump(it.getInt("page"), it.getInt("nonce")) }
    }

    // Yoga lays this view out once; children added by Compose need their own pass.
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

    private fun emit(name: String, fill: WritableMap.() -> Unit) {
        val react = context as? ThemedReactContext ?: return
        val surfaceId = UIManagerHelper.getSurfaceId(this)
        UIManagerHelper.getEventDispatcherForReactTag(react, id)
            ?.dispatchEvent(ReaderEvent(surfaceId, id, name, Arguments.createMap().apply(fill)))
    }

    private fun parseDocument(json: String): ReaderDocument {
        val root = JSONObject(json)
        val pages = root.getJSONArray("pages")
        return ReaderDocument(
            key = root.getString("key"),
            initialPage = root.optInt("initialPage"),
            mode = root.optString("mode", "webtoon"),
            pages = List(pages.length()) { index ->
                val page = pages.getJSONObject(index)
                AuraImageRequest(
                    url = page.getString("imageUrl"),
                    photoId = page.optString("photoId").ifBlank { null },
                    scrambleId = if (page.isNull("scrambleId")) null else page.getLong("scrambleId"),
                    removeWatermark = root.optBoolean("removeWatermark"),
                    localPath = page.optString("localPath").ifBlank { null },
                )
            },
        )
    }
}

private class ReaderEvent(
    surfaceId: Int,
    viewId: Int,
    private val name: String,
    private val payload: WritableMap,
) : Event<ReaderEvent>(surfaceId, viewId) {
    override fun getEventName() = name
    override fun getEventData() = payload
    override fun canCoalesce() = false
}

class ReaderViewManager : SimpleViewManager<ReaderView>() {
    override fun getName() = "AuraReader"

    override fun createViewInstance(context: ThemedReactContext) = ReaderView(context)

    @ReactProp(name = "document")
    fun setDocument(view: ReaderView, value: String?) = view.setDocument(value)

    @ReactProp(name = "jump")
    fun setJump(view: ReaderView, value: String?) = view.setJump(value)

    override fun getExportedCustomDirectEventTypeConstants(): MutableMap<String, Any> = mutableMapOf(
        "topReaderTap" to mapOf("registrationName" to "onReaderTap"),
        "topReaderPage" to mapOf("registrationName" to "onReaderPage"),
    )
}
