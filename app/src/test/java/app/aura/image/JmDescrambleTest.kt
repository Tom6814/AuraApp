package app.aura.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JmDescrambleTest {
    @Test
    fun segmentationRulesMatchUpstream() {
        assertEquals(0, JmDescramble.segmentationNum(100, 220_980, "00001"))
        assertEquals(10, JmDescramble.segmentationNum(268_849, 220_980, "00001"))
        assertEquals(18, JmDescramble.segmentationNum(421_925, 220_980, "00001"))
        assertEquals(14, JmDescramble.segmentationNum(421_926, 220_980, "00001"))
        assertEquals(10, JmDescramble.segmentationNum(450_000, 220_980, "00001"))
    }

    @Test
    fun fileNamesIgnoreQueryAndFragment() {
        val url = "https://cdn.example.com/media/photos/450000/00001.webp?v=1700000000"
        assertEquals("00001", JmDescramble.fileStem(url))
        assertEquals("00001", JmDescramble.fileStem("$url#frag"))
    }

    @Test
    fun gifDetectionIgnoresCaseAndQuery() {
        assertTrue(JmDescramble.isGif("https://x/00002.GIF?v=123"))
        assertFalse(JmDescramble.isGif("https://x/00001.webp?v=123"))
    }
}
