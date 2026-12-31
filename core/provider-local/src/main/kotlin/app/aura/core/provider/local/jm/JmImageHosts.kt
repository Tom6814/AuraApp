package app.aura.core.provider.local.jm

/** JM image CDN candidates, with `/setting`'s img_host moved to the front when available. */
object JmImageHosts {
    private val failureCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private val defaultDomains = listOf(
        "cdn-msp.jmdanjonproxy.vip",
        "cdn-msp2.jmdanjonproxy.vip",
        "cdn-msp3.jmdanjonproxy.vip",
        "cdn-msp.jmdanjonproxy.xyz",
        "cdn-msp12.jmdanjonproxy.xyz",
        "cdn-msp.jmapiproxy3.cc",
        "cdn-msp2.jmapiproxy3.cc",
        "cdn-msp3.jmapiproxy3.cc",
        "cdn-msp.jmapiproxy1.cc",
        "cdn-msp2.jmapiproxy1.cc",
        "cdn-msp.jmapiproxy2.cc",
    )

    @Volatile
    private var preferredDomain: String? = null

    fun domains(): List<String> {
        val preferred = preferredDomain
        return if (preferred == null) defaultDomains else listOf(preferred) + defaultDomains.filter { it != preferred }
    }

    fun first(): String = domains().first()

    fun prefer(urlOrHost: String?) {
        val host = normalizeHost(urlOrHost) ?: return
        preferredDomain = host
    }

    fun recordSuccess(url: String) {
        hostOf(url)?.let { failureCounts.remove(it) }
    }

    fun recordFailure(url: String) {
        hostOf(url)?.let { host -> failureCounts.merge(host, 1, Int::plus) }
    }

    fun hostOf(url: String): String? = splitUrl(url)?.host

    fun candidateUrls(url: String): List<String> {
        val parts = splitUrl(url) ?: return listOf(url)
        if (!parts.path.startsWith("/media/")) {
            return listOf(url)
        }
        return domains().distinct()
            .sortedBy { host -> failureCounts[host] ?: 0 }
            .map { host -> "https://$host${parts.path}" }
    }

    private fun normalizeHost(urlOrHost: String?): String? {
        var value = urlOrHost?.trim()?.takeIf { it.isNotBlank() } ?: return null
        value = value.substringAfter("://", value)
        value = value.substringBefore('/').trim().lowercase()
        return value.ifBlank { null }
    }

    private fun splitUrl(url: String): UrlParts? {
        val schemeIndex = url.indexOf("://")
        if (schemeIndex <= 0) return null
        val hostStart = schemeIndex + 3
        val pathIndex = url.indexOf('/', hostStart)
        if (pathIndex < 0) return null
        val host = url.substring(hostStart, pathIndex).lowercase()
        if (host.isBlank()) return null
        return UrlParts(host, url.substring(pathIndex))
    }

    private data class UrlParts(val host: String, val path: String)
}
