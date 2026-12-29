package com.nicevpn.v2

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.nicevpn.v2.ui.HomeScreen
import com.nicevpn.v2.ui.HomeViewModel
import com.nicevpn.v2.ui.theme.NiceVpnTheme

class MainActivity : ComponentActivity() {
    private val vm: HomeViewModel by viewModels()

    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            vm.startVpnService()
        }
    }

    private val notifyPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            NiceVpnTheme {
                val state by vm.ui.collectAsState()
                HomeScreen(
                    state = state,
                    onToggleConnect = {
                        if (state.connected || state.connecting) {
                            vm.stopVpn()
                        } else {
                            val prepare = vm.prepareConnect()
                            if (prepare != null) vpnPermission.launch(prepare) else vm.startVpnService()
                        }
                    },
                    onMode = vm::switchMode,
                    onScrape = { vm.scrape(false) },
                    onImport = { vm.scrape(true) },
                    onCustomUrl = vm::onCustomUrlChange,
                    onSelectNode = vm::selectNode,
                    onRefreshIp = vm::refreshIps,
                )
            }
        }
    }
}
