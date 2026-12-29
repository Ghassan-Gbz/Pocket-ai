package com.gbz.pocketscan.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val Teal = Color(0xFF14B8A6)
val TealDark = Color(0xFF0D9488)
val Cyan = Color(0xFF22D3EE)
val Danger = Color(0xFFEF4444)

val DarkBackground = Color(0xFF0B0F14)
val DarkSurface = Color(0xFF141B24)
val DarkElevated = Color(0xFF192330)
val DarkBorder = Color(0xFF232D3B)
val DarkText = Color(0xFFF3F6FA)
val DarkTextSecondary = Color(0xFF8FA0B5)

val LightBackground = Color(0xFFF8FAFC)
val LightSurface = Color(0xFFFFFFFF)
val LightText = Color(0xFF0F172A)
val LightTextSecondary = Color(0xFF64748B)
val LightBorder = Color(0xFFE2E8F0)

val PocketDarkColors = darkColorScheme(
    primary = Teal,
    onPrimary = Color(0xFF042F2B),
    primaryContainer = Color(0xFF0F3D3A),
    onPrimaryContainer = Color(0xFFB8F3EC),
    secondary = Cyan,
    onSecondary = Color(0xFF03242B),
    secondaryContainer = Color(0xFF123A44),
    onSecondaryContainer = Color(0xFFC4F3FC),
    tertiary = Cyan,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = Color(0xFF10161E),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkElevated,
    surfaceContainerHighest = Color(0xFF212E3E),
    outline = Color(0xFF3A4757),
    outlineVariant = DarkBorder,
    error = Danger,
    onError = Color.White,
    errorContainer = Color(0xFF451A1A),
    onErrorContainer = Color(0xFFFECACA),
    scrim = Color.Black
)

val PocketLightColors = lightColorScheme(
    primary = TealDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCF5F0),
    onPrimaryContainer = Color(0xFF053B36),
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFF3FA),
    onSecondaryContainer = Color(0xFF053541),
    tertiary = Color(0xFF0891B2),
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = LightSurface,
    surfaceContainerHigh = Color(0xFFF1F5F9),
    surfaceContainerHighest = Color(0xFFE8EEF4),
    outline = Color(0xFF94A3B8),
    outlineVariant = LightBorder,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)
