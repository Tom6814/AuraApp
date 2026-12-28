package app.aura.data

import java.io.File

/** Small JSON documents owned by the UI, plugins and AI, one file per key. */
class StateStore(private val directory: File) {
    @Synchronized
    fun read(key: String): String? = file(key).takeIf(File::exists)?.readText()

    @Synchronized
    fun write(key: String, value: String?) {
        if (value == null) file(key).delete() else file(key).writeAtomically(value)
    }

    @Synchronized
    fun keys(prefix: String): List<String> =
        directory.list().orEmpty().filter { it.endsWith(SUFFIX) }.map { it.removeSuffix(SUFFIX) }
            .filter { it.startsWith(prefix) }.sorted()

    private fun file(key: String): File {
        require(KEY.matches(key)) { "存储键 $key 只能包含字母、数字、点、横线和下划线" }
        return directory.resolve(key + SUFFIX)
    }

    private companion object {
        const val SUFFIX = ".json"
        val KEY = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]{0,119}")
    }
}
