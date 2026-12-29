package com.nicevpn.v2.scraper

import com.nicevpn.v2.clash.ProxyNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.InetSocketAddress
import java.net.Socket

class LatencyTester(
    private val timeoutMs: Int = 2500,
    private val concurrency: Int = 32,
) {
    suspend fun testAll(nodes: List<ProxyNode>): List<ProxyNode> = coroutineScope {
        val semaphore = Semaphore(concurrency)
        nodes.map { node ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    node.withLatency(tcpLatency(node.server, node.port))
                }
            }
        }.awaitAll()
    }

    fun tcpLatency(host: String, port: Int): Int? {
        val start = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.soTimeout = timeoutMs
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
        } catch (_: Exception) {
            null
        }
    }
}
