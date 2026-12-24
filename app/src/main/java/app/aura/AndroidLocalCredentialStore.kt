package app.aura

import android.content.Context
import android.util.Base64
import app.aura.core.domain.ContentSource
import app.aura.core.domain.AuraSession
import app.aura.core.domain.AuraUser
import app.aura.core.provider.aura.AuraSessionStore
import app.aura.core.provider.local.LocalCredentialStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidLocalCredentialStore(
    context: Context,
) : LocalCredentialStore {
    private val preferences = context.getSharedPreferences("aura_credentials", Context.MODE_PRIVATE)

    override suspend fun token(source: ContentSource): String? {
        val encoded = preferences.getString(tokenKey(source), null) ?: return null
        return runCatching { CredentialCipher.decrypt(encoded) }.getOrNull()
    }

    override suspend fun username(source: ContentSource): String? {
        return preferences.getString(usernameKey(source), null)
    }

    override suspend fun saveSession(source: ContentSource, username: String, token: String) {
        preferences.edit()
            .putString(usernameKey(source), username)
            .putString(tokenKey(source), CredentialCipher.encrypt(token))
            .apply()
    }

    override suspend fun clear(source: ContentSource) {
        preferences.edit()
            .remove(usernameKey(source))
            .remove(tokenKey(source))
            .apply()
    }

    private fun tokenKey(source: ContentSource): String = "token_${source.name.lowercase()}"

    private fun usernameKey(source: ContentSource): String = "username_${source.name.lowercase()}"
}

class AndroidAuraSessionStore(
    context: Context,
) : AuraSessionStore {
    private val preferences = context.getSharedPreferences("aura_server_session", Context.MODE_PRIVATE)

    override suspend fun load(): AuraSession? {
        val access = preferences.getString("access_token", null)
            ?.let { encoded -> runCatching { CredentialCipher.decrypt(encoded) }.getOrNull() }
            ?: return null
        val username = preferences.getString("username", null) ?: return null
        return AuraSession(
            accessToken = access,
            refreshToken = preferences.getString("refresh_token", null)
                ?.let { encoded -> runCatching { CredentialCipher.decrypt(encoded) }.getOrNull() },
            expiresAtEpochMillis = preferences.getLong("expires_at", 0L),
            user = AuraUser(
                username = username,
                isAdmin = preferences.getBoolean("is_admin", false),
            ),
            deviceId = preferences.getString("device_id", null).orEmpty(),
        )
    }

    override suspend fun save(session: AuraSession) {
        preferences.edit()
            .putString("access_token", CredentialCipher.encrypt(session.accessToken))
            .putString("refresh_token", session.refreshToken?.let(CredentialCipher::encrypt))
            .putLong("expires_at", session.expiresAtEpochMillis)
            .putString("username", session.user.username)
            .putBoolean("is_admin", session.user.isAdmin)
            .putString("device_id", session.deviceId)
            .apply()
    }

    override suspend fun clear() {
        preferences.edit().clear().apply()
    }
}

private object CredentialCipher {
    private const val KEY_ALIAS = "aura_upstream_credential_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        require(bytes.size > IV_BYTES) { "invalid encrypted credential" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            key(),
            GCMParameterSpec(TAG_BITS, bytes.copyOfRange(0, IV_BYTES)),
        )
        return String(cipher.doFinal(bytes.copyOfRange(IV_BYTES, bytes.size)), Charsets.UTF_8)
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        generator.init(
            android.security.keystore.KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                    android.security.keystore.KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
