package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * Centralized frosted-glass surface styling for dialogs, floating controls,
 * and sheets across Light, Dark, and AMOLED Pure Black themes.
 */
object VmGlass {
    fun isDark(scheme: ColorScheme): Boolean = scheme.background.luminance() < 0.5f

    fun surfaceColor(scheme: ColorScheme, isElevated: Boolean = true): Color {
        val alpha = when {
            isDark(scheme) && isElevated -> 0.90f
            isDark(scheme) -> 0.93f
            isElevated -> 0.94f
            else -> 0.96f
        }
        return scheme.surfaceContainerHigh.copy(alpha = alpha)
    }

    fun borderStroke(scheme: ColorScheme, widthDp: Float = 0.8f): BorderStroke {
        val edgeColor = if (isDark(scheme)) {
            Color.White.copy(alpha = 0.14f)
        } else {
            scheme.outline.copy(alpha = 0.42f)
        }
        return BorderStroke(widthDp.dp, edgeColor)
    }
}
