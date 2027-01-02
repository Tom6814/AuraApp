package app.aura.core.domain

data class DeviceInfo(
    val deviceId: String,
    val name: String,
    val platform: String = "android",
    val appVersion: String,
)

data class AuraUser(
    val username: String,
    val isAdmin: Boolean = false,
)

data class AuraSession(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtEpochMillis: Long,
    val user: AuraUser,
    val deviceId: String,
)

data class ClientManifest(
    val serverVersion: String,
    val apiVersion: Int,
    val minClientVersion: String,
    val sources: List<ContentSource>,
    val telemetryEnabled: Boolean = false,
    val catalogProxyFallback: Boolean = true,
    val imageProxyFallback: Boolean = true,
)

enum class UpstreamLinkState {
    Linked,
    Unlinked,
    Expired,
}

data class UpstreamAccountState(
    val source: ContentSource,
    val state: UpstreamLinkState,
    val maskedUsername: String? = null,
    val accountRequired: Boolean = true,
    val canFavorite: Boolean = false,
    val canComment: Boolean = false,
    val canCheckin: Boolean = false,
    val expiredReason: String? = null,
)

enum class ServerDownloadType {
    ComicZip,
    NovelTxt,
    NovelEpub,
}

enum class ServerDownloadStatus {
    Queued,
    Running,
    Paused,
    Completed,
    Failed,
    Cancelled,
}

data class ServerDownloadTask(
    val id: String,
    val source: ContentSource,
    val type: ServerDownloadType,
    val status: ServerDownloadStatus,
    val progress: Float,
    val title: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val fileSizeBytes: Long? = null,
    val error: String? = null,
)

interface ServerDownloadProvider {
    suspend fun tasks(status: ServerDownloadStatus?, type: ServerDownloadType?, page: Int): PagedResult<ServerDownloadTask>
    suspend fun task(id: String): ServerDownloadTask
    suspend fun delete(id: String)
}

data class HistorySyncItem(
    val clientMutationId: String,
    val source: ContentSource,
    val comicId: String,
    val chapterId: String?,
    val pageIndex: Int,
    val progress: Float,
    val updatedAtEpochMillis: Long,
    val comicTitle: String? = null,
    val chapterTitle: String? = null,
)

data class HistorySyncResult(
    val clientMutationId: String,
    val accepted: Boolean,
    val serverUpdatedAtEpochMillis: Long?,
    val conflict: Boolean,
)

interface AuraSyncProvider {
    suspend fun historySince(epochMillis: Long): List<ReadingHistory>
    suspend fun pushHistory(items: List<HistorySyncItem>): List<HistorySyncResult>
    suspend fun saveReaderSettings(settings: ReaderSettings)
}

/**
 * Official Aura server control plane.
 *
 * This deliberately excludes high-bandwidth catalog and image traffic. Those
 * belong to the shared direct-upstream data plane; server proxies are only a
 * compatibility/fallback path.
 */
interface AuraControlPlane {
    val sync: AuraSyncProvider
    val serverDownloads: ServerDownloadProvider

    suspend fun manifest(): ClientManifest
    suspend fun login(credentials: Credentials, device: DeviceInfo): AuraSession
    suspend fun loginWithOAuthCode(code: String, verifier: String, device: DeviceInfo): AuraSession
    suspend fun upstreamCredentials(): Map<ContentSource, Credentials>
    suspend fun refresh(refreshToken: String): AuraSession
    suspend fun logout()
    suspend fun me(): AuraUser

    suspend fun upstreamAccounts(): List<UpstreamAccountState>
    suspend fun bindUpstreamAccount(source: ContentSource, credentials: Credentials): UpstreamAccountState
    suspend fun deleteUpstreamAccount(source: ContentSource)
}
