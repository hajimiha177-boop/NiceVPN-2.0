package com.nicevpn.v2

import com.nicevpn.v2.clash.ClashApiClient
import com.nicevpn.v2.clash.ClashMode
import com.nicevpn.v2.net.FluctuationMath
import com.nicevpn.v2.net.IpInfo
import com.nicevpn.v2.net.IpLookup
import com.nicevpn.v2.net.SpeedFormatter
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClashApiAndNetTest {
    @Test
    fun clashApiModeSwitchSelectAndTraffic() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"mode":"rule"}"""))
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setBody("""{"mode":"global"}"""))
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setBody("""{"up":12,"down":34}""" + "\n"))
            server.enqueue(MockResponse().setBody("""{"proxies":{"PROXY":{"now":"alpha"}}}"""))

            val client = ClashApiClient(baseUrl = server.url("/").toString().trimEnd('/'), secret = "nicevpn-local")
            assertEquals(ClashMode.RULE, client.getMode())
            assertTrue(client.patchMode(ClashMode.GLOBAL))
            assertEquals(ClashMode.GLOBAL, client.getMode())
            assertTrue(client.selectProxy("PROXY", "alpha"))
            val traffic = client.readTrafficOnce()
            assertNotNull(traffic)
            assertEquals(12L, traffic!!.up)
            assertEquals(34L, traffic.down)
            val proxies = client.getProxies()
            assertEquals("alpha", proxies.getJSONObject("proxies").getJSONObject("PROXY").getString("now"))

            val recorded = (1..6).map { server.takeRequest() }
            assertEquals("/configs", recorded[0].path)
            assertEquals("PATCH", recorded[1].method)
            assertTrue(recorded[1].body.readUtf8().contains("global"))
            assertEquals("PUT", recorded[3].method)
            assertTrue(recorded[3].path!!.contains("/proxies/"))
            assertEquals("/traffic", recorded[4].path)
            assertEquals("Bearer nicevpn-local", recorded[0].getHeader("Authorization"))
        }
    }

    @Test
    fun parseIpipIpWhoAndIpApi() {
        val ipip = IpLookup.parse(
            """{"ret":"ok","data":{"ip":"1.2.3.4","location":["中国","广东","深圳","","电信"]}}""",
            "ipip",
        )
        assertNotNull(ipip)
        assertEquals("1.2.3.4", ipip!!.ip)
        assertEquals("中国", ipip.country)
        assertEquals("深圳", ipip.city)
        assertEquals("电信", ipip.isp)
        assertEquals("CN", ipip.countryCode)

        val who = IpLookup.parse(
            """{"ip":"8.8.8.8","success":true,"country":"美国","country_code":"US","city":"山景城","connection":{"isp":"Google"}}""",
        )
        assertEquals("8.8.8.8", who!!.ip)
        assertEquals("US", who.countryCode)
        assertEquals("Google", who.isp)
        assertEquals("🇺🇸", who.flagEmoji)

        val ipapi = IpLookup.parse(
            """{"status":"success","country":"日本","countryCode":"JP","city":"东京","isp":"NTT","query":"9.9.9.9"}""",
        )
        assertEquals("9.9.9.9", ipapi!!.ip)
        assertEquals("东京", ipapi.city)
        assertEquals("🇯🇵", IpInfo.countryCodeToFlag("JP"))
    }

    @Test
    fun speedFormattingAndDelta() {
        assertEquals("512 B/s", SpeedFormatter.formatSpeed(512))
        assertEquals("1.5 KB/s", SpeedFormatter.formatSpeed(1536))
        assertTrue(SpeedFormatter.formatSpeed(2L * 1024 * 1024).contains("MB/s"))
        assertEquals("1.0 KB", SpeedFormatter.formatBytes(1024))
        assertEquals(2000L, SpeedFormatter.deltaPerSecond(1000, 3000, 1000))
        assertEquals(0L, SpeedFormatter.deltaPerSecond(5000, 4000, 1000))
    }

    @Test
    fun jitterLossAndStability() {
        assertEquals(0, FluctuationMath.jitterMs(listOf(40)))
        assertEquals(10, FluctuationMath.jitterMs(listOf(20, 30, 20, 30)))
        assertEquals(50.0, FluctuationMath.lossPercent(listOf(10, null, 12, null)), 0.01)
        assertEquals(25.0, FluctuationMath.lossPercent(listOf(10, 11, 12, null)), 0.01)
        assertEquals("极佳", FluctuationMath.stability(40, 5, 0.0))
        assertEquals("稳定", FluctuationMath.stability(130, 10, 0.0))
        assertEquals("轻微波动", FluctuationMath.stability(80, 45, 1.0))
        assertEquals("波动较大", FluctuationMath.stability(90, 10, 25.0))
        val snap = FluctuationMath.snapshot(listOf(30, 50, null, 40))
        assertEquals(40, snap.rttMs)
        assertEquals(25.0, snap.lossPercent, 0.01)
        assertTrue(snap.stability.isNotBlank())
    }
}
