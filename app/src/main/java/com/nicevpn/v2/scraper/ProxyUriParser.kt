package com.nicevpn.v2.scraper

import com.nicevpn.v2.clash.ProxyNode
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

object ProxyUriParser {
    private val uriRegex = Regex(
        "(?i)(ss|ssr|vmess|vless|trojan|hysteria2|hy2)://[^\\s]+",
    )

    fun parseSubscriptionBody(body: String, source: String = ""): List<ProxyNode> {
        val yamlNodes = ClashYamlParser.parse(body, source)
        if (yamlNodes.isNotEmpty()) return yamlNodes
        val plain = extractUris(body)
        if (plain.isNotEmpty()) return plain.mapNotNull { parseUri(it, source) }
        val decoded = decodeBase64(body) ?: return emptyList()
        val yamlFromB64 = ClashYamlParser.parse(decoded, source)
        if (yamlFromB64.isNotEmpty()) return yamlFromB64
        return extractUris(decoded).mapNotNull { parseUri(it, source) }
    }

    fun extractUris(text: String): List<String> =
        uriRegex.findAll(text).map { it.value.trim().trimEnd(',', ';') }.toList()

    fun parseUri(uri: String, source: String = ""): ProxyNode? {
        val trimmed = uri.trim()
        val scheme = trimmed.substringBefore("://").lowercase()
        return try {
            when (scheme) {
                "ss" -> parseSs(trimmed, source)
                "vmess" -> parseVmess(trimmed, source)
                "vless" -> parseVless(trimmed, source)
                "trojan" -> parseTrojan(trimmed, source)
                "hysteria2", "hy2" -> parseHy2(trimmed, source)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64(text: String): String? {
        val compact = text.replace("\\s".toRegex(), "")
        if (compact.length < 8) return null
        val padded = compact + "=".repeat((4 - compact.length % 4) % 4)
        val decoded = decodeBase64Bytes(padded) ?: return null
        return try {
            String(decoded, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Bytes(text: String): ByteArray? {
        val cleaned = text.replace('-', '+').replace('_', '/')
        return try {
            Base64.getDecoder().decode(cleaned)
        } catch (_: Exception) {
            try {
                Base64.getUrlDecoder().decode(text)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun parseSs(uri: String, source: String): ProxyNode? {
        val noScheme = uri.removePrefix("ss://").removePrefix("SS://")
        val name = fragmentName(noScheme) ?: "ss-node"
        val main = noScheme.substringBefore("#")
        val (userInfo, hostPort) = if (main.contains("@")) {
            val decodedUser = decodeUserInfo(main.substringBefore("@"))
            decodedUser to main.substringAfter("@")
        } else {
            val decoded = decodeBase64(main.substringBefore("?")) ?: return null
            if (!decoded.contains("@")) return null
            decoded.substringBeforeLast("@") to decoded.substringAfterLast("@")
        }
        val method = userInfo.substringBefore(":")
        val password = userInfo.substringAfter(":", missingDelimiterValue = "")
        val host = hostPort.substringBefore(":").trim('[', ']')
        val port = hostPort.substringAfter(":").substringBefore("/").substringBefore("?").toIntOrNull() ?: return null
        if (method.isBlank() || password.isBlank() || host.isBlank()) return null
        val raw = linkedMapOf<String, Any?>(
            "name" to name,
            "type" to "ss",
            "server" to host,
            "port" to port,
            "cipher" to method,
            "password" to password,
            "udp" to true,
        )
        return ProxyNode(name, "ss", host, port, raw, source = source)
    }

    private fun parseVmess(uri: String, source: String): ProxyNode? {
        val payload = uri.substringAfter("://").substringBefore("#")
        val jsonText = decodeBase64(payload) ?: return null
        val obj = JSONObject(jsonText)
        val host = obj.optString("add").ifBlank { obj.optString("host") }
        val port = obj.optString("port").toIntOrNull() ?: obj.optInt("port")
        val uuid = obj.optString("id")
        if (host.isBlank() || uuid.isBlank() || port !in 1..65535) return null
        val name = obj.optString("ps").ifBlank { fragmentName(uri) ?: "vmess-$host" }
        val network = obj.optString("net").ifBlank { "tcp" }
        val tls = obj.optString("tls")
        val raw = linkedMapOf<String, Any?>(
            "name" to name,
            "type" to "vmess",
            "server" to host,
            "port" to port,
            "uuid" to uuid,
            "alterId" to (obj.optString("aid").toIntOrNull() ?: obj.optInt("aid")),
            "cipher" to obj.optString("scy").ifBlank { "auto" },
            "udp" to true,
            "tls" to tls.equals("tls", true),
            "network" to network,
        )
        val sni = obj.optString("sni").ifBlank { obj.optString("host") }
        if (sni.isNotBlank()) raw["servername"] = sni
        if (network == "ws") {
            raw["ws-opts"] = linkedMapOf(
                "path" to obj.optString("path").ifBlank { "/" },
                "headers" to mapOf("Host" to obj.optString("host").ifBlank { host }),
            )
        }
        return ProxyNode(name, "vmess", host, port, raw, source = source)
    }

    private fun parseVless(uri: String, source: String): ProxyNode? {
        val parsed = URI(uri.replace("vless://", "https://", ignoreCase = true))
        val uuid = parsed.userInfo ?: return null
        val host = parsed.host ?: return null
        val port = if (parsed.port > 0) parsed.port else 443
        val query = queryMap(parsed.rawQuery)
        val name = fragmentName(uri) ?: "vless-$host"
        val network = query["type"] ?: "tcp"
        val security = query["security"] ?: ""
        val raw = linkedMapOf<String, Any?>(
            "name" to name,
            "type" to "vless",
            "server" to host,
            "port" to port,
            "uuid" to uuid,
            "udp" to true,
            "tls" to (security == "tls" || security == "reality"),
            "network" to network,
            "client-fingerprint" to (query["fp"] ?: "chrome"),
        )
        query["sni"]?.let { raw["servername"] = it }
        query["flow"]?.let { raw["flow"] = it }
        if (security == "reality") {
            raw["reality-opts"] = linkedMapOf(
                "public-key" to (query["pbk"] ?: ""),
                "short-id" to (query["sid"] ?: ""),
            )
        }
        if (network == "ws") {
            raw["ws-opts"] = linkedMapOf(
                "path" to (query["path"] ?: "/"),
                "headers" to mapOf("Host" to (query["host"] ?: host)),
            )
        }
        if (network == "grpc") {
            raw["grpc-opts"] = mapOf("grpc-service-name" to (query["serviceName"] ?: query["service_name"] ?: ""))
        }
        return ProxyNode(name, "vless", host, port, raw, source = source)
    }

    private fun parseTrojan(uri: String, source: String): ProxyNode? {
        val parsed = URI(uri.replace("trojan://", "https://", ignoreCase = true))
        val password = parsed.userInfo ?: return null
        val host = parsed.host ?: return null
        val port = if (parsed.port > 0) parsed.port else 443
        val query = queryMap(parsed.rawQuery)
        val name = fragmentName(uri) ?: "trojan-$host"
        val network = query["type"] ?: "tcp"
        val raw = linkedMapOf<String, Any?>(
            "name" to name,
            "type" to "trojan",
            "server" to host,
            "port" to port,
            "password" to urlDecode(password),
            "udp" to true,
            "sni" to (query["sni"] ?: query["peer"] ?: host),
            "skip-cert-verify" to (query["allowInsecure"] == "1" || query["insecure"] == "1"),
        )
        if (network == "ws") {
            raw["network"] = "ws"
            raw["ws-opts"] = linkedMapOf(
                "path" to (query["path"] ?: "/"),
                "headers" to mapOf("Host" to (query["host"] ?: host)),
            )
        }
        return ProxyNode(name, "trojan", host, port, raw, source = source)
    }

    private fun parseHy2(uri: String, source: String): ProxyNode? {
        val normalized = uri.replace(Regex("(?i)^hy2://"), "hysteria2://")
        val parsed = URI(normalized.replace("hysteria2://", "https://", ignoreCase = true))
        val password = parsed.userInfo ?: return null
        val host = parsed.host ?: return null
        val port = if (parsed.port > 0) parsed.port else 443
        val query = queryMap(parsed.rawQuery)
        val name = fragmentName(uri) ?: "hy2-$host"
        val raw = linkedMapOf<String, Any?>(
            "name" to name,
            "type" to "hysteria2",
            "server" to host,
            "port" to port,
            "password" to urlDecode(password),
            "sni" to (query["sni"] ?: host),
            "skip-cert-verify" to (query["insecure"] == "1"),
        )
        query["obfs"]?.let { raw["obfs"] = it }
        query["obfs-password"]?.let { raw["obfs-password"] = it }
        return ProxyNode(name, "hysteria2", host, port, raw, source = source)
    }

    private fun decodeUserInfo(user: String): String {
        if (user.contains(":")) return urlDecode(user)
        return decodeBase64(user) ?: urlDecode(user)
    }

    private fun fragmentName(uri: String): String? {
        val frag = uri.substringAfter("#", missingDelimiterValue = "")
        if (frag.isBlank()) return null
        return urlDecode(frag).ifBlank { null }
    }

    private fun queryMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val key = pair.substringBefore("=")
            if (key.isBlank()) null
            else urlDecode(key) to urlDecode(pair.substringAfter("=", ""))
        }.toMap()
    }

    private fun urlDecode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }
}
