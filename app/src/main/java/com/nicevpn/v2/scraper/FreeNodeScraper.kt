package com.nicevpn.v2.scraper

import com.nicevpn.v2.clash.ClashConfigFactory
import com.nicevpn.v2.clash.ProxyNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

data class ScrapeReport(
    val sourcesTried: Int,
    val sourcesSucceeded: Int,
    val nodesParsed: Int,
    val nodesDeduped: Int,
    val reachable: Int,
    val selected: List<ProxyNode>,
    val fastestLatencyMs: Int?,
    val yaml: String,
    val sourceResults: List<FetchedSubscription>,
)

class FreeNodeScraper(
    private val fetcher: SubscriptionFetcher = SubscriptionFetcher(),
    private val latencyTester: LatencyTester = LatencyTester(),
    private val sources: List<String> = DEFAULT_SOURCES,
    private val candidateLimit: Int = 240,
    private val selectLimit: Int = 25,
) {
    suspend fun scrape(customUrl: String? = null): ScrapeReport = withContext(Dispatchers.IO) {
        val urls = buildList {
            addAll(sources)
            if (!customUrl.isNullOrBlank()) add(customUrl.trim())
        }.distinct()
        val fetched = coroutineScope {
            urls.map { url ->
                async { fetcher.fetch(url) }
            }.awaitAll()
        }
        val parsed = ArrayList<ProxyNode>()
        for (item in fetched.filter { it.success }) {
            parsed += ProxyUriParser.parseSubscriptionBody(item.body, item.url)
        }
        val deduped = NodeDeduper.dedupe(parsed)
        val candidates = deduped.take(candidateLimit)
        val tested = latencyTester.testAll(candidates)
        val reachable = tested.filter { it.latencyMs != null }
        val selected = NodeDeduper.topFastest(reachable, selectLimit).ifEmpty {
            // Keep a small unverified fallback so the UI still has nodes if TCP probes are blocked.
            deduped.take(selectLimit)
        }
        val yaml = ClashConfigFactory.build(selected)
        ScrapeReport(
            sourcesTried = urls.size,
            sourcesSucceeded = fetched.count { it.success },
            nodesParsed = parsed.size,
            nodesDeduped = deduped.size,
            reachable = reachable.size,
            selected = selected,
            fastestLatencyMs = selected.mapNotNull { it.latencyMs }.minOrNull(),
            yaml = yaml,
            sourceResults = fetched,
        )
    }

    suspend fun importSubscription(url: String): ScrapeReport = scrape(customUrl = url)

    companion object {
        /**
         * Sources verified live from the build VM on 2026-12-29.
         * Mix of Clash YAML and Base64/plain URI subscriptions.
         */
        val DEFAULT_SOURCES = listOf(
            "https://raw.githubusercontent.com/PuddinCat/BestClash/refs/heads/main/proxies.yaml",
            "https://raw.githubusercontent.com/peasoft/NoMoreWalls/master/list.meta.yml",
            "https://raw.githubusercontent.com/ermaozi/get_subscribe/main/subscribe/clash.yml",
            "https://raw.githubusercontent.com/ermaozi01/free_clash_vpn/main/subscribe/clash.yml",
            "https://raw.githubusercontent.com/kooker/FreeSubsCheck/main/mihomo.yaml",
            "https://raw.githubusercontent.com/mahdibland/ShadowsocksAggregator/master/Eternity.yml",
            "https://raw.githubusercontent.com/zhangkaiitugithub/passcro/main/speednodes.yaml",
            "https://tt.vg/freeclash",
            "https://cdn.jsdelivr.net/gh/vxiaov/free_proxies@main/clash/clash.provider.yaml",
            "https://raw.githubusercontent.com/peasoft/NoMoreWalls/master/list.txt",
            "https://raw.githubusercontent.com/ermaozi/get_subscribe/main/subscribe/v2ray.txt",
            "https://raw.githubusercontent.com/freefq/free/master/v2",
            "https://raw.githubusercontent.com/mahdibland/V2RayAggregator/master/sub/sub_merge_base64.txt",
        )
    }
}
