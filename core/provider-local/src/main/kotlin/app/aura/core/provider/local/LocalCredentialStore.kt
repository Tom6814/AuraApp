package app.aura.core.provider.local

import app.aura.core.domain.ContentSource

interface LocalCredentialStore {
    suspend fun token(source: ContentSource): String?
    suspend fun username(source: ContentSource): String?
    suspend fun saveSession(source: ContentSource, username: String, token: String)
    suspend fun clear(source: ContentSource)
}

class InMemoryLocalCredentialStore : LocalCredentialStore {
    private val sessions = mutableMapOf<ContentSource, Pair<String, String>>()

    override suspend fun token(source: ContentSource): String? = sessions[source]?.second

    override suspend fun username(source: ContentSource): String? = sessions[source]?.first

    override suspend fun saveSession(source: ContentSource, username: String, token: String) {
        sessions[source] = username to token
    }

    override suspend fun clear(source: ContentSource) {
        sessions.remove(source)
    }
}
