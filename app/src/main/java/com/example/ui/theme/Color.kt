package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Neutral surface palette (Light, Dark, and AMOLED Pure Black).
 * Every M3 surfaceContainer* role maps to these calm neutral tones
 * so Material 3's default lilac/purple tint never leaks into dialogs,
 * menus, bottom bars, or cards.
 */
object NeutralLight {
    val Background = Color(0xFFF6F7FB)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceVariant = Color(0xFFEEF1F6)
    val OnSurface = Color(0xFF0F172A)
    val OnSurfaceVariant = Color(0xFF475569)
    val Outline = Color(0xFFCBD5E1)
    val OutlineVariant = Color(0xFFE2E8F0)

    val SurfaceContainerLowest = Color(0xFFFFFFFF)
    val SurfaceContainerLow = Color(0xFFF9FAFD)
    val SurfaceContainer = Color(0xFFF1F4F9)
    val SurfaceContainerHigh = Color(0xFFE9EDF5)
    val SurfaceContainerHighest = Color(0xFFE0E6F0)
}

object NeutralDark {
    val Background = Color(0xFF0D1117)
    val Surface = Color(0xFF141922)
    val SurfaceVariant = Color(0xFF1E2633)
    val OnSurface = Color(0xFFF1F5F9)
    val OnSurfaceVariant = Color(0xFF94A3B8)
    val Outline = Color(0xFF334155)
    val OutlineVariant = Color(0xFF232C3B)

    val SurfaceContainerLowest = Color(0xFF090C11)
    val SurfaceContainerLow = Color(0xFF121720)
    val SurfaceContainer = Color(0xFF171D28)
    val SurfaceContainerHigh = Color(0xFF1E2633)
    val SurfaceContainerHighest = Color(0xFF273142)
}

object NeutralAmoled {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF07080A)
    val SurfaceVariant = Color(0xFF14161B)
    val OnSurface = Color(0xFFF8FAFC)
    val OnSurfaceVariant = Color(0xFFA1A8B3)
    val Outline = Color(0xFF272B33)
    val OutlineVariant = Color(0xFF1A1D23)

    val SurfaceContainerLowest = Color(0xFF000000)
    val SurfaceContainerLow = Color(0xFF0A0B0E)
    val SurfaceContainer = Color(0xFF101216)
    val SurfaceContainerHigh = Color(0xFF171A20)
    val SurfaceContainerHighest = Color(0xFF20242C)
}

// Semantic status colors
val ErrorLight = Color(0xFFDC2626)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFEE2E2)
val OnErrorContainerLight = Color(0xFF991B1B)

val ErrorDark = Color(0xFFF87171)
val OnErrorDark = Color(0xFF2B0A0A)
val ErrorContainerDark = Color(0xFF7F1D1D)
val OnErrorContainerDark = Color(0xFFFEE2E2)

val AmberFolderTint = Color(0xFFF59E0B)
val SuccessGreenTint = Color(0xFF16A34A)

/**
 * Accent color bundle used by the 6 + 1 Dynamic theme scheme.
 */
data class AccentPalette(
    val primaryLight: Color,
    val onPrimaryLight: Color,
    val primaryContainerLight: Color,
    val onPrimaryContainerLight: Color,
    val secondaryLight: Color,
    val secondaryContainerLight: Color,
    val onSecondaryContainerLight: Color,

    val primaryDark: Color,
    val onPrimaryDark: Color,
    val primaryContainerDark: Color,
    val onPrimaryContainerDark: Color,
    val secondaryDark: Color,
    val secondaryContainerDark: Color,
    val onSecondaryContainerDark: Color,

    val swatchPrimary: Color,
    val swatchSecondary: Color
)

object AccentPalettes {
    val Blue = AccentPalette(
        primaryLight = Color(0xFF1D4ED8),
        onPrimaryLight = Color(0xFFFFFFFF),
        primaryContainerLight = Color(0xFFDBEAFE),
        onPrimaryContainerLight = Color(0xFF1E3A8A),
        secondaryLight = Color(0xFF3B82F6),
        secondaryContainerLight = Color(0xFFE0ECFF),
        onSecondaryContainerLight = Color(0xFF1E40AF),
        primaryDark = Color(0xFF60A5FA),
        onPrimaryDark = Color(0xFF0A192F),
        primaryContainerDark = Color(0xFF1E3A8A),
        onPrimaryContainerDark = Color(0xFFDBEAFE),
        secondaryDark = Color(0xFF93C5FD),
        secondaryContainerDark = Color(0xFF172B4D),
        onSecondaryContainerDark = Color(0xFFBFDBFE),
        swatchPrimary = Color(0xFF2563EB),
        swatchSecondary = Color(0xFF93C5FD)
    )

