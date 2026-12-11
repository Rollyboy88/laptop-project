package com.rollyboy.laptopkey.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object LaptopKeyColors {
    val Background = Color(0xFF080C23)
    val BackgroundTop = Color(0xFF111438)
    val GlowPurple = Color(0xFF6417C5)
    val TextPrimary = Color(0xFFF5F4FF)
    val TextSecondary = Color(0xFFAEC2ED)
    val PowerBorder = Color(0xFF30CCF0)
    val PowerFill = Color(0xFF0C163B)
    val UnlockTop = Color(0xFFA426DC)
    val UnlockBottom = Color(0xFF4915A2)
    val KeyboardBorder = Color(0xFFC294FC)
    val KeyboardFill = Color(0xFF131642)
    val DeviceCard = Color(0xFF181C4A)
    val DeviceCardBorder = Color(0xFF2B3270)
    val DeviceIconBox = Color(0xFF222866)
    val StatusLocked = Color(0xFFFFBA52)
    val StatusUnlocked = Color(0xFF34D399)
    val StatusOffline = Color(0xFF94A3B8)
    val StatusWaking = Color(0xFF30CCF0)
    val SheetBackground = Color(0xFF0E1234)
}

private val DarkColors = darkColorScheme(
    primary = LaptopKeyColors.UnlockTop,
    secondary = LaptopKeyColors.PowerBorder,
    tertiary = LaptopKeyColors.KeyboardBorder,
    background = LaptopKeyColors.Background,
    surface = LaptopKeyColors.DeviceCard,
    onPrimary = Color.White,
    onSecondary = LaptopKeyColors.Background,
    onBackground = LaptopKeyColors.TextPrimary,
    onSurface = LaptopKeyColors.TextPrimary
)

@Composable
fun LaptopKeyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
