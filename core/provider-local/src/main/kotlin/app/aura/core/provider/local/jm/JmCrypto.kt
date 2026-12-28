package app.aura.core.provider.local.jm

import java.security.MessageDigest
import app.aura.core.provider.local.CompatBase64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

internal object JmCrypto {
    const val APP_SECRET = "185Hcomic3PAPP7R"
    const val APP_CONTENT_SECRET = "18comicAPPContent"
    const val APP_VERSION = "2.1.15"

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    fun token(epochSeconds: Long, secret: String = APP_SECRET): String = md5Hex(epochSeconds.toString() + secret)

    fun tokenParam(epochSeconds: Long): String = "$epochSeconds,$APP_VERSION"

    fun decryptData(encoded: String, epochSeconds: Long): ByteArray {
        val encrypted = CompatBase64.decode(encoded)
        val key = md5Hex(epochSeconds.toString() + APP_SECRET).toByteArray(Charsets.US_ASCII)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(encrypted)
    }
}
