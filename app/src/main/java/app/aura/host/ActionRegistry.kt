package app.aura.host

import app.aura.data.array
import app.aura.data.json
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

/** How much an action can change, which decides who may call it without asking. */
enum class Effect {
    /** Only reads. */
    Read,

    /** Changes something the user can easily change back. AI may do this. */
    Write,

    /** Touches accounts, posts in public, deletes, or costs money. Needs the user. */
    Sensitive,
}

data class ActionSpec(
    val name: String,
    val description: String,
    val effect: Effect,
    /** Parameter name to a short description; a trailing `?` on the name marks it optional. */
    val params: Map<String, String>,
)

class ActionException(val code: String, message: String) : Exception(message)

typealias ActionHandler = suspend (JSONObject) -> Any?

/** Every native ability is registered here once; the UI, plugins and AI all call the same entry. */
class ActionRegistry {
    private class Action(val spec: ActionSpec, val handler: ActionHandler)

    private val actions = ConcurrentHashMap<String, Action>()

    fun register(
        name: String,
        description: String,
        effect: Effect = Effect.Read,
        vararg params: Pair<String, String>,
        handler: ActionHandler,
    ) {
        val action = Action(ActionSpec(name, description, effect, params.toMap()), handler)
        check(actions.putIfAbsent(name, action) == null) { "动作 $name 重复登记" }
    }

    /** Returns the result wrapped as `{"value": …}` so that null and plain values survive JSON. */
    suspend fun invoke(name: String, args: JSONObject): JSONObject {
        val action = actions[name] ?: throw ActionException("unknown_action", "没有名为 $name 的动作")
        action.spec.params.keys.filterNot { it.endsWith("?") }.firstOrNull { args.isNull(it) }?.let {
            throw ActionException("missing_argument", "$name 缺少参数 $it")
        }
        val result = action.handler(args)
        return json("value" to if (result == Unit) null else result)
    }

    operator fun contains(name: String) = actions.containsKey(name)

    fun describe(): JSONArray = array(actions.values.map { it.spec }.sortedBy { it.name }) { spec ->
        json(
            "name" to spec.name,
            "description" to spec.description,
            "effect" to spec.effect.name.lowercase(),
            "params" to JSONObject(spec.params),
        )
    }
}
