package app.aura.core.provider.local

/**
 * minSdk 24 兼容的 Base64 实现：
 * java.util.Base64 需要 API 26+，低版本设备上直接 NoClassDefFoundError。
 * 标准 RFC 4648 字母表，带 padding。
 */
internal object CompatBase64 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DECODE_TABLE = IntArray(128) { -1 }.also { table ->
        ALPHABET.forEachIndexed { index, ch -> table[ch.code] = index }
    }

    fun encode(input: ByteArray): String {
        val out = StringBuilder((input.size + 2) / 3 * 4)
        var index = 0
        while (index + 3 <= input.size) {
            val bits = (input[index].toInt() and 0xFF shl 16) or
                (input[index + 1].toInt() and 0xFF shl 8) or
                (input[index + 2].toInt() and 0xFF)
            out.append(ALPHABET[bits shr 18])
            out.append(ALPHABET[bits shr 12 and 0x3F])
            out.append(ALPHABET[bits shr 6 and 0x3F])
            out.append(ALPHABET[bits and 0x3F])
            index += 3
        }
        val remaining = input.size - index
        if (remaining == 1) {
            val bits = input[index].toInt() and 0xFF shl 16
            out.append(ALPHABET[bits shr 18])
            out.append(ALPHABET[bits shr 12 and 0x3F])
            out.append("==")
        } else if (remaining == 2) {
            val bits = (input[index].toInt() and 0xFF shl 16) or
                (input[index + 1].toInt() and 0xFF shl 8)
            out.append(ALPHABET[bits shr 18])
            out.append(ALPHABET[bits shr 12 and 0x3F])
            out.append(ALPHABET[bits shr 6 and 0x3F])
            out.append('=')
        }
        return out.toString()
    }

    fun decode(input: String): ByteArray {
        val clean = input.filter { it.code < 128 && (DECODE_TABLE[it.code] >= 0 || it == '=') }
        val out = ArrayList<Byte>(clean.length * 3 / 4)
        var buffer = 0
        var bitsCollected = 0
        for (ch in clean) {
            if (ch == '=') break
            buffer = (buffer shl 6) or DECODE_TABLE[ch.code]
            bitsCollected += 6
            if (bitsCollected >= 8) {
                bitsCollected -= 8
                out.add(((buffer shr bitsCollected) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }
}
