package com.example.pddtranslator

/**
 * Only publish a user-provided, publicly verified HTTPS privacy policy URL.
 * An empty URL intentionally means "not release ready".
 */
object PublicPrivacyPolicy {
    fun isValidUrl(value: String): Boolean {
        val url = value.trim()
        if (!url.startsWith("https://", ignoreCase = true)) return false
        return try {
            val uri = java.net.URI(url)
            uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() &&
                uri.userInfo == null &&
                uri.fragment == null &&
                !uri.host.equals("localhost", ignoreCase = true) &&
                !uri.host.endsWith(".local", ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }
}
