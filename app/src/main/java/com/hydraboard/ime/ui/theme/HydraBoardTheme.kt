package com.hydraboard.ime.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.hydraboard.ime.model.HydraThemeMode

@Immutable
data class HydraKeyboardColors(
    val canvas: Color,
    val letterKeySurface: Color,
    val letterKeyPressed: Color,
    val modifierKeySurface: Color,
    val modifierKeyPressed: Color,
    val accentPillSurface: Color,
    val accentPillContent: Color,
    val keyLabel: Color,
    val keyHint: Color,
    val stripDivider: Color,
    val popupSurface: Color,
    val popupBorder: Color,
)

val SoftDarkKeyboardColors = HydraKeyboardColors(
    canvas = Color(0xFF14151B),
    letterKeySurface = Color(0xFF2A2C36),
    letterKeyPressed = Color(0xFF3A3D4D),
    modifierKeySurface = Color(0xFF3B3F54),
    modifierKeyPressed = Color(0xFF4D526E),
    accentPillSurface = Color(0xFFB8C4FF),
    accentPillContent = Color(0xFF141829),
    keyLabel = Color(0xFFECEEF8),
    keyHint = Color(0xFF9EA4BA),
    stripDivider = Color(0xFF2D303D),
    popupSurface = Color(0xFF232633),
    popupBorder = Color(0xFF444A64),
)

val SoftLightKeyboardColors = HydraKeyboardColors(
    canvas = Color(0xFFECEFF5),
    letterKeySurface = Color(0xFFFFFFFF),
    letterKeyPressed = Color(0xFFE1E6F2),
    modifierKeySurface = Color(0xFFD8DFEE),
    modifierKeyPressed = Color(0xFFC5CFE6),
    accentPillSurface = Color(0xFF3B5CCC),
    accentPillContent = Color(0xFFFFFFFF),
    keyLabel = Color(0xFF191C26),
    keyHint = Color(0xFF646C82),
    stripDivider = Color(0xFFD0D6E4),
    popupSurface = Color(0xFFF7F9FC),
    popupBorder = Color(0xFFC2CBE0),
)

val LocalHydraKeyboardColors = staticCompositionLocalOf { SoftDarkKeyboardColors }

private val HydraDarkMaterialScheme = darkColorScheme(
    primary = Color(0xFFB8C4FF),
    onPrimary = Color(0xFF141829),
    surface = Color(0xFF14151B),
    surfaceVariant = Color(0xFF232633),
    onSurface = Color(0xFFECEEF8),
    onSurfaceVariant = Color(0xFF9EA4BA),
    outlineVariant = Color(0xFF343849),
)

private val HydraLightMaterialScheme = lightColorScheme(
    primary = Color(0xFF3B5CCC),
    onPrimary = Color(0xFFFFFFFF),
    surface = Color(0xFFF4F6FA),
    surfaceVariant = Color(0xFFE4E9F4),
    onSurface = Color(0xFF191C26),
    onSurfaceVariant = Color(0xFF5A6278),
    outlineVariant = Color(0xFFCBD3E3),
)

@Composable
fun HydraBoardTheme(
    themeMode: HydraThemeMode,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        HydraThemeMode.SOFT_DARK -> true
        HydraThemeMode.SOFT_LIGHT -> false
        HydraThemeMode.SYSTEM, HydraThemeMode.MATERIAL_YOU -> systemDark
    }

    val context = LocalContext.current
    val colorScheme = when {
        themeMode == HydraThemeMode.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> HydraDarkMaterialScheme
        else -> HydraLightMaterialScheme
    }

    val keyboardColors = if (themeMode == HydraThemeMode.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        HydraKeyboardColors(
            canvas = colorScheme.surface,
            letterKeySurface = colorScheme.surfaceVariant,
            letterKeyPressed = colorScheme.secondaryContainer,
            modifierKeySurface = colorScheme.secondaryContainer,
            modifierKeyPressed = colorScheme.primaryContainer,
            accentPillSurface = colorScheme.primary,
            accentPillContent = colorScheme.onPrimary,
            keyLabel = colorScheme.onSurface,
            keyHint = colorScheme.onSurfaceVariant,
            stripDivider = colorScheme.outlineVariant,
            popupSurface = colorScheme.surfaceVariant,
            popupBorder = colorScheme.outlineVariant,
        )
    } else if (useDark) {
        SoftDarkKeyboardColors
    } else {
        SoftLightKeyboardColors
    }

    CompositionLocalProvider(LocalHydraKeyboardColors provides keyboardColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
