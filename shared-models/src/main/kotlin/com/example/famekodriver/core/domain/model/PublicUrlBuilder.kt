package com.example.famekodriver.core.domain.model

object PublicUrlBuilder {
    fun buildTrackingUrl(baseUrlInput: String, rawToken: String): String {
        val cleanToken = rawToken.trim().trimStart('/')
        var cleanBase = baseUrlInput.trim()

        while (cleanBase.endsWith("/")) {
            cleanBase = cleanBase.dropLast(1)
        }

        if (cleanBase.isBlank()) {
            cleanBase = "https://fameko-android-production-5c4801df.up.railway.app"
        } else if (!cleanBase.startsWith("http://") && !cleanBase.startsWith("https://")) {
            cleanBase = "https://$cleanBase"
        }

        return "$cleanBase/track/$cleanToken"
    }
}
