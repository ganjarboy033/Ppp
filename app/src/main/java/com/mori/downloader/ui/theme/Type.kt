package com.mori.downloader.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mori.downloader.R
import com.mori.downloader.data.model.AppFontPreset

val InterFontFamily = FontFamily(Font(R.font.inter))
val OutfitFontFamily = FontFamily(Font(R.font.outfit))
val JakartaFontFamily = FontFamily(Font(R.font.plus_jakarta_sans))
val SpaceMonoFontFamily = FontFamily(Font(R.font.space_mono))
val LoraFontFamily = FontFamily(Font(R.font.lora))

fun fontFamilyForPreset(preset: AppFontPreset): FontFamily = when (preset) {
    AppFontPreset.INTER -> InterFontFamily
    AppFontPreset.DISPLAY -> OutfitFontFamily
    AppFontPreset.JAKARTA -> JakartaFontFamily
    AppFontPreset.MONO -> SpaceMonoFontFamily
    AppFontPreset.SERIF -> LoraFontFamily
}

fun buildMoriTypography(preset: AppFontPreset, scale: Float): Typography {
    val family = fontFamilyForPreset(preset)
    val bodyFamily = if (preset == AppFontPreset.DISPLAY || preset == AppFontPreset.SERIF) InterFontFamily else family
    return Typography(
        displaySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = (28 * scale).sp,
            lineHeight = (34 * scale).sp,
            letterSpacing = (-0.5).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = (24 * scale).sp,
            lineHeight = (30 * scale).sp,
            letterSpacing = (-0.3).sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20 * scale).sp,
            lineHeight = (26 * scale).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = (18 * scale).sp,
            lineHeight = (24 * scale).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (15 * scale).sp,
            lineHeight = (20 * scale).sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (15 * scale).sp,
            lineHeight = (22 * scale).sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (13.5f * scale).sp,
            lineHeight = (19 * scale).sp,
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (12 * scale).sp,
            lineHeight = (16 * scale).sp,
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (13.5f * scale).sp,
            lineHeight = (18 * scale).sp,
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (11.5f * scale).sp,
            lineHeight = (15 * scale).sp,
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (10.5f * scale).sp,
            lineHeight = (14 * scale).sp,
        ),
    )
}
