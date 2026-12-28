package app.aura.image

import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class SlidingMedianTest {
    private fun sorted(values: IntArray, width: Int, height: Int) = IntArray(values.size) { index ->
        val window = IntArray(225)
        var count = 0
        for (dy in -7..7) for (dx in -7..7) {
            window[count++] = values[(index / width + dy).coerceIn(0, height - 1) * width + (index % width + dx).coerceIn(0, width - 1)]
        }
        window.sort()
        window[112]
    }

    @Test
    fun `matches sorting every window`() {
        for ((width, height) in listOf(230 to 70, 5 to 40, 16 to 3)) {
            val noise = IntArray(width * height) { Random(it).nextInt(766) }
            val blocks = IntArray(width * height) { if ((it % width / 6 + it / width / 4) % 2 == 0) 0 else 765 }
            for (values in listOf(noise, blocks)) {
                assertArrayEquals(sorted(values, width, height), slidingMedian(values, width, height, 765))
            }
        }
    }
}
