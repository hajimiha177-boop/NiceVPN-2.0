package com.nicevpn.v2

import com.nicevpn.v2.clash.ClashConfigFactory
import com.nicevpn.v2.scraper.FreeNodeScraper
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * Host-side live verification entry. Invoked from the build VM, not from unit tests.
 */
object LiveVerifySupport {
    @JvmStatic
    fun main(args: Array<String>) = runBlocking {
        val outDir = File(args.getOrElse(0) { "/tmp/nicevpn-live" }).apply { mkdirs() }
        val scraper = FreeNodeScraper(candidateLimit = 180, selectLimit = 25)
        val report = scraper.scrape()
        val yamlFile = File(outDir, "generated.yaml")
        yamlFile.writeText(report.yaml.ifBlank { ClashConfigFactory.build(report.selected) })
        File(outDir, "scrape-report.txt").writeText(
            buildString {
                appendLine("sourcesTried=${report.sourcesTried}")
                appendLine("sourcesSucceeded=${report.sourcesSucceeded}")
                appendLine("nodesParsed=${report.nodesParsed}")
                appendLine("nodesDeduped=${report.nodesDeduped}")
                appendLine("reachable=${report.reachable}")
                appendLine("selected=${report.selected.size}")
                appendLine("fastestLatencyMs=${report.fastestLatencyMs}")
                report.sourceResults.forEach {
                    appendLine("source success=${it.success} ua=${it.userAgent} title=${it.profileTitle} err=${it.error} url=${it.url}")
                }
                report.selected.take(10).forEach {
                    appendLine("node ${it.latencyMs}ms ${it.type} ${it.name} ${it.server}:${it.port}")
                }
            },
        )
        println(File(outDir, "scrape-report.txt").readText())
        if (report.sourcesSucceeded <= 0 || report.nodesParsed <= 0) {
            error("live scrape produced no nodes")
        }
    }
}
