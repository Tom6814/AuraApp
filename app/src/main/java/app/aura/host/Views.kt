package app.aura.host

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.ImageView
import app.aura.image.auraImageLoader
import app.aura.image.coverImageRequest
import app.aura.mascot.NativeMascotView
import app.aura.reader.ReaderView
import coil.request.Disposable
import coil.request.ImageRequest
import com.facebook.react.BaseReactPackage
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContext
import com.facebook.react.bridge.WritableMap
import com.facebook.react.module.annotations.ReactModule
import com.facebook.react.module.model.ReactModuleInfo
import com.facebook.react.module.model.ReactModuleInfoProvider
import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.UIManagerHelper
import com.facebook.react.uimanager.ViewManager
import com.facebook.react.uimanager.events.Event
import com.facebook.react.viewmanagers.AuraImageManagerDelegate
import com.facebook.react.viewmanagers.AuraImageManagerInterface
import com.facebook.react.viewmanagers.AuraMascotManagerDelegate
import com.facebook.react.viewmanagers.AuraMascotManagerInterface
import com.facebook.react.viewmanagers.AuraReaderManagerDelegate
import com.facebook.react.viewmanagers.AuraReaderManagerInterface

class AuraPackage : BaseReactPackage() {
    override fun getModule(name: String, reactContext: ReactApplicationContext): NativeModule? =
        if (name == AuraHostModule.NAME) AuraHostModule(reactContext) else null

    override fun getReactModuleInfoProvider() = ReactModuleInfoProvider {
        mapOf(
            AuraHostModule.NAME to ReactModuleInfo(
                AuraHostModule.NAME, AuraHostModule::class.java.name,
                canOverrideExistingModule = false, needsEagerInit = false, isCxxModule = false, isTurboModule = true,
            ),
        )
    }

    override fun createViewManagers(reactContext: ReactApplicationContext): List<ViewManager<*, *>> =
        listOf(ReaderManager(), ImageManager(), MascotManager())
}

private class ViewEvent(surface: Int, view: Int, private val name: String, private val payload: WritableMap) :
    Event<ViewEvent>(surface, view) {
    override fun getEventName() = name
    override fun getEventData() = payload
    override fun canCoalesce() = false
}

private fun android.view.View.dispatch(name: String, fill: WritableMap.() -> Unit) {
    val react = context as? ReactContext ?: return
    UIManagerHelper.getEventDispatcherForReactTag(react, id)
        ?.dispatchEvent(ViewEvent(UIManagerHelper.getSurfaceId(this), id, name, Arguments.createMap().apply(fill)))
}

@ReactModule(name = "AuraReader")
class ReaderManager : SimpleViewManager<ReaderView>(), AuraReaderManagerInterface<ReaderView> {
    private val delegate = AuraReaderManagerDelegate(this)
    override fun getDelegate() = delegate
    override fun getName() = "AuraReader"

    override fun createViewInstance(context: ThemedReactContext) = ReaderView(context).apply {
        onTap = { x, y ->
            dispatch("topReaderTap") {
                putDouble("x", x.toDouble())
                putDouble("y", y.toDouble())
            }
        }
        onPage = { page -> dispatch("topReaderPage") { putInt("page", page) } }
    }

    override fun setDocument(view: ReaderView, value: String?) = view.setDocument(value)
    override fun setJump(view: ReaderView, value: String?) = view.setJump(value)
}

class CoverView(context: Context) : ImageView(context) {
    private var request: Disposable? = null
    private var uri: String? = null
    var onError: (String) -> Unit = {}

    fun show(value: String?) {
        if (value == uri) return
        uri = value
        load()
    }

    fun clear() {
        request?.dispose()
        request = null
        setImageDrawable(null)
    }

    private fun load() {
        clear()
        val address = uri?.ifBlank { null } ?: return
        request = auraImageLoader(context).enqueue(
            ImageRequest.Builder(context)
                .data(coverImageRequest(address))
                .target(this)
                .crossfade(true)
                .listener(onError = { _, result -> onError(result.throwable.message ?: "图片加载失败") })
                .build(),
        )
    }
}

@ReactModule(name = "AuraImage")
class ImageManager : SimpleViewManager<CoverView>(), AuraImageManagerInterface<CoverView> {
    private val delegate = AuraImageManagerDelegate(this)
    override fun getDelegate() = delegate
    override fun getName() = "AuraImage"

    override fun createViewInstance(context: ThemedReactContext) = CoverView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        onError = { message -> dispatch("topImageError") { putString("message", message) } }
    }

    override fun onDropViewInstance(view: CoverView) {
        view.clear()
        super.onDropViewInstance(view)
    }

    override fun setUri(view: CoverView, value: String?) = view.show(value)

    override fun setResizeMode(view: CoverView, value: String?) {
        view.scaleType = if (value == "contain") ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
    }
}

class MascotFrame(context: Context) : FrameLayout(context) {
    private val mascot = NativeMascotView(context)

    init {
        addView(mascot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun speak(level: Float) = if (level <= 0f) mascot.stopSpeak() else mascot.speakLevel(level.coerceAtMost(1f))

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) mascot.poke()
        return false
    }
}

@ReactModule(name = "AuraMascot")
class MascotManager : SimpleViewManager<MascotFrame>(), AuraMascotManagerInterface<MascotFrame> {
    private val delegate = AuraMascotManagerDelegate(this)
    override fun getDelegate() = delegate
    override fun getName() = "AuraMascot"
    override fun createViewInstance(context: ThemedReactContext) = MascotFrame(context)
    override fun setSpeaking(view: MascotFrame, value: Float) = view.speak(value)
}
