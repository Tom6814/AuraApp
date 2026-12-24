package app.aura.core.provider.local.bika

import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal object BikaSigning {
    const val API_KEY = "C69BAF41DA5ABD1FFEDC6D2FEA56B"
    private const val SECRET = "~d}\$Q7\$eIni=V)9\\RK/P.RM4;9[7|@/CA}b~OW!3?EV`:<>M7pddUBL5n|0/*Cn"
    private val random = SecureRandom()

    fun nonce(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.hex()
    }

    fun signature(pathWithQuery: String, epochSeconds: Long, nonce: String, method: String): String {
        val raw = (pathWithQuery + epochSeconds + nonce + method + API_KEY).lowercase(Locale.ROOT)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(SECRET.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(raw.toByteArray(Charsets.UTF_8)).hex()
    }

    private fun ByteArray.hex(): String {
        return joinToString(separator = "") { byte -> "%02x".format(byte) }
    }
}
