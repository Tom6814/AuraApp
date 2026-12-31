package app.aura.core.provider.local.jm

import java.security.MessageDigest
import app.aura.core.provider.local.CompatBase64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

internal object JmCrypto {
    const val APP_SECRET = "185Hcomic3PAPP7R"
    const val APP_CONTENT_SECRET = "18comicAPPContent"
    const val API_DOMAIN_SERVER_SECRET = "diosfjckwpqpdfjkvnqQjsik"
    const val DEFAULT_APP_VERSION = "2.1.17"

    @Volatile
    private var appVersion = DEFAULT_APP_VERSION

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    fun token(epochSeconds: Long, secret: String = APP_SECRET): String = md5Hex(epochSeconds.toString() + secret)

    fun tokenParam(epochSeconds: Long): String = "$epochSeconds,$appVersion"

    fun updateAppVersion(candidate: String?) {
        val version = candidate?.trim().orEmpty()
        if (version.isNotBlank() && compareVersions(version, appVersion) > 0) {
            appVersion = version
        }
    }

    private fun compareVersions(left: String, right: String): Int {
        val a = left.split('.').map { it.toIntOrNull() ?: 0 }
        val b = right.split('.').map { it.toIntOrNull() ?: 0 }
        for (index in 0 until maxOf(a.size, b.size)) {
            val diff = (a.getOrElse(index) { 0 }) - (b.getOrElse(index) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    fun decryptData(encoded: String, epochSeconds: Long): ByteArray =
        decryptWithSeed(encoded, epochSeconds.toString() + APP_SECRET)

    fun decryptDomainServerData(encoded: String): ByteArray =
        decryptWithSeed(encoded, API_DOMAIN_SERVER_SECRET)

    private fun decryptWithSeed(encoded: String, seed: String): ByteArray {
        val encrypted = CompatBase64.decode(encoded)
        val key = md5Hex(seed).toByteArray(Charsets.US_ASCII)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(encrypted)
    }
}
