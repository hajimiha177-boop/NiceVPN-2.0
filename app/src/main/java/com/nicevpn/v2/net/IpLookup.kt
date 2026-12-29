package com.nicevpn.v2.net

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Proxy
import java.util.concurrent.TimeUnit

object IpLookup {
    val DIRECT_ENDPOINTS = listOf(
        "https://myip.ipip.net/json",
        "https://ipwho.is/?lang=zh-CN",
        "http://ip-api.com/json/?lang=zh-CN",
    )

    fun parse(body: String, source: String = ""): IpInfo? {
        val json = try {
            JSONObject(body)
        } catch (_: Exception) {
            return null
        }
        parseIpip(json, source)?.let { return it }
        parseIpWho(json, source)?.let { return it }
        parseIpApi(json, source)?.let { return it }
        val ip = json.optString("ip").ifBlank { json.optString("query") }
        if (ip.isBlank()) return null
        return IpInfo(
            ip = ip,
            country = json.optString("country"),
            city = json.optString("city"),
            isp = json.optString("isp").ifBlank { json.optString("org") },
            countryCode = json.optString("country_code").ifBlank { json.optString("countryCode") },
            source = source,
        )
    }

    fun fetchDirect(client: OkHttpClient = directClient()): IpInfo? =
        fetchFirst(DIRECT_ENDPOINTS, client)

    fun fetchViaProxy(client: OkHttpClient): IpInfo? =
        fetchFirst(DIRECT_ENDPOINTS, client)

    private fun fetchFirst(urls: List<String>, client: OkHttpClient): IpInfo? {
        for (url in urls) {
            try {
                val request = Request.Builder().url(url).header("User-Agent", "NiceVPN/2.0").build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string().orEmpty()
                    parse(body, url)?.let { return it }
                }
            } catch (_: Exception) {
                // try next endpoint
            }
        }
        return null
    }

    fun directClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .proxy(Proxy.NO_PROXY)
        .build()

    private fun parseIpip(json: JSONObject, source: String): IpInfo? {
        if (json.optString("ret") != "ok") return null
        val data = json.optJSONObject("data") ?: return null
        val ip = data.optString("ip")
        if (ip.isBlank()) return null
        val loc = data.optJSONArray("location")
        val country = loc?.optString(0).orEmpty()
        val city = loc?.optString(2).orEmpty().ifBlank { loc?.optString(1).orEmpty() }
        val isp = loc?.optString(4).orEmpty()
        return IpInfo(ip, country, city, isp, countryCode = guessCode(country), source = source)
    }

    private fun parseIpWho(json: JSONObject, source: String): IpInfo? {
        if (!json.has("success") && !json.has("country_code")) return null
        if (json.has("success") && !json.optBoolean("success", true)) return null
        val ip = json.optString("ip")
        if (ip.isBlank()) return null
        val connection = json.optJSONObject("connection")
        return IpInfo(
            ip = ip,
            country = json.optString("country"),
            city = json.optString("city"),
            isp = connection?.optString("isp").orEmpty().ifBlank { json.optString("isp") },
            countryCode = json.optString("country_code"),
            source = source,
        )
    }

    private fun parseIpApi(json: JSONObject, source: String): IpInfo? {
        if (json.optString("status") != "success" && !json.has("query")) return null
        val ip = json.optString("query").ifBlank { json.optString("ip") }
        if (ip.isBlank()) return null
        return IpInfo(
            ip = ip,
            country = json.optString("country"),
            city = json.optString("city"),
            isp = json.optString("isp").ifBlank { json.optString("org") },
            countryCode = json.optString("countryCode"),
            source = source,
        )
    }

    private fun guessCode(country: String): String = when (country) {
        "中国" -> "CN"
        "美国" -> "US"
        "日本" -> "JP"
        "韩国" -> "KR"
        "新加坡" -> "SG"
        "香港" -> "HK"
        "台湾" -> "TW"
        "英国" -> "GB"
        "德国" -> "DE"
        else -> ""
    }
}
