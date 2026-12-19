package com.sagar.prometheus.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF000604)
val Forest = Color(0xFF04170F)
val Emerald = Color(0xFF10E58B)
val Mint = Color(0xFFB4FFDF)
val Cyan = Color(0xFF22E5F0)
val Danger = Color(0xFFFF5A5A)

@Composable
fun PrometheusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Emerald, onPrimary = Ink, secondary = Cyan,
            background = Ink, surface = Forest, onSurface = Mint, onBackground = Mint, error = Danger
        ),
        content = content
    )
}
