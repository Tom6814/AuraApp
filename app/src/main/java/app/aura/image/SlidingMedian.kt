package app.aura.image

/**
 * Median of the 15x15 square around every value, with edges repeated outwards.
 * Moving a histogram one column at a time replaces sorting 225 values per pixel.
 * [values] must lie in `0..maxValue`.
 */
internal fun slidingMedian(values: IntArray, width: Int, height: Int, maxValue: Int): IntArray {
    val result = IntArray(values.size)
    val histogram = IntArray(maxValue + 1)
    val target = WINDOW * WINDOW / 2
    for (y in 0 until height) {
        histogram.fill(0)
        for (dy in -RADIUS..RADIUS) {
            val row = (y + dy).coerceIn(0, height - 1) * width
            for (dx in -RADIUS..RADIUS) histogram[values[row + dx.coerceIn(0, width - 1)]]++
        }
        var median = 0
        // How many values in the window are smaller than `median`.
        var below = 0
        for (x in 0 until width) {
            if (x > 0) {
                val leaving = (x - 1 - RADIUS).coerceIn(0, width - 1)
                val entering = (x + RADIUS).coerceIn(0, width - 1)
                for (dy in -RADIUS..RADIUS) {
                    val row = (y + dy).coerceIn(0, height - 1) * width
                    val old = values[row + leaving]
                    val new = values[row + entering]
                    histogram[old]--
                    histogram[new]++
                    if (old < median) below--
                    if (new < median) below++
                }
            }
            while (below > target) below -= histogram[--median]
            while (below + histogram[median] <= target) below += histogram[median++]
            result[y * width + x] = median
        }
    }
    return result
}

private const val RADIUS = 7
private const val WINDOW = 2 * RADIUS + 1
