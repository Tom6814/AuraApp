package app.aura.host

import app.aura.aura
import app.aura.specs.NativeAuraHostSpec
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject

/** The only bridge between scripts and native code. New abilities go in the registry, not here. */
class AuraHostModule(context: ReactApplicationContext) : NativeAuraHostSpec(context) {
    private val core = context.aura
    private val window = WindowActions(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val listener = AuraEvents.Listener { name, payload ->
        emitOnAuraEvent(
            Arguments.createMap().apply {
                putString("name", name)
                putString("payload", payload.toString())
            },
        )
    }

    override fun getName() = NAME

    override fun initialize() {
        core.events.add(listener)
    }

    override fun invalidate() {
        core.events.remove(listener)
        scope.cancel()
    }

    override fun describe(): String {
        val specs = core.actions.describe()
        val own = window.actions.describe()
        for (index in 0 until own.length()) specs.put(own.get(index))
        return specs.toString()
    }

    override fun invoke(name: String, args: String, promise: Promise) {
        scope.launch {
            try {
                val registry = if (name in window.actions) window.actions else core.actions
                promise.resolve(registry.invoke(name, JSONObject(args)).toString())
            } catch (error: ActionException) {
                promise.reject(error.code, error.message, error)
            } catch (error: java.io.IOException) {
                promise.reject("network", error.message ?: "网络连接失败", error)
            } catch (error: Exception) {
                promise.reject("failed", error.message ?: error.javaClass.simpleName, error)
            }
        }
    }

    companion object {
        const val NAME = "AuraHost"
    }
}
