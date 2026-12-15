package com.fieldmate.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** FieldMate brand colours: deep field green with warm wheat accents. */
private val Light = lightColorScheme(
    primary = Color(0xFF1E7A3C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB8F0C0),
    onPrimaryContainer = Color(0xFF00210B),
    secondary = Color(0xFF8A6D1F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7A6),
    onSecondaryContainer = Color(0xFF2B2000),
    tertiary = Color(0xFF00696E),
    background = Color(0xFFF7FAF4),
    surface = Color(0xFFF7FAF4),
    surfaceVariant = Color(0xFFDDE5D9),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF8DD99A),
    onPrimary = Color(0xFF003916),
    primaryContainer = Color(0xFF005225),
    onPrimaryContainer = Color(0xFFB8F0C0),
    secondary = Color(0xFFE5C46F),
    onSecondary = Color(0xFF473600),
    secondaryContainer = Color(0xFF654F00),
    onSecondaryContainer = Color(0xFFFFE7A6),
    tertiary = Color(0xFF4FD8DE),
    background = Color(0xFF101510),
    surface = Color(0xFF101510),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun FieldMateTheme(mode: com.fieldmate.app.data.ThemeMode = com.fieldmate.app.data.ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        com.fieldmate.app.data.ThemeMode.SYSTEM -> isSystemInDarkTheme()
        com.fieldmate.app.data.ThemeMode.LIGHT -> false
        com.fieldmate.app.data.ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = AppShapes, content = content)
}
