package com.mori.downloader.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.mori.downloader.data.model.AppSettings
import com.mori.downloader.data.model.SkinManifest
import kotlinx.serialization.json.Json

val LocalAppSettings = staticCompositionLocalOf { AppSettings() }
val LocalActiveSkin = staticCompositionLocalOf { SkinManifest() }

private val skinJsonParser = Json { ignoreUnknownKeys = true }

@Composable
fun MoriTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit,
) {
    val activeSkin = remember(settings.activeSkinId, settings.activeSkinJson) {
        if (settings.activeSkinJson.isBlank()) {
            SkinManifest(id = settings.activeSkinId.ifBlank { "default" })
        } else {
            runCatching { skinJsonParser.decodeFromString<SkinManifest>(settings.activeSkinJson) }
                .getOrElse { SkinManifest() }
        }
    }

    val colorScheme = remember(activeSkin, settings.darkMode) {
        activeSkin.toColorScheme(settings.darkMode)
    }

    val r = settings.cornerStyle.dpValue.dp
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((r * 0.5f).coerceAtLeast(2.dp)),
        small = RoundedCornerShape((r * 0.75f).coerceAtLeast(4.dp)),
        medium = RoundedCornerShape(r),
        large = RoundedCornerShape((r * 1.4f).coerceAtMost(28.dp)),
        extraLarge = RoundedCornerShape((r * 1.8f).coerceAtMost(32.dp)),
    )
    val typography = buildMoriTypography(settings.appFont, settings.textSize.scale)

    CompositionLocalProvider(
        LocalAppSettings provides settings,
        LocalActiveSkin provides activeSkin,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            typography = typography,
            content = content,
        )
    }
}

@Composable
fun AlisaTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit,
) = MoriTheme(settings = settings, content = content)
