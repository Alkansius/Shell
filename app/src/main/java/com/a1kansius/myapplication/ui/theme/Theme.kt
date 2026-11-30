package com.a1kansius.myapplication.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val N9ColorScheme = darkColorScheme(
    primary = Color(0xFF00A2E8),
    secondary = Color(0xFF333333),
    tertiary = Color(0xFF666666),
    background = Color(0xFF000000),
    surface = Color(0xFF141414),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color.White,
    onSurface = Color.White
)

@Composable
fun ShellTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = N9ColorScheme,
        typography = Typography,
        content = content
    )
}