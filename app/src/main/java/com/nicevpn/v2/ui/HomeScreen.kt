package com.nicevpn.v2.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nicevpn.v2.clash.ClashMode
import com.nicevpn.v2.net.IpInfo
import com.nicevpn.v2.net.SpeedFormatter
import com.nicevpn.v2.ui.theme.Cyan
import com.nicevpn.v2.ui.theme.Emerald
import com.nicevpn.v2.ui.theme.Mint
import com.nicevpn.v2.ui.theme.Obsidian
import com.nicevpn.v2.ui.theme.Panel
import com.nicevpn.v2.ui.theme.PanelAlt
import com.nicevpn.v2.ui.theme.TextDim
import com.nicevpn.v2.ui.theme.TextMain

@Composable
fun HomeScreen(
    state: HomeUiState,
    onToggleConnect: () -> Unit,
    onMode: (ClashMode) -> Unit,
    onScrape: () -> Unit,
    onImport: () -> Unit,
    onCustomUrl: (String) -> Unit,
    onSelectNode: (String) -> Unit,
    onRefreshIp: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Obsidian, Color(0xFF07141A), Obsidian)))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("NiceVPN 2.0", color = Emerald, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("Clash / mihomo 内核 · 免费节点 · 实时网络洞察", color = TextDim, fontSize = 13.sp)

        ConnectCard(state, onToggleConnect)
        ModeSwitcher(state.mode, onMode)
        DualIpCard(state, onRefreshIp)
        SpeedCard(state)
        FluctuationCard(state)
        ScrapeCard(state, onScrape, onImport, onCustomUrl)
        NodeList(state, onSelectNode)
        state.error?.let { Text(it, color = Color(0xFFFF6B8A), fontSize = 12.sp) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ConnectCard(state: HomeUiState, onToggleConnect: () -> Unit) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(if (state.connected) "已连接" else if (state.connecting) "正在连接…" else "未连接", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(state.selectedNode ?: "尚未选择节点", color = TextDim, fontSize = 12.sp)
            }
            Button(
                onClick = onToggleConnect,
                colors = ButtonDefaults.buttonColors(containerColor = if (state.connected) Color(0xFF1B3A36) else Emerald),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (state.connecting) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Obsidian, strokeWidth = 2.dp)
                } else {
                    Text(if (state.connected) "断开" else "连接", color = if (state.connected) Mint else Obsidian)
                }
            }
        }
    }
}

