package com.nicevpn.v2.clash

data class ProxyNode(
    val name: String,
    val type: String,
    val server: String,
    val port: Int,
    val raw: Map<String, Any?>,
    val latencyMs: Int? = null,
    val source: String = "",
) {
    val identity: String
        get() {
            val secret = listOf("uuid", "password", "username", "cipher")
                .mapNotNull { raw[it]?.toString() }
                .joinToString("|")
            return "${type.lowercase()}|$server|$port|$secret"
        }

    fun withLatency(ms: Int?): ProxyNode = copy(latencyMs = ms)

    fun withName(newName: String): ProxyNode {
        val next = LinkedHashMap(raw)
        next["name"] = newName
        return copy(name = newName, raw = next)
    }

    fun toClashMap(): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        map["name"] = name
        for ((k, v) in raw) {
            if (k != "name" && v != null) map[k] = v
        }
        map["type"] = type
        map["server"] = server
        map["port"] = port
        return map
    }
}

enum class ClashMode(val apiValue: String, val label: String) {
    GLOBAL("global", "全局"),
    RULE("rule", "规则"),
    DIRECT("direct", "直连");

    companion object {
        fun fromApi(value: String?): ClashMode = when (value?.lowercase()) {
            "global" -> GLOBAL
            "direct" -> DIRECT
            else -> RULE
        }
    }
}
