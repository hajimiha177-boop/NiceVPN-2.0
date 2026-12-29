package com.nicevpn.v2.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.nicevpn.v2.MainActivity
import com.nicevpn.v2.R
import com.nicevpn.v2.clash.ClashApiClient
import com.nicevpn.v2.clash.ClashConfigFactory
import com.nicevpn.v2.clash.ClashMode
import hev.htproxy.TProxyService
import java.io.File

class NiceVpnService : VpnService() {
    private var tunFd: ParcelFileDescriptor? = null
    private var clashProcess: Process? = null
    private val api = ClashApiClient()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_MODE -> {
                val mode = ClashMode.fromApi(intent.getStringExtra(EXTRA_MODE))
                Thread { applyMode(mode) }.start()
                return START_STICKY
            }
            ACTION_SELECT -> {
                val name = intent.getStringExtra(EXTRA_NODE).orEmpty()
                Thread { applyNode(name) }.start()
                return START_STICKY
            }
            else -> {
                startForeground(NOTIFY_ID, buildNotification())
                Thread { startVpn() }.start()
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    private fun startVpn() {
        VpnRuntime.update { it.copy(starting = true, lastError = null) }
        try {
            val work = File(filesDir, "clash").apply { mkdirs() }
            val yaml = VpnRuntime.snapshot.value.configYaml.ifBlank {
                ClashConfigFactory.build(VpnRuntime.snapshot.value.nodes, VpnRuntime.snapshot.value.mode)
            }
            File(work, "config.yaml").writeText(yaml)
            startClash(work)
            if (!api.waitUntilReady(10_000)) {
                error("Clash 内核启动超时")
            }
            api.patchMode(VpnRuntime.snapshot.value.mode)
            VpnRuntime.snapshot.value.selectedNode?.let { api.selectProxy("PROXY", it) }
            establishTun()
            startTun2Socks()
            VpnRuntime.update { it.copy(running = true, starting = false, lastError = null) }
        } catch (e: Exception) {
            VpnRuntime.update { it.copy(running = false, starting = false, lastError = e.message) }
            stopVpn()
            stopSelf()
        }
    }

    private fun startClash(work: File) {
        clashProcess?.destroy()
        val binary = File(applicationInfo.nativeLibraryDir, "libclash.so")
        if (!binary.exists()) error("未找到 Clash 内核 libclash.so")
        binary.setExecutable(true, false)
        val log = File(work, "clash.log")
        clashProcess = ProcessBuilder(
            binary.absolutePath,
            "-d", work.absolutePath,
            "-f", File(work, "config.yaml").absolutePath,
        )
            .directory(work)
            .redirectErrorStream(true)
            .redirectOutput(log)
            .start()
    }

    private fun establishTun() {
        tunFd?.close()
        val builder = Builder()
            .setSession("NiceVPN 2.0")
            .setMtu(8500)
            .addAddress("10.8.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer("8.8.8.8")
            .addDnsServer("1.1.1.1")
        try {
            builder.addDisallowedApplication(packageName)
        } catch (_: Exception) {
        }
        tunFd = builder.establish() ?: error("无法建立 VPN 接口")
    }

    private fun startTun2Socks() {
        val fd = tunFd ?: error("TUN 未就绪")
        val conf = File(filesDir, "hev-socks5-tunnel.yaml")
        conf.writeText(
            """
            tunnel:
              mtu: 8500
              ipv4: 10.8.0.2
            socks5:
              port: ${ClashConfigFactory.MIXED_PORT}
              address: 127.0.0.1
              udp: udp
            misc:
              log-level: warn
            """.trimIndent(),
        )
        TProxyService.TProxyStartService(conf.absolutePath, fd.fd)
    }

    private fun applyMode(mode: ClashMode) {
        try {
            api.patchMode(mode)
            VpnRuntime.update { it.copy(mode = mode) }
        } catch (e: Exception) {
            VpnRuntime.update { it.copy(lastError = e.message) }
        }
    }

    private fun applyNode(name: String) {
        if (name.isBlank()) return
        try {
            api.selectProxy("PROXY", name)
            VpnRuntime.update { it.copy(selectedNode = name) }
        } catch (e: Exception) {
            VpnRuntime.update { it.copy(lastError = e.message) }
        }
    }

    private fun stopVpn() {
        try {
            TProxyService.TProxyStopService()
        } catch (_: Throwable) {
        }
        try {
            tunFd?.close()
        } catch (_: Exception) {
        }
        tunFd = null
        clashProcess?.destroy()
        clashProcess = null
        VpnRuntime.update { it.copy(running = false, starting = false) }
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.vpn_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.vpn_running))
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_START = "com.nicevpn.v2.START"
        const val ACTION_STOP = "com.nicevpn.v2.STOP"
        const val ACTION_MODE = "com.nicevpn.v2.MODE"
        const val ACTION_SELECT = "com.nicevpn.v2.SELECT"
        const val EXTRA_MODE = "mode"
        const val EXTRA_NODE = "node"
        private const val CHANNEL = "nicevpn_vpn"
        private const val NOTIFY_ID = 20
    }
}
