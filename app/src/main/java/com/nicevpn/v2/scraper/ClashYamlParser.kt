package com.nicevpn.v2.scraper

import com.nicevpn.v2.clash.ProxyNode
import com.nicevpn.v2.clash.YamlSupport

object ClashYamlParser {
    fun parse(text: String, source: String = ""): List<ProxyNode> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val loaded = try {
            YamlSupport.load(trimmed)
        } catch (_: Exception) {
            return emptyList()
        }
        val root = YamlSupport.asMap(loaded) ?: return emptyList()
        val proxies = YamlSupport.asList(root["proxies"]) ?: return emptyList()
        val nodes = ArrayList<ProxyNode>()
        for (item in proxies) {
            val map = when (item) {
                is Map<*, *> -> YamlSupport.asMap(item)
                is String -> parseInline(item)
                else -> null
            } ?: continue
            toNode(map, source)?.let { nodes += it }
        }
        return nodes
    }

    fun toNode(map: Map<String, Any?>, source: String = ""): ProxyNode? {
        val name = YamlSupport.string(map, "name") ?: return null
        val type = YamlSupport.string(map, "type")?.lowercase() ?: return null
        val server = YamlSupport.string(map, "server") ?: return null
        val port = YamlSupport.int(map, "port") ?: return null
        if (port !in 1..65535) return null
        val raw = LinkedHashMap(map)
        raw["name"] = name
        raw["type"] = type
        raw["server"] = server
        raw["port"] = port
        return ProxyNode(name = name, type = type, server = server, port = port, raw = raw, source = source)
    }

    private fun parseInline(text: String): Map<String, Any?>? {
        val wrapped = if (text.trim().startsWith("{")) text else "{$text}"
        return try {
            YamlSupport.asMap(YamlSupport.load(wrapped))
        } catch (_: Exception) {
            null
        }
    }
}
