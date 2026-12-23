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
    val letterKeyBevel: Color,
    val modifierKeySurface: Color,
    val modifierKeyPressed: Color,
    val accentPillSurface: Color,
    val accentPillContent: Color,
    val keyLabel: Color,
    val keyHint: Color,
    val stripDivider: Color,
    val popupSurface: Color,
    val popupBorder: Color,
    val popupScrim: Color,
)

val SoftDarkKeyboardColors = HydraKeyboardColors(
    canvas = Color(0xFF171921),
    letterKeySurface = Color(0xFF2D303B),
    letterKeyPressed = Color(0xFF3E4253),
    letterKeyBevel = Color.Transparent,
    modifierKeySurface = Color(0xFF3D4258),
    modifierKeyPressed = Color(0xFF4F5573),
    accentPillSurface = Color(0xFFB8C4FF),
    accentPillContent = Color(0xFF141829),
    keyLabel = Color(0xFFECEEF8),
    keyHint = Color(0xFFA5ACC4),
    stripDivider = Color(0xFF313545),
    popupSurface = Color(0xFF242735),
    popupBorder = Color(0xFF535B7B),
    popupScrim = Color(0x520B0C12),
)

val SoftLightKeyboardColors = HydraKeyboardColors(
    canvas = Color(0xFFECEFF6),
    letterKeySurface = Color(0xFFFFFFFF),
    letterKeyPressed = Color(0xFFE1E6F2),
    letterKeyBevel = Color(0x16000000),
    modifierKeySurface = Color(0xFFD6DEEE),
    modifierKeyPressed = Color(0xFFC3CEE5),
    accentPillSurface = Color(0xFF3B5CCC),
    accentPillContent = Color(0xFFFFFFFF),
    keyLabel = Color(0xFF191C26),
    keyHint = Color(0xFF525A70),
    stripDivider = Color(0xFFCFD6E5),
    popupSurface = Color(0xFFF8FAFD),
    popupBorder = Color(0xFFBCC6DC),
    popupScrim = Color(0x1F141829),
)

val LocalHydraKeyboardColors = staticCompositionLocalOf { SoftDarkKeyboardColors }

private val HydraDarkMaterialScheme = darkColorScheme(
    primary = Color(0xFFB8C4FF),
    onPrimary = Color(0xFF141829),
    surface = Color(0xFF171921),
    surfaceVariant = Color(0xFF242735),
    onSurface = Color(0xFFECEEF8),
    onSurfaceVariant = Color(0xFFA5ACC4),
    outlineVariant = Color(0xFF363A4C),
)

private val HydraLightMaterialScheme = lightColorScheme(
    primary = Color(0xFF3B5CCC),
    onPrimary = Color(0xFFFFFFFF),
    surface = Color(0xFFF4F6FA),
    surfaceVariant = Color(0xFFE4E9F4),
    onSurface = Color(0xFF191C26),
    onSurfaceVariant = Color(0xFF525A70),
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
            letterKeyBevel = if (useDark) Color.Transparent else Color(0x14000000),
            modifierKeySurface = colorScheme.secondaryContainer,
            modifierKeyPressed = colorScheme.primaryContainer,
            accentPillSurface = colorScheme.primary,
            accentPillContent = colorScheme.onPrimary,
            keyLabel = colorScheme.onSurface,
            keyHint = colorScheme.onSurfaceVariant,
            stripDivider = colorScheme.outlineVariant,
            popupSurface = colorScheme.surfaceVariant,
            popupBorder = colorScheme.outlineVariant,
            popupScrim = if (useDark) Color(0x520B0C12) else Color(0x1F141829),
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
