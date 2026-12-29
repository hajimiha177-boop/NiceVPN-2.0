package com.nicevpn.v2.scraper

import com.nicevpn.v2.clash.ProxyNode

object NodeDeduper {
    fun dedupe(nodes: List<ProxyNode>): List<ProxyNode> {
        val seen = LinkedHashSet<String>()
        val names = HashSet<String>()
        val out = ArrayList<ProxyNode>()
        for (node in nodes) {
            if (!seen.add(node.identity)) continue
            var unique = node
            var index = 2
            while (!names.add(unique.name)) {
                unique = node.withName("${node.name} #$index")
                index++
            }
            out += unique
        }
        return out
    }

    fun sortByLatency(nodes: List<ProxyNode>): List<ProxyNode> =
        nodes.sortedWith(
            compareBy<ProxyNode> { it.latencyMs ?: Int.MAX_VALUE }
                .thenBy { it.name },
        )

    fun topFastest(nodes: List<ProxyNode>, limit: Int = 25): List<ProxyNode> =
        sortByLatency(nodes.filter { (it.latencyMs ?: Int.MAX_VALUE) < Int.MAX_VALUE && (it.latencyMs ?: -1) >= 0 })
            .take(limit.coerceIn(1, 50))
}