    val Teal = AccentPalette(
        primaryLight = Color(0xFF0F766E),
        onPrimaryLight = Color(0xFFFFFFFF),
        primaryContainerLight = Color(0xFFCCFBF1),
        onPrimaryContainerLight = Color(0xFF115E59),
        secondaryLight = Color(0xFF14B8A6),
        secondaryContainerLight = Color(0xFFD5F5F0),
        onSecondaryContainerLight = Color(0xFF134E4A),
        primaryDark = Color(0xFF2DD4BF),
        onPrimaryDark = Color(0xFF042F2E),
        primaryContainerDark = Color(0xFF115E59),
        onPrimaryContainerDark = Color(0xFFCCFBF1),
        secondaryDark = Color(0xFF5EEAD4),
        secondaryContainerDark = Color(0xFF0F3D3A),
        onSecondaryContainerDark = Color(0xFF99F6E4),
        swatchPrimary = Color(0xFF0D9488),
        swatchSecondary = Color(0xFF5EEAD4)
    )

    val Green = AccentPalette(
        primaryLight = Color(0xFF15803D),
        onPrimaryLight = Color(0xFFFFFFFF),
        primaryContainerLight = Color(0xFFDCFCE7),
        onPrimaryContainerLight = Color(0xFF14532D),
        secondaryLight = Color(0xFF22C55E),
        secondaryContainerLight = Color(0xFFDDF5E4),
        onSecondaryContainerLight = Color(0xFF166534),
        primaryDark = Color(0xFF4ADE80),
        onPrimaryDark = Color(0xFF052E16),
        primaryContainerDark = Color(0xFF166534),
        onPrimaryContainerDark = Color(0xFFDCFCE7),
        secondaryDark = Color(0xFF86EFAC),
        secondaryContainerDark = Color(0xFF123B22),
        onSecondaryContainerDark = Color(0xFFBBF7D0),
        swatchPrimary = Color(0xFF16A34A),
        swatchSecondary = Color(0xFF86EFAC)
    )

    val Purple = AccentPalette(
        primaryLight = Color(0xFF6D28D9),
        onPrimaryLight = Color(0xFFFFFFFF),
        primaryContainerLight = Color(0xFFEDE9FE),
        onPrimaryContainerLight = Color(0xFF4C1D95),
        secondaryLight = Color(0xFF8B5CF6),
        secondaryContainerLight = Color(0xFFEBE5FE),
        onSecondaryContainerLight = Color(0xFF5B21B6),
        primaryDark = Color(0xFFA78BFA),
        onPrimaryDark = Color(0xFF1E1038),
        primaryContainerDark = Color(0xFF4C1D95),
        onPrimaryContainerDark = Color(0xFFEDE9FE),
        secondaryDark = Color(0xFFC4B5FD),
        secondaryContainerDark = Color(0xFF2B1C54),
        onSecondaryContainerDark = Color(0xFFDDD6FE),
        swatchPrimary = Color(0xFF7C3AED),
        swatchSecondary = Color(0xFFC4B5FD)
    )

    val Saffron = AccentPalette(
        primaryLight = Color(0xFFC2410C),
        onPrimaryLight = Color(0xFFFFFFFF),
        primaryContainerLight = Color(0xFFFFEDD5),
        onPrimaryContainerLight = Color(0xFF7C2D12),
        secondaryLight = Color(0xFFF97316),
        secondaryContainerLight = Color(0xFFFFE6CC),
        onSecondaryContainerLight = Color(0xFF9A3412),
        primaryDark = Color(0xFFFB923C),
        onPrimaryDark = Color(0xFF331403),
        primaryContainerDark = Color(0xFF9A3412),
        onPrimaryContainerDark = Color(0xFFFFEDD5),
        secondaryDark = Color(0xFFFDBA74),
        secondaryContainerDark = Color(0xFF431E08),
        onSecondaryContainerDark = Color(0xFFFED7AA),
        swatchPrimary = Color(0xFFEA580C),
        swatchSecondary = Color(0xFFFDBA74)
    )

    val Rose = AccentPalette(
        primaryLight = Color(0xFFBE123C),
        onPrimaryLight = Color(0xFFFFFFFF),
        primaryContainerLight = Color(0xFFFFE4E6),
        onPrimaryContainerLight = Color(0xFF881337),
        secondaryLight = Color(0xFFF43F5E),
        secondaryContainerLight = Color(0xFFFDE2E7),
        onSecondaryContainerLight = Color(0xFF9F1239),
        primaryDark = Color(0xFFFB7185),
        onPrimaryDark = Color(0xFF330612),
        primaryContainerDark = Color(0xFF9F1239),
        onPrimaryContainerDark = Color(0xFFFFE4E6),
        secondaryDark = Color(0xFFFDA4AF),
        secondaryContainerDark = Color(0xFF461120),
        onSecondaryContainerDark = Color(0xFFFECDD3),
        swatchPrimary = Color(0xFFE11D48),
        swatchSecondary = Color(0xFFFDA4AF)
    )
}
