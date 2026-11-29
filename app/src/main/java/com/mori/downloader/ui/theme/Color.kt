package com.mori.downloader.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.mori.downloader.data.model.SkinManifest
import com.mori.downloader.data.model.SkinPaletteSpec

// Alisa Light Palette — Sakura Cream & Rose Crimson
val AlisaLightBg = Color(0xFFFFF9FB)
val AlisaLightSurface = Color(0xFFFFF1F5)
val AlisaLightSurfaceVariant = Color(0xFFFCE7F3)
val AlisaLightPrimary = Color(0xFFE11D48)
val AlisaLightOnPrimary = Color(0xFFFFFFFF)
val AlisaLightOnBg = Color(0xFF1F1218)
val AlisaLightSecondary = Color(0xFF7C5266)
val AlisaLightOutline = Color(0x1F1F1218)
val AlisaLightError = Color(0xFFB91C1C)

// Alisa Dark Palette — Velvet Obsidian & Sakura Rose
val AlisaDarkBg = Color(0xFF141115)
val AlisaDarkSurface = Color(0xFF1F1A20)
val AlisaDarkSurfaceVariant = Color(0xFF2B222C)
val AlisaDarkPrimary = Color(0xFFFB7185)
val AlisaDarkOnPrimary = Color(0xFF1C0D14)
val AlisaDarkOnBg = Color(0xFFFCE7F3)
val AlisaDarkSecondary = Color(0xFFD1A9BA)
val AlisaDarkOutline = Color(0x22FCE7F3)
val AlisaDarkError = Color(0xFFF87171)

val MoriSuccess = Color(0xFF15803D)
val MoriWarning = Color(0xFFD97706)
val AlisaSuccess = MoriSuccess
val AlisaWarning = MoriWarning

val AlisaLightColorScheme = lightColorScheme(
    primary = AlisaLightPrimary,
    onPrimary = AlisaLightOnPrimary,
    primaryContainer = AlisaLightSurfaceVariant,
    onPrimaryContainer = AlisaLightOnBg,
    secondary = AlisaLightSecondary,
    onSecondary = AlisaLightOnPrimary,
    secondaryContainer = AlisaLightSurface,
    onSecondaryContainer = AlisaLightOnBg,
    tertiary = Color(0xFFEC4899),
    onTertiary = Color.White,
    background = AlisaLightBg,
    onBackground = AlisaLightOnBg,
    surface = AlisaLightSurface,
    onSurface = AlisaLightOnBg,
    surfaceVariant = AlisaLightSurfaceVariant,
    onSurfaceVariant = AlisaLightSecondary,
    outline = AlisaLightOutline,
    outlineVariant = Color(0x141F1218),
    error = AlisaLightError,
    onError = Color.White,
)

val AlisaDarkColorScheme = darkColorScheme(
    primary = AlisaDarkPrimary,
    onPrimary = AlisaDarkOnPrimary,
    primaryContainer = AlisaDarkSurfaceVariant,
    onPrimaryContainer = AlisaDarkOnBg,
    secondary = AlisaDarkSecondary,
    onSecondary = AlisaDarkOnPrimary,
    secondaryContainer = AlisaDarkSurface,
    onSecondaryContainer = AlisaDarkOnBg,
    tertiary = Color(0xFFF472B6),
    onTertiary = AlisaDarkOnPrimary,
    background = AlisaDarkBg,
    onBackground = AlisaDarkOnBg,
    surface = AlisaDarkSurface,
    onSurface = AlisaDarkOnBg,
    surfaceVariant = AlisaDarkSurfaceVariant,
    onSurfaceVariant = AlisaDarkSecondary,
    outline = AlisaDarkOutline,
    outlineVariant = Color(0x14FCE7F3),
    error = AlisaDarkError,
    onError = Color(0xFF1C0D14),
)

fun parseHexColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLongOrNull(16) ?: return fallback
    return when (clean.length) {
        6 -> Color((0xFF000000L or parsed))
        8 -> Color(parsed)
        else -> fallback
    }
}

fun SkinManifest.toColorScheme(darkMode: Boolean): ColorScheme {
    if (id == "default") {
        return if (darkMode) AlisaDarkColorScheme else AlisaLightColorScheme
    }
    val spec: SkinPaletteSpec = if (darkMode) dark else light
    val base = if (darkMode) AlisaDarkColorScheme else AlisaLightColorScheme
    val primary = parseHexColor(spec.primary, base.primary)
    val onPrimary = parseHexColor(spec.onPrimary, base.onPrimary)
    val background = parseHexColor(spec.background, base.background)
    val surface = parseHexColor(spec.surface, base.surface)
    val surfaceVariant = parseHexColor(spec.surfaceVariant, base.surfaceVariant)
    val onBackground = parseHexColor(spec.onBackground, base.onBackground)
    val secondary = parseHexColor(spec.secondary, base.secondary)
    val accent = parseHexColor(spec.accent, base.tertiary)

    return if (darkMode) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = surfaceVariant,
            onPrimaryContainer = onBackground,
            secondary = secondary,
            onSecondary = onPrimary,
            secondaryContainer = surface,
            onSecondaryContainer = onBackground,
            tertiary = accent,
            onTertiary = onPrimary,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onBackground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = secondary,
            outline = onBackground.copy(alpha = 0.16f),
            outlineVariant = onBackground.copy(alpha = 0.08f),
            error = AlisaDarkError,
            onError = Color(0xFF1C0D14),
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = surfaceVariant,
            onPrimaryContainer = onBackground,
            secondary = secondary,
            onSecondary = onPrimary,
            secondaryContainer = surface,
            onSecondaryContainer = onBackground,
            tertiary = accent,
            onTertiary = Color.White,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onBackground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = secondary,
            outline = onBackground.copy(alpha = 0.14f),
            outlineVariant = onBackground.copy(alpha = 0.08f),
            error = AlisaLightError,
            onError = Color.White,
        )
    }
}
