package app.aura

import android.os.Bundle
import android.view.KeyEvent
import androidx.core.view.WindowCompat
import app.aura.data.json
import com.facebook.react.ReactActivity
import com.facebook.react.defaults.DefaultReactActivityDelegate

class MainActivity : ReactActivity() {
    var captureVolumeKeys = false

    override fun getMainComponentName() = "AuraApp"

    override fun createReactActivityDelegate() = DefaultReactActivityDelegate(this, mainComponentName, true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(null)
        WindowCompat.setDecorFitsSystemWindows(window, false)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> 1
            KeyEvent.KEYCODE_VOLUME_UP -> -1
            else -> 0
        }
        if (!captureVolumeKeys || direction == 0) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) aura.events.emit("reader.volumeKey", json("direction" to direction))
        return true
    }
}