@Composable
private fun ModeSwitcher(mode: ClashMode, onMode: (ClashMode) -> Unit) {
    GlassCard {
        Text("代理模式", color = TextDim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PanelAlt)
                .padding(4.dp),
        ) {
            ClashMode.entries.forEach { item ->
                val selected = item == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Emerald else Color.Transparent)
                        .clickable { onMode(item) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(item.label, color = if (selected) Obsidian else TextMain, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DualIpCard(state: HomeUiState, onRefreshIp: () -> Unit) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("实时 IP 对比", color = TextMain, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                if (state.ipRefreshing) "刷新中…" else "刷新",
                color = Cyan,
                modifier = Modifier.clickable(onClick = onRefreshIp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IpPane("真实 IP", state.realIp, "直连探测", Modifier.weight(1f))
            IpPane(
                "落地 IP",
                state.exitIp,
                if (state.connected) "经本地代理 127.0.0.1:7890" else "未连接 · 暂无落地 IP",
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun IpPane(title: String, info: IpInfo?, hint: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(PanelAlt)
            .padding(10.dp),
    ) {
        Text(title, color = Emerald, fontSize = 12.sp)
        Text(info?.ip ?: "—", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(
            if (info != null) "${info.flagEmoji} ${info.summary.ifBlank { hint }}" else hint,
            color = TextDim,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun SpeedCard(state: HomeUiState) {
    GlassCard {
        Text("实时网速", color = TextMain, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("↓ 下载", color = TextDim, fontSize = 12.sp)
                Text(SpeedFormatter.formatSpeed(state.speed.downBps), color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("↑ 上传", color = TextDim, fontSize = 12.sp)
                Text(SpeedFormatter.formatSpeed(state.speed.upBps), color = Emerald, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "本次会话  ↓ ${SpeedFormatter.formatBytes(state.speed.sessionRx)}   ↑ ${SpeedFormatter.formatBytes(state.speed.sessionTx)}",
            color = TextDim,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun FluctuationCard(state: HomeUiState) {
    val snap = state.fluctuation
    GlassCard {
        Text("网络环境波动", color = TextMain, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Metric("延迟", "${snap.rttMs} ms")
            Metric("抖动", "${snap.jitterMs} ms")
            Metric("丢包", String.format("%.1f%%", snap.lossPercent))
            Metric("稳定度", snap.stability)
        }
        Spacer(Modifier.height(10.dp))
        WaveformChart(snap.samples.map { it ?: 0 })
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TextDim, fontSize = 11.sp)
        Text(value, color = Mint, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
fun WaveformChart(samples: List<Int>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF071016)),
    ) {
        val data = if (samples.isEmpty()) listOf(0) else samples
        val max = (data.maxOrNull() ?: 1).coerceAtLeast(40).toFloat()
        val step = if (data.size <= 1) size.width else size.width / (data.size - 1).coerceAtLeast(1)
        val path = Path()
        data.forEachIndexed { index, value ->
            val x = index * step
            val y = size.height - (value / max) * (size.height * 0.82f) - 8f
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = Color(0x5522F0C8), style = Stroke(width = 10f, cap = StrokeCap.Round))
        drawPath(path, color = Emerald, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        data.forEachIndexed { index, value ->
            val x = index * step
            val y = size.height - (value / max) * (size.height * 0.82f) - 8f
            drawCircle(Cyan, radius = 3.2f, center = Offset(x, y))
        }
    }
}

@Composable
private fun ScrapeCard(
    state: HomeUiState,
    onScrape: () -> Unit,
    onImport: () -> Unit,
    onCustomUrl: (String) -> Unit,
) {
    GlassCard {
        Text("免费节点", color = TextMain, fontWeight = FontWeight.SemiBold)
        Text(state.scrapeMessage, color = TextDim, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onScrape,
            enabled = !state.scraping,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Emerald),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(if (state.scraping) "正在抓取…" else "免费抓取节点", color = Obsidian, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.customUrl,
            onValueChange = onCustomUrl,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("自定义 Clash / Base64 订阅") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Cyan,
                unfocusedBorderColor = PanelAlt,
                focusedTextColor = TextMain,
                unfocusedTextColor = TextMain,
                focusedLabelColor = Cyan,
                unfocusedLabelColor = TextDim,
            ),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onImport,
            enabled = !state.scraping && state.customUrl.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = PanelAlt),
        ) {
            Text("导入订阅", color = Mint)
        }
    }
}

@Composable
private fun NodeList(state: HomeUiState, onSelectNode: (String) -> Unit) {
    GlassCard {
        Text("最快节点", color = TextMain, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        if (state.nodes.isEmpty()) {
            Text("暂无节点，请先抓取", color = TextDim, fontSize = 12.sp)
        } else {
            state.nodes.forEach { node ->
                val selected = node.name == state.selectedNode
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Color(0x3322F0C8) else Color.Transparent)
                        .clickable { onSelectNode(node.name) }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (selected) Emerald else TextDim),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(node.name, color = TextMain, fontSize = 13.sp)
                        Text("${node.type} · ${node.server}:${node.port}", color = TextDim, fontSize = 11.sp)
                    }
                    Text(node.latencyMs?.let { "$it ms" } ?: "—", color = Cyan, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel.copy(alpha = 0.92f))
            .border(1.dp, Color(0x3322F0C8), RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        content()
    }
}
