package com.nicevpn.v2

import com.nicevpn.v2.clash.ClashConfigFactory
import com.nicevpn.v2.clash.ClashMode
import com.nicevpn.v2.clash.ProxyNode
import com.nicevpn.v2.clash.YamlSupport
import com.nicevpn.v2.scraper.ClashYamlParser
import com.nicevpn.v2.scraper.NodeDeduper
import com.nicevpn.v2.scraper.ProxyUriParser
import com.nicevpn.v2.scraper.SubscriptionFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ParserAndConfigTest {
    @Test
    fun parseClashYamlProxies() {
        val yaml = """
            proxies:
              - name: hk-ss
                type: ss
                server: 1.2.3.4
                port: 8388
                cipher: aes-128-gcm
                password: secret
              - {name: jp-trojan, type: trojan, server: example.com, port: 443, password: p@ss}
        """.trimIndent()
        val nodes = ClashYamlParser.parse(yaml, "fixture")
        assertEquals(2, nodes.size)
        assertEquals("hk-ss", nodes[0].name)
        assertEquals("ss", nodes[0].type)
        assertEquals(8388, nodes[0].port)
        assertEquals("jp-trojan", nodes[1].name)
        assertEquals("trojan", nodes[1].type)
    }

    @Test
    fun parseSsSip002AndLegacy() {
        val sip = ProxyUriParser.parseUri("ss://YWVzLTEyOC1nY206c2VjcmV0@10.0.0.8:8388#HK-SS")
        assertNotNull(sip)
        assertEquals("ss", sip!!.type)
        assertEquals("10.0.0.8", sip.server)
        assertEquals(8388, sip.port)
        assertEquals("HK-SS", sip.name)
        assertEquals("aes-128-gcm", sip.raw["cipher"])

        val legacyPayload = Base64.getEncoder().encodeToString("aes-256-gcm:pwd@9.9.9.9:443".toByteArray())
        val legacy = ProxyUriParser.parseUri("ss://$legacyPayload#LEGACY")
        assertNotNull(legacy)
        assertEquals("9.9.9.9", legacy!!.server)
        assertEquals(443, legacy.port)
        assertEquals("LEGACY", legacy.name)
    }

    @Test
    fun parseVmessVlessTrojanHy2() {
        val vmessJson = """{"v":"2","ps":"VM-1","add":"8.8.8.8","port":"443","id":"11111111-1111-1111-1111-111111111111","aid":"0","net":"ws","host":"cdn.example","path":"/ws","tls":"tls"}"""
        val vmess = ProxyUriParser.parseUri("vmess://" + Base64.getEncoder().encodeToString(vmessJson.toByteArray()))
        assertNotNull(vmess)
        assertEquals("vmess", vmess!!.type)
        assertEquals("VM-1", vmess.name)
        assertEquals("8.8.8.8", vmess.server)

        val vless = ProxyUriParser.parseUri("vless://11111111-1111-1111-1111-111111111111@example.com:443?encryption=none&security=tls&sni=example.com&type=ws&host=example.com&path=%2F#VL-1")
        assertNotNull(vless)
        assertEquals("vless", vless!!.type)
        assertEquals("VL-1", vless.name)

        val trojan = ProxyUriParser.parseUri("trojan://password@trojan.example:443?sni=trojan.example#TJ-1")
        assertNotNull(trojan)
        assertEquals("trojan", trojan!!.type)
        assertEquals("TJ-1", trojan.name)

        val hy2 = ProxyUriParser.parseUri("hy2://secret@hy.example:443?sni=hy.example&insecure=1#HY-1")
        assertNotNull(hy2)
        assertEquals("hysteria2", hy2!!.type)
        assertEquals("HY-1", hy2.name)
    }

    @Test
    fun parseBase64SubscriptionBody() {
        val body = Base64.getEncoder().encodeToString(
            """
            ss://YWVzLTEyOC1nY206c2VjcmV0@1.1.1.1:443#A
            trojan://pwd@2.2.2.2:443#B
            """.trimIndent().toByteArray(),
        )
        val nodes = ProxyUriParser.parseSubscriptionBody(body, "b64")
        assertEquals(2, nodes.size)
        assertEquals(setOf("ss", "trojan"), nodes.map { it.type }.toSet())
    }

    @Test
    fun dedupeAndLatencySort() {
        val a = node("n1", "ss", "1.1.1.1", 443, "p").withLatency(80)
        val dup = node("n1-copy", "ss", "1.1.1.1", 443, "p").withLatency(10)
        val b = node("n2", "ss", "2.2.2.2", 443, "p").withLatency(30)
        val c = node("n3", "trojan", "3.3.3.3", 443, "p").withLatency(50)
        val deduped = NodeDeduper.dedupe(listOf(a, dup, b, c))
        assertEquals(3, deduped.size)
        val top = NodeDeduper.topFastest(listOf(a, b, c), 2)
        assertEquals(listOf("n2", "n3"), top.map { it.name })
        assertEquals(30, top.first().latencyMs)
    }

    @Test
    fun clashConfigFactoryProducesYamlWithModeAndGroup() {
        val nodes = listOf(
            node("alpha", "ss", "1.1.1.1", 8388, "x"),
            node("beta", "trojan", "2.2.2.2", 443, "y"),
        )
        val yaml = ClashConfigFactory.build(nodes, ClashMode.GLOBAL, "beta")
        assertTrue(yaml.contains("mixed-port"))
        assertTrue(yaml.contains("external-controller"))
        val loaded = YamlSupport.asMap(YamlSupport.load(yaml))!!
        assertEquals("global", loaded["mode"])
        assertEquals(ClashConfigFactory.MIXED_PORT, (loaded["mixed-port"] as Number).toInt())
        val proxies = loaded["proxies"] as List<*>
        assertEquals(2, proxies.size)
        val groups = loaded["proxy-groups"] as List<*>
        val proxyGroup = groups[0] as Map<*, *>
        assertEquals("PROXY", proxyGroup["name"])
        val names = proxyGroup["proxies"] as List<*>
        assertEquals("beta", names.first())
        assertTrue(names.contains("DIRECT"))
    }

    @Test
    fun modeEnumRoundTrip() {
        assertEquals(ClashMode.GLOBAL, ClashMode.fromApi("global"))
        assertEquals(ClashMode.RULE, ClashMode.fromApi("rule"))
        assertEquals(ClashMode.DIRECT, ClashMode.fromApi("direct"))
        assertEquals("全局", ClashMode.GLOBAL.label)
        assertEquals("规则", ClashMode.RULE.label)
        assertEquals("直连", ClashMode.DIRECT.label)
    }

    @Test
    fun profileTitleDecoding() {
        val encoded = "base64:" + Base64.getEncoder().encodeToString("免费节点".toByteArray())
        assertEquals("免费节点", SubscriptionFetcher.decodeProfileTitle(encoded))
        assertEquals("plain-title", SubscriptionFetcher.decodeProfileTitle("plain-title"))
    }

    @Test
    fun yamlEngineAllowsDuplicateKeysAndLargeDocs() {
        val yaml = """
            proxies:
              - name: a
                type: ss
                server: 1.1.1.1
                port: 1
                name: b
        """.trimIndent()
        val nodes = ClashYamlParser.parse(yaml)
        assertEquals(1, nodes.size)
        assertEquals("b", nodes[0].name)
        assertEquals(20 * 1024 * 1024, YamlSupport.CODE_POINT_LIMIT)
        assertFalse(yaml.contains("java.beans"))
    }

    private fun node(name: String, type: String, server: String, port: Int, password: String): ProxyNode {
        val raw = linkedMapOf<String, Any?>(
            "name" to name,
            "type" to type,
            "server" to server,
            "port" to port,
            "password" to password,
            "cipher" to "aes-128-gcm",
        )
        return ProxyNode(name, type, server, port, raw)
    }
}
