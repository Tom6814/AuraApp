package app.aura.core.provider.aura

import app.aura.core.domain.AuraSession

interface AuraSessionStore {
    suspend fun load(): AuraSession?
    suspend fun save(session: AuraSession)
    suspend fun clear()
}

class InMemoryAuraSessionStore : AuraSessionStore {
    private var session: AuraSession? = null

    override suspend fun load(): AuraSession? = session

    override suspend fun save(session: AuraSession) {
        this.session = session
    }

    override suspend fun clear() {
        session = null
    }
}
