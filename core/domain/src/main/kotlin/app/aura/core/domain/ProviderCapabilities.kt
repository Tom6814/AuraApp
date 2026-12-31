package app.aura.core.domain

data class ProviderCapabilities(
    val community: Boolean,
    val polls: Boolean,
    val novels: Boolean,
    val comments: Boolean,
    val favoriteFolders: Boolean,
    val serverDownloads: Boolean,
    val sync: Boolean,
) {
    companion object {
        val Aura = ProviderCapabilities(
            community = true,
            polls = true,
            novels = true,
            comments = true,
            favoriteFolders = true,
            serverDownloads = true,
            sync = true,
        )

        val Local = ProviderCapabilities(
            community = false,
            polls = false,
            novels = true,
            comments = true,
            favoriteFolders = true,
            serverDownloads = false,
            sync = false,
        )
    }
}
