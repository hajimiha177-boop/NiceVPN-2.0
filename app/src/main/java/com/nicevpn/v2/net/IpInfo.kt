package com.nicevpn.v2.net

data class IpInfo(
    val ip: String,
    val country: String,
    val city: String,
    val isp: String,
    val countryCode: String = "",
    val source: String = "",
) {
    val flagEmoji: String
        get() = countryCodeToFlag(countryCode)

    val summary: String
        get() = listOf(country, city, isp).filter { it.isNotBlank() }.joinToString(" · ")

    companion object {
        fun countryCodeToFlag(code: String): String {
            val cc = code.trim().uppercase()
            if (cc.length != 2 || cc.any { it !in 'A'..'Z' }) return "🏳️"
            val first = Character.toChars(0x1F1E6 + (cc[0] - 'A'))
            val second = Character.toChars(0x1F1E6 + (cc[1] - 'A'))
            return String(first) + String(second)
        }
    }
}
