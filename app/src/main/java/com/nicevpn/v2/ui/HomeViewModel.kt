package com.nicevpn.v2.ui

import android.app.Application
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nicevpn.v2.clash.ClashApiClient
import com.nicevpn.v2.clash.ClashConfigFactory
import com.nicevpn.v2.clash.ClashMode
import com.nicevpn.v2.clash.ProxyNode
import com.nicevpn.v2.net.FluctuationMonitor
import com.nicevpn.v2.net.FluctuationSnapshot
import com.nicevpn.v2.net.IpInfo
import com.nicevpn.v2.net.IpLookup
import com.nicevpn.v2.net.SpeedMonitor
import com.nicevpn.v2.net.SpeedSnapshot
import com.nicevpn.v2.scraper.FreeNodeScraper
import com.nicevpn.v2.vpn.NiceVpnService
import com.nicevpn.v2.vpn.VpnRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeUiState(
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val mode: ClashMode = ClashMode.RULE,
    val nodes: List<ProxyNode> = emptyList(),
    val selectedNode: String? = null,
    val realIp: IpInfo? = null,
    val exitIp: IpInfo? = null,
    val ipRefreshing: Boolean = false,
    val speed: SpeedSnapshot = SpeedSnapshot(),
    val fluctuation: FluctuationSnapshot = FluctuationSnapshot(emptyList(), 0, 0, 0.0, "稳定"),
    val scraping: Boolean = false,
    val scrapeMessage: String = "尚未抓取节点，点击下方按钮从网上获取免费节点",
    val customUrl: String = "",
    val error: String? = null,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val scraper = FreeNodeScraper()
    private val api = ClashApiClient()
    private val speedMonitor = SpeedMonitor(api)
    private val fluctuationMonitor = FluctuationMonitor()

    private val _ui = MutableStateFlow(HomeUiState())
    val ui: StateFlow<HomeUiState> = _ui

    init {
        viewModelScope.launch {
            VpnRuntime.snapshot.collect { snap ->
                _ui.update {
                    it.copy(
                        connected = snap.running,
                        connecting = snap.starting,
                        mode = snap.mode,
                        nodes = if (snap.nodes.isNotEmpty()) snap.nodes else it.nodes,
                        selectedNode = snap.selectedNode ?: it.selectedNode,
                        error = snap.lastError ?: it.error,
                    )
                }
            }
        }
        viewModelScope.launch { speedMonitor.state.collect { snap -> _ui.update { it.copy(speed = snap) } } }
        viewModelScope.launch { fluctuationMonitor.state.collect { snap -> _ui.update { it.copy(fluctuation = snap) } } }
        viewModelScope.launch { speedMonitor.loop { VpnRuntime.snapshot.value.running } }
        viewModelScope.launch { fluctuationMonitor.loop() }
        refreshIps()
    }

    fun onCustomUrlChange(value: String) {
        _ui.update { it.copy(customUrl = value) }
    }

    fun scrape(custom: Boolean = false) {
        if (_ui.value.scraping) return
        viewModelScope.launch {
            _ui.update { it.copy(scraping = true, scrapeMessage = "正在从网上免费抓取节点并测速…", error = null) }
            try {
                val report = if (custom && _ui.value.customUrl.isNotBlank()) {
                    scraper.importSubscription(_ui.value.customUrl.trim())
                } else {
                    scraper.scrape()
                }
                val selected = report.selected.firstOrNull()?.name
                VpnRuntime.update {
                    it.copy(
                        nodes = report.selected,
                        selectedNode = selected,
                        configYaml = report.yaml,
                    )
                }
                persistConfig(report.yaml)
                _ui.update {
                    it.copy(
                        scraping = false,
                        nodes = report.selected,
                        selectedNode = selected,
                        scrapeMessage = "源成功 ${report.sourcesSucceeded}/${report.sourcesTried} · 解析 ${report.nodesParsed} · 可达 ${report.reachable} · 已选 ${report.selected.size} 个最快节点" +
                            (report.fastestLatencyMs?.let { ms -> " · 最快 ${ms}ms" } ?: ""),
                    )
                }
                if (_ui.value.connected) {
                    reloadCoreIfNeeded()
                    refreshIps()
                }
            } catch (e: Exception) {
                _ui.update { it.copy(scraping = false, error = e.message, scrapeMessage = "抓取失败：${e.message}") }
            }
        }
    }

    fun prepareConnect(): Intent? {
        val yaml = VpnRuntime.snapshot.value.configYaml.ifBlank {
            ClashConfigFactory.build(_ui.value.nodes, _ui.value.mode, _ui.value.selectedNode)
        }
        persistConfig(yaml)
        VpnRuntime.update { it.copy(configYaml = yaml, mode = _ui.value.mode, selectedNode = _ui.value.selectedNode) }
        return VpnService.prepare(getApplication())
    }

    fun startVpnService() {
        val ctx = getApplication<Application>()
        val intent = Intent(ctx, NiceVpnService::class.java).setAction(NiceVpnService.ACTION_START)
        ContextCompat.startForegroundService(ctx, intent)
        viewModelScope.launch {
            kotlinx.coroutines.delay(1200)
            refreshIps()
        }
    }

    fun stopVpn() {
        val ctx = getApplication<Application>()
        ctx.startService(Intent(ctx, NiceVpnService::class.java).setAction(NiceVpnService.ACTION_STOP))
        viewModelScope.launch {
            kotlinx.coroutines.delay(600)
            refreshIps()
        }
    }

    fun switchMode(mode: ClashMode) {
        _ui.update { it.copy(mode = mode) }
        VpnRuntime.update { it.copy(mode = mode) }
        if (_ui.value.connected) {
            val ctx = getApplication<Application>()
            ctx.startService(
                Intent(ctx, NiceVpnService::class.java)
                    .setAction(NiceVpnService.ACTION_MODE)
                    .putExtra(NiceVpnService.EXTRA_MODE, mode.apiValue),
            )
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    try {
                        api.patchMode(mode)
                    } catch (_: Exception) {
                    }
                }
                refreshIps()
            }
        }
    }

    fun selectNode(name: String) {
        _ui.update { it.copy(selectedNode = name) }
        VpnRuntime.update { it.copy(selectedNode = name) }
        if (_ui.value.connected) {
            val ctx = getApplication<Application>()
            ctx.startService(
                Intent(ctx, NiceVpnService::class.java)
                    .setAction(NiceVpnService.ACTION_SELECT)
                    .putExtra(NiceVpnService.EXTRA_NODE, name),
            )
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    try {
                        api.selectProxy("PROXY", name)
                    } catch (_: Exception) {
                    }
                }
                refreshIps()
            }
        }
    }

    fun refreshIps() {
        viewModelScope.launch {
            _ui.update { it.copy(ipRefreshing = true) }
            val real = withContext(Dispatchers.IO) { IpLookup.fetchDirect() }
            val exit = if (_ui.value.connected) {
                withContext(Dispatchers.IO) { IpLookup.fetchViaProxy(ClashApiClient.localProxyClient()) }
            } else {
                null
            }
            _ui.update { it.copy(realIp = real, exitIp = exit, ipRefreshing = false) }
        }
    }

    private fun persistConfig(yaml: String) {
        val dir = getApplication<Application>().filesDir.resolve("clash").apply { mkdirs() }
        dir.resolve("config.yaml").writeText(yaml)
        VpnRuntime.update { it.copy(configYaml = yaml) }
    }

    private suspend fun reloadCoreIfNeeded() {
        // Node list is applied on next reconnect; live select still works for existing names.
        val selected = _ui.value.selectedNode ?: return
        withContext(Dispatchers.IO) {
            try {
                api.selectProxy("PROXY", selected)
            } catch (_: Exception) {
            }
        }
    }
}
