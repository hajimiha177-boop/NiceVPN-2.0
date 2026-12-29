package com.nicevpn.v2.clash

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedReader
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

data class TrafficSample(val up: Long, val down: Long)

data class ProxyDelay(val name: String, val delayMs: Int?)

class ClashApiClient(
    private val baseUrl: String = "http://127.0.0.1:9090",
    private val secret: String = ClashConfigFactory.SECRET,
    private val client: OkHttpClient = defaultClient(),
) {
    fun getConfigs(): JSONObject = getJson("/configs")

    fun getMode(): ClashMode = ClashMode.fromApi(getConfigs().optString("mode"))

    fun patchMode(mode: ClashMode): Boolean {
        val body = JSONObject().put("mode", mode.apiValue).toString()
        return patch("/configs", body)
    }

    fun getProxies(): JSONObject = getJson("/proxies")

    fun selectProxy(group: String, name: String): Boolean {
        val encodedGroup = java.net.URLEncoder.encode(group, "UTF-8")
        val body = JSONObject().put("name", name).toString()
        return put("/proxies/$encodedGroup", body)
    }

    fun readTrafficOnce(timeoutMs: Long = 2500): TrafficSample? {
        val request = authorized(Request.Builder().url("$baseUrl/traffic").get()).build()
        val timed = client.newBuilder().readTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
        timed.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val reader = BufferedReader(response.body?.charStream() ?: return null)
            val line = reader.readLine() ?: return null
            val json = JSONObject(line)
            return TrafficSample(json.optLong("up"), json.optLong("down"))
        }
    }

    fun ping(): Boolean = try {
        get("/version").first == 200
    } catch (_: Exception) {
        false
    }

    fun waitUntilReady(timeoutMs: Long = 8000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (ping()) return true
            Thread.sleep(150)
        }
        return false
    }

    private fun getJson(path: String): JSONObject {
        val (code, body) = get(path)
        if (code !in 200..299) error("HTTP $code for $path: $body")
        return JSONObject(body.ifBlank { "{}" })
    }

    private fun get(path: String): Pair<Int, String> {
        val request = authorized(Request.Builder().url("$baseUrl$path").get()).build()
        client.newCall(request).execute().use { response ->
            return response.code to (response.body?.string().orEmpty())
        }
    }

    private fun patch(path: String, json: String): Boolean {
        val request = authorized(
            Request.Builder().url("$baseUrl$path")
                .patch(json.toRequestBody(JSON)),
        ).build()
        client.newCall(request).execute().use { return it.isSuccessful }
    }

    private fun put(path: String, json: String): Boolean {
        val request = authorized(
            Request.Builder().url("$baseUrl$path")
                .put(json.toRequestBody(JSON)),
        ).build()
        client.newCall(request).execute().use { return it.isSuccessful }
    }

    private fun authorized(builder: Request.Builder): Request.Builder {
        if (secret.isNotBlank()) builder.header("Authorization", "Bearer $secret")
        return builder
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .proxy(Proxy.NO_PROXY)
            .build()

        fun localProxyClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", ClashConfigFactory.MIXED_PORT)))
            .build()
    }
}
