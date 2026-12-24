package app.aura.core.provider.local.copy

import java.util.Base64
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

suspend fun CopyApiClient.signIn(username: String, password: String): String {
    val encodedPassword = Base64.getEncoder().encodeToString("$password-1729".toByteArray(Charsets.UTF_8))
    val result = postForm(
        "/login",
        listOf(
            "username" to username,
            "password" to encodedPassword,
            "salt" to "1729",
        ),
    )
    val token = (result["token"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    if (token.isBlank()) {
        throw CopyUpstreamException("拷贝漫画登录成功但未返回 token")
    }
    return token
}
