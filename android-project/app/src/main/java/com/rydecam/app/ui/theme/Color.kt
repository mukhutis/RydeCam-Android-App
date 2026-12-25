package com.rydecam.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

val RydeCamBlack = Color(0xFF0A0A0C)
val RydeCamNightBlack = Color(0xFF050507)
val RydeCamSurface = Color(0xFF141419)
val RydeCamNightSurface = Color(0xFF120F0A)
val RydeCamSurfaceElevated = Color(0xFF1F2028)
val RecRed = Color(0xFFFF2A2A)
val SpeedometerGreen = Color(0xFF00FF66)
val AccentAmber = Color(0xFFFFB800)
val HudCyan = Color(0xFF00E5FF)
val TextMuted = Color(0xFF8E8E93)

val RydeCamDayColorScheme = darkColorScheme(
    primary = RecRed,
    secondary = HudCyan,
    tertiary = SpeedometerGreen,
    background = RydeCamBlack,
    surface = RydeCamSurface,
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White
)

val RydeCamNightColorScheme = darkColorScheme(
    primary = RecRed,
    secondary = AccentAmber,
    tertiary = AccentAmber,
    background = RydeCamNightBlack,
    surface = RydeCamNightSurface,
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = Color(0xFFFFF0C8),
    onSurface = Color(0xFFFFE6A8)
)

val RydeCamColorScheme = RydeCamDayColorScheme
