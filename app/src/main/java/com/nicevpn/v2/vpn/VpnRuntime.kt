package com.nicevpn.v2.vpn

import com.nicevpn.v2.clash.ClashMode
import com.nicevpn.v2.clash.ProxyNode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class VpnSnapshot(
    val running: Boolean = false,
    val starting: Boolean = false,
    val mode: ClashMode = ClashMode.RULE,
    val selectedNode: String? = null,
    val nodes: List<ProxyNode> = emptyList(),
    val lastError: String? = null,
    val configYaml: String = "",
)

object VpnRuntime {
    private val _snapshot = MutableStateFlow(VpnSnapshot())
    val snapshot: StateFlow<VpnSnapshot> = _snapshot

    fun update(block: (VpnSnapshot) -> VpnSnapshot) {
        _snapshot.value = block(_snapshot.value)
    }
}
