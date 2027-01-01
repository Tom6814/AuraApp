package app.aura.core.provider.local.jm

import java.util.concurrent.ConcurrentHashMap

/**
 * Per-host failure counts that decay over time: a transient network failure should not
 * banish the best mirror forever. Every [decayMillis] the penalty halves, so a single
 * failure stops mattering after one decay step.
 */
internal class FailureTracker(
    private val decayMillis: Long = 10 * 60 * 1000L,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    private data class Entry(val count: Int, val lastFailureAt: Long)

    private val entries = ConcurrentHashMap<String, Entry>()

    fun success(key: String) {
        entries.remove(key)
    }

    fun failure(key: String) {
        entries.merge(key, Entry(1, now())) { old, new ->
            Entry(old.count + 1, new.lastFailureAt)
        }
    }

    fun penalty(key: String): Int {
        val entry = entries[key] ?: return 0
        val steps = ((now() - entry.lastFailureAt) / decayMillis).coerceIn(0, 8).toInt()
        return entry.count shr steps
    }
}
