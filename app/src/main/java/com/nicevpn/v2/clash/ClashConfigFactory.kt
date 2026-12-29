package com.nicevpn.v2.clash

object ClashConfigFactory {
    const val MIXED_PORT = 7890
    const val CONTROLLER = "127.0.0.1:9090"
    const val SECRET = "nicevpn-local"

    fun build(
        nodes: List<ProxyNode>,
        mode: ClashMode = ClashMode.RULE,
        selected: String? = null,
    ): String {
        val unique = nodes.ifEmpty { listOf(placeholderDirect()) }
        val names = unique.map { it.name }
        val selectList = names + "DIRECT"
        val current = selected?.takeIf { it in names } ?: names.first()
        val root = linkedMapOf<String, Any?>(
            "mixed-port" to MIXED_PORT,
            "allow-lan" to false,
            "bind-address" to "127.0.0.1",
            "mode" to mode.apiValue,
            "log-level" to "info",
            "ipv6" to false,
            "external-controller" to CONTROLLER,
            "secret" to SECRET,
            "unified-delay" to true,
            "tcp-concurrent" to true,
            "dns" to linkedMapOf(
                "enable" to true,
                "listen" to "127.0.0.1:1053",
                "enhanced-mode" to "fake-ip",
                "fake-ip-range" to "198.18.0.1/16",
                "nameserver" to listOf("8.8.8.8", "1.1.1.1"),
            ),
            "proxies" to unique.map { sanitize(it.toClashMap()) },
            "proxy-groups" to listOf(
                linkedMapOf(
                    "name" to "PROXY",
                    "type" to "select",
                    "proxies" to selectList,
                ),
                linkedMapOf(
                    "name" to "AUTO",
                    "type" to "url-test",
                    "url" to "https://www.gstatic.com/generate_204",
                    "interval" to 300,
                    "proxies" to names,
                ),
            ),
            "rules" to listOf(
                "IP-CIDR,127.0.0.0/8,DIRECT",
                "IP-CIDR,10.0.0.0/8,DIRECT",
                "IP-CIDR,172.16.0.0/12,DIRECT",
                "IP-CIDR,192.168.0.0/16,DIRECT",
                "MATCH,PROXY",
            ),
        )
        if (current.isNotBlank()) {
            // Keep selected node first in PROXY for deterministic startup.
            val groups = (root["proxy-groups"] as List<*>).toMutableList()
            val first = LinkedHashMap(groups[0] as Map<*, *>)
            first["proxies"] = listOf(current) + selectList.filter { it != current }
            groups[0] = first
            root["proxy-groups"] = groups
        }
        return YamlSupport.dump(root)
    }

    fun placeholderDirect(): ProxyNode {
        val raw = linkedMapOf<String, Any?>(
            "name" to "DIRECT-PLACEHOLDER",
            "type" to "ss",
            "server" to "127.0.0.1",
            "port" to 1,
            "cipher" to "aes-128-gcm",
            "password" to "placeholder",
        )
        return ProxyNode("DIRECT-PLACEHOLDER", "ss", "127.0.0.1", 1, raw)
    }

    private fun sanitize(map: Map<String, Any?>): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        for ((k, v) in map) {
            if (v == null) continue
            out[k] = when (v) {
                is Map<*, *> -> sanitize(YamlSupport.asMap(v) ?: emptyMap())
                is List<*> -> v.map { item ->
                    if (item is Map<*, *>) sanitize(YamlSupport.asMap(item) ?: emptyMap()) else item
                }
                else -> v
            }
        }
        return out
    }
}
