package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * 6 + 1 Dynamic Theme Accent Scheme (Modern Android UI Engine v2.0).
 */
enum class AppAccent(
    val key: String,
    val labelEn: String,
    val labelHi: String,
    val palette: AccentPalette
) {
    DYNAMIC("dynamic", "Dynamic", "डायनामिक", AccentPalettes.Blue),
    BLUE("blue", "Blue", "नीला", AccentPalettes.Blue),
    TEAL("teal", "Teal", "टील", AccentPalettes.Teal),
    GREEN("green", "Green", "हरा", AccentPalettes.Green),
    PURPLE("purple", "Purple", "बैंगनी", AccentPalettes.Purple),
    SAFFRON("saffron", "Saffron", "केसरी", AccentPalettes.Saffron),
    ROSE("rose", "Rose", "गुलाबी", AccentPalettes.Rose);

    companion object {
        fun fromKey(key: String?): AppAccent =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: BLUE
    }
}

private fun buildLightColorScheme(palette: AccentPalette): ColorScheme = lightColorScheme(
    primary = palette.primaryLight,
    onPrimary = palette.onPrimaryLight,
    primaryContainer = palette.primaryContainerLight,
    onPrimaryContainer = palette.onPrimaryContainerLight,
    secondary = palette.secondaryLight,
    secondaryContainer = palette.secondaryContainerLight,
    onSecondaryContainer = palette.onSecondaryContainerLight,
    tertiary = palette.secondaryLight,
    background = NeutralLight.Background,
    onBackground = NeutralLight.OnSurface,
    surface = NeutralLight.Surface,
    onSurface = NeutralLight.OnSurface,
    surfaceVariant = NeutralLight.SurfaceVariant,
    onSurfaceVariant = NeutralLight.OnSurfaceVariant,
    outline = NeutralLight.Outline,
    outlineVariant = NeutralLight.OutlineVariant,
    surfaceContainerLowest = NeutralLight.SurfaceContainerLowest,
    surfaceContainerLow = NeutralLight.SurfaceContainerLow,
    surfaceContainer = NeutralLight.SurfaceContainer,
    surfaceContainerHigh = NeutralLight.SurfaceContainerHigh,
    surfaceContainerHighest = NeutralLight.SurfaceContainerHighest,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private fun buildDarkColorScheme(
    palette: AccentPalette,
    amoledBlack: Boolean
): ColorScheme {
    val bg = if (amoledBlack) NeutralAmoled.Background else NeutralDark.Background
    val sf = if (amoledBlack) NeutralAmoled.Surface else NeutralDark.Surface
    val sfv = if (amoledBlack) NeutralAmoled.SurfaceVariant else NeutralDark.SurfaceVariant
    val onSf = if (amoledBlack) NeutralAmoled.OnSurface else NeutralDark.OnSurface
    val onSfv = if (amoledBlack) NeutralAmoled.OnSurfaceVariant else NeutralDark.OnSurfaceVariant
    val out = if (amoledBlack) NeutralAmoled.Outline else NeutralDark.Outline
    val outV = if (amoledBlack) NeutralAmoled.OutlineVariant else NeutralDark.OutlineVariant
    val cLowest = if (amoledBlack) NeutralAmoled.SurfaceContainerLowest else NeutralDark.SurfaceContainerLowest
    val cLow = if (amoledBlack) NeutralAmoled.SurfaceContainerLow else NeutralDark.SurfaceContainerLow
    val cDef = if (amoledBlack) NeutralAmoled.SurfaceContainer else NeutralDark.SurfaceContainer
    val cHigh = if (amoledBlack) NeutralAmoled.SurfaceContainerHigh else NeutralDark.SurfaceContainerHigh
    val cHighest = if (amoledBlack) NeutralAmoled.SurfaceContainerHighest else NeutralDark.SurfaceContainerHighest

    return darkColorScheme(
        primary = palette.primaryDark,
        onPrimary = palette.onPrimaryDark,
        primaryContainer = palette.primaryContainerDark,
        onPrimaryContainer = palette.onPrimaryContainerDark,
        secondary = palette.secondaryDark,
        secondaryContainer = palette.secondaryContainerDark,
        onSecondaryContainer = palette.onSecondaryContainerDark,
        tertiary = palette.secondaryDark,
        background = bg,
        onBackground = onSf,
        surface = sf,
        onSurface = onSf,
        surfaceVariant = sfv,
        onSurfaceVariant = onSfv,
        outline = out,
        outlineVariant = outV,
        surfaceContainerLowest = cLowest,
        surfaceContainerLow = cLow,
        surfaceContainer = cDef,
        surfaceContainerHigh = cHigh,
        surfaceContainerHighest = cHighest,
        error = ErrorDark,
        onError = OnErrorDark,
        errorContainer = ErrorContainerDark,
        onErrorContainer = OnErrorContainerDark
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: AppAccent = AppAccent.BLUE,
    amoledBlack: Boolean = false,
    dynamicColor: Boolean = accent == AppAccent.DYNAMIC,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            // Keep app neutral surfaceContainer* tokens even under Dynamic accents
            // so dialogs/menus/bars never inherit muddy wallpaper tint leaks.
            if (darkTheme) {
                val cLowest = if (amoledBlack) NeutralAmoled.SurfaceContainerLowest else NeutralDark.SurfaceContainerLowest
                val cLow = if (amoledBlack) NeutralAmoled.SurfaceContainerLow else NeutralDark.SurfaceContainerLow
                val cDef = if (amoledBlack) NeutralAmoled.SurfaceContainer else NeutralDark.SurfaceContainer
                val cHigh = if (amoledBlack) NeutralAmoled.SurfaceContainerHigh else NeutralDark.SurfaceContainerHigh
                val cHighest = if (amoledBlack) NeutralAmoled.SurfaceContainerHighest else NeutralDark.SurfaceContainerHighest
                dynamic.copy(
                    background = if (amoledBlack) NeutralAmoled.Background else NeutralDark.Background,
                    surface = if (amoledBlack) NeutralAmoled.Surface else NeutralDark.Surface,
                    surfaceVariant = if (amoledBlack) NeutralAmoled.SurfaceVariant else NeutralDark.SurfaceVariant,
                    surfaceContainerLowest = cLowest,
                    surfaceContainerLow = cLow,
                    surfaceContainer = cDef,
                    surfaceContainerHigh = cHigh,
                    surfaceContainerHighest = cHighest
                )
            } else {
                dynamic.copy(
                    background = NeutralLight.Background,
                    surface = NeutralLight.Surface,
                    surfaceVariant = NeutralLight.SurfaceVariant,
                    surfaceContainerLowest = NeutralLight.SurfaceContainerLowest,
                    surfaceContainerLow = NeutralLight.SurfaceContainerLow,
                    surfaceContainer = NeutralLight.SurfaceContainer,
                    surfaceContainerHigh = NeutralLight.SurfaceContainerHigh,
                    surfaceContainerHighest = NeutralLight.SurfaceContainerHighest
                )
            }
        }
        darkTheme -> buildDarkColorScheme(accent.palette, amoledBlack)
        else -> buildLightColorScheme(accent.palette)
    }

    MaterialTheme(
        colorScheme = baseScheme,
        typography = Typography,
        content = content
    )
}
