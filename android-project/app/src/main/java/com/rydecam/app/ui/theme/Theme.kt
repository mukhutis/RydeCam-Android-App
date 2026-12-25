package com.rydecam.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf

val LocalIsNightMode = compositionLocalOf { false }

@Composable
fun RydeCamTheme(
    isNightMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (isNightMode) RydeCamNightColorScheme else RydeCamDayColorScheme
    CompositionLocalProvider(LocalIsNightMode provides isNightMode) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography(),
            content = content
        )
    }
}
