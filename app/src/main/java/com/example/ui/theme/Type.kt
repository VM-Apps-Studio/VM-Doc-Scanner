package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * Bilingual & Multi-Script Typography Lock (Modern Android UI Engine v2.0).
 *
 * Every Material 3 typography slot disables legacy font padding and locks
 * centered line-height trim so English and Devanagari (Hindi) share identical
 * vertical metrics with zero clipping or layout jump on language switch.
 */
private val BilingualPlatformStyle = PlatformTextStyle(includeFontPadding = false)

private val BilingualLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

private fun lockedStyle(
    fontSize: Int,
    lineHeight: Int,
    fontWeight: FontWeight = FontWeight.Normal,
    letterSpacing: Float = 0f
) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = fontWeight,
    fontSize = fontSize.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing.sp,
    platformStyle = BilingualPlatformStyle,
    lineHeightStyle = BilingualLineHeightStyle
)

val Typography = Typography(
    displayLarge = lockedStyle(fontSize = 40, lineHeight = 48, fontWeight = FontWeight.Bold, letterSpacing = -0.25f),
    displayMedium = lockedStyle(fontSize = 34, lineHeight = 42, fontWeight = FontWeight.Bold),
    displaySmall = lockedStyle(fontSize = 28, lineHeight = 36, fontWeight = FontWeight.SemiBold),

    headlineLarge = lockedStyle(fontSize = 26, lineHeight = 34, fontWeight = FontWeight.SemiBold),
    headlineMedium = lockedStyle(fontSize = 22, lineHeight = 30, fontWeight = FontWeight.SemiBold),
    headlineSmall = lockedStyle(fontSize = 20, lineHeight = 28, fontWeight = FontWeight.SemiBold),

    titleLarge = lockedStyle(fontSize = 19, lineHeight = 26, fontWeight = FontWeight.SemiBold),
    titleMedium = lockedStyle(fontSize = 16, lineHeight = 24, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1f),
    titleSmall = lockedStyle(fontSize = 14, lineHeight = 20, fontWeight = FontWeight.Medium, letterSpacing = 0.1f),

    bodyLarge = lockedStyle(fontSize = 15, lineHeight = 22, fontWeight = FontWeight.Normal, letterSpacing = 0.15f),
    bodyMedium = lockedStyle(fontSize = 14, lineHeight = 20, fontWeight = FontWeight.Normal, letterSpacing = 0.15f),
    bodySmall = lockedStyle(fontSize = 12, lineHeight = 18, fontWeight = FontWeight.Normal, letterSpacing = 0.2f),

    labelLarge = lockedStyle(fontSize = 14, lineHeight = 20, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1f),
    labelMedium = lockedStyle(fontSize = 12, lineHeight = 16, fontWeight = FontWeight.Medium, letterSpacing = 0.25f),
    labelSmall = lockedStyle(fontSize = 11, lineHeight = 15, fontWeight = FontWeight.Medium, letterSpacing = 0.3f)
)
