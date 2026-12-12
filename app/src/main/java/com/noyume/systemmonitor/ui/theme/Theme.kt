package com.noyume.systemmonitor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NoYumeColors = darkColorScheme(
    primary = Color(0xFF00FFCC),
    onPrimary = Color.Black,
    background = Color.Black,
    onBackground = Color(0xFFE0E0E0),
    surface = Color.Black,
    onSurface = Color(0xFFE0E0E0),
)

@Composable
fun NoYumeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NoYumeColors,
        content = content
    )
}
