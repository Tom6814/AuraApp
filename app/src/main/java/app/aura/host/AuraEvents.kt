package app.aura.host

import java.util.concurrent.CopyOnWriteArraySet
import org.json.JSONObject

/** Native events. The bridge listens while the UI is alive; nothing is lost if it is not. */
class AuraEvents {
    fun interface Listener {
        fun onEvent(name: String, payload: JSONObject)
    }

    private val listeners = CopyOnWriteArraySet<Listener>()

    fun add(listener: Listener) = listeners.add(listener)

    fun remove(listener: Listener) = listeners.remove(listener)

    fun emit(name: String, payload: JSONObject = JSONObject()) = listeners.forEach { it.onEvent(name, payload) }

    val hasListeners get() = listeners.isNotEmpty()
}
