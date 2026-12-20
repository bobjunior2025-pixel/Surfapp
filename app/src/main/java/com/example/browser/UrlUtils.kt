package com.example.browser

import android.net.Uri
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object UrlUtils {

    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")
    private val domainRegex = Regex(
        "^(localhost|([a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,}|\\d{1,3}(\\.\\d{1,3}){3})(:\\d{1,5})?(/.*)?$"
    )

    fun resolveInput(rawInput: String, searchEngine: SearchEngine): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("about:", ignoreCase = true)) return trimmed
        if (schemeRegex.matches(trimmed)) return trimmed

        val hasWhitespace = trimmed.any { it.isWhitespace() }
        if (!hasWhitespace && domainRegex.matches(trimmed)) {
            return "https://$trimmed"
        }

        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        return searchEngine.searchUrlTemplate.format(encoded)
    }

    fun extractHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return try {
            val host = Uri.parse(url).host?.lowercase()?.trim() ?: ""
            if (host.startsWith("www.")) host.removePrefix("www.") else host
        } catch (_: Exception) {
            ""
        }
    }

    fun formatAddressLabel(url: String): String {
        if (url.isBlank()) return ""
        if (isOfflineArchive(url)) return "Página off-line"
        val host = extractHost(url)
        return host.ifEmpty { url }
    }

    fun isSecure(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

    fun isOfflineArchive(url: String): Boolean =
        url.startsWith("file://", ignoreCase = true) &&
            url.contains("/offline_pages/") &&
            (url.endsWith(".mht", ignoreCase = true) || url.endsWith(".mhtml", ignoreCase = true))

    fun isExternalScheme(url: String): Boolean {
        val lower = url.lowercase()
        return !lower.startsWith("http://") &&
            !lower.startsWith("https://") &&
            !lower.startsWith("about:") &&
            !lower.startsWith("data:") &&
            !lower.startsWith("blob:")
    }
}
