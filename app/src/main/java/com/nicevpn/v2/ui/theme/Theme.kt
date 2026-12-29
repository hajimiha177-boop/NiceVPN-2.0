package com.nicevpn.v2.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Obsidian = Color(0xFF05080C)
val Panel = Color(0xFF0C141C)
val PanelAlt = Color(0xFF12202A)
val Emerald = Color(0xFF22F0C8)
val Cyan = Color(0xFF3DDCFF)
val Mint = Color(0xFF7AFFE0)
val Danger = Color(0xFFFF6B8A)
val TextMain = Color(0xFFE8F7F4)
val TextDim = Color(0xFF8AA8A4)

private val Scheme = darkColorScheme(
    primary = Emerald,
    secondary = Cyan,
    background = Obsidian,
    surface = Panel,
    onPrimary = Color(0xFF04221C),
    onBackground = TextMain,
    onSurface = TextMain,
    error = Danger,
)

@Composable
fun NiceVpnTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        content = content,
    )
}
