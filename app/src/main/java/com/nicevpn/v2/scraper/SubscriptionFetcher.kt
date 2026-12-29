package com.nicevpn.v2.scraper

import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.TimeUnit

data class FetchedSubscription(
    val url: String,
    val body: String,
    val userAgent: String,
    val profileTitle: String?,
    val success: Boolean,
    val error: String? = null,
)

class SubscriptionFetcher(
    private val client: OkHttpClient = defaultClient(),
) {
    fun fetch(url: String): FetchedSubscription {
        var lastError: String? = null
        for (ua in USER_AGENTS) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .header("Accept", "*/*")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = "HTTP ${response.code}"
                        return@use
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        lastError = "empty body"
                        return@use
                    }
                    return FetchedSubscription(
                        url = url,
                        body = body,
                        userAgent = ua,
                        profileTitle = decodeProfileTitle(response.header("profile-title")),
                        success = true,
                    )
                }
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
            }
        }
        return FetchedSubscription(url, "", USER_AGENTS.last(), null, false, lastError)
    }

    companion object {
        val USER_AGENTS = listOf(
            "ClashMetaForAndroid/2.11.2.Meta",
            "clash.meta",
            "mihomo/1.18.0",
        )

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        fun decodeProfileTitle(header: String?): String? {
            if (header.isNullOrBlank()) return null
            val raw = header.trim()
            val payload = if (raw.startsWith("base64:", ignoreCase = true)) {
                raw.substringAfter(":")
            } else {
                raw
            }
            return try {
                val decoded = Base64.getDecoder().decode(payload + "=".repeat((4 - payload.length % 4) % 4))
                String(decoded, StandardCharsets.UTF_8).ifBlank { raw }
            } catch (_: Exception) {
                raw
            }
        }
    }
}
