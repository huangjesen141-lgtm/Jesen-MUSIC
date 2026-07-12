package com.mineradio.android.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MineradioDark: ColorScheme = darkColorScheme(
    primary = Color(0xFF00F5D4),
    secondary = Color(0xFFFFF0B8),
    tertiary = Color(0xFF8FE9FF),
    background = Color.Black,
    surface = Color(0xFF080A0D),
    onPrimary = Color.Black,
    onSecondary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
)

@Composable
fun MineradioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MineradioDark,
        content = content,
    )
}
