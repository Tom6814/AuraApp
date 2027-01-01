package app.aura

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import app.aura.host.syncHistoryLater
import kotlinx.coroutines.launch
import app.aura.data.json
import com.facebook.react.ReactActivity
import com.facebook.react.defaults.DefaultReactActivityDelegate

class MainActivity : ReactActivity() {
    var captureVolumeKeys = false

    override fun getMainComponentName() = "AuraApp"

    override fun createReactActivityDelegate() = DefaultReactActivityDelegate(this, mainComponentName, true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        handleOAuthIntent(intent)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: android.content.Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "auraapp" || uri.host != "oauth") return
        intent.data = null
        kotlinx.coroutines.MainScope().launch {
            try {
                val user = aura.finishOAuth(uri)
                aura.events.emit("session.oauth", json("ok" to true, "user" to user))
                aura.events.emit("session.changed", json("user" to user))
                aura.syncHistoryLater()
            } catch (error: Exception) {
                aura.events.emit("session.oauth", json("ok" to false, "error" to (error.message ?: "授权登录失败")))
            }
        }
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
