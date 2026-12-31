package app.aura.image

import java.security.MessageDigest

/** Pure JM image-slicing rules mirrored from JMComic-Crawler-Python. */
object JmDescramble {
    const val DEFAULT_SCRAMBLE_ID = 220_980L
    const val SCRAMBLE_268850 = 268_850L
    const val SCRAMBLE_421926 = 421_926L

    fun segmentationNum(episodeId: Long, scrambleId: Long, imageName: String): Int {
        if (episodeId < scrambleId) return 0
        if (episodeId < SCRAMBLE_268850) return 10
        val modulus = if (episodeId < SCRAMBLE_421926) 10 else 8
        val digest = md5Hex("$episodeId$imageName")
        return (digest.last().code % modulus) * 2 + 2
    }

    /** URL query strings do not take part in either the GIF check or the slicing hash. */
    fun fileStem(urlOrName: String): String {
        val clean = urlOrName.substringBefore('?').substringBefore('#')
        val file = clean.substringAfterLast('/')
        val dot = file.lastIndexOf('.')
        return if (dot > 0) file.substring(0, dot) else file
    }

    fun isGif(urlOrName: String): Boolean {
        val clean = urlOrName.substringBefore('?').substringBefore('#')
        val file = clean.substringAfterLast('/')
        val dot = file.lastIndexOf('.')
        return dot >= 0 && file.substring(dot).equals(".gif", ignoreCase = true)
    }

    private fun md5Hex(value: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}
