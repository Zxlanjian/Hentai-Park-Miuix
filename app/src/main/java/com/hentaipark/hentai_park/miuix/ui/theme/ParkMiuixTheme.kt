package com.hentaipark.hentai_park.miuix.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.hentaipark.hentai_park.miuix.model.AccentPreset
import com.hentaipark.hentai_park.miuix.model.AppSettingsData
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRenderEffectSupported
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

val LocalGlassEnabled = compositionLocalOf { true }
val LocalBackdrop = compositionLocalOf<LayerBackdrop?> { null }
val LocalDarkTheme = compositionLocalOf { false }

@Composable
fun ParkMiuixTheme(
    settings: AppSettingsData,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (settings.themeMode) {
        1 -> false
        2 -> true
        else -> systemDark
    }

    val preset = AccentPreset.entries.getOrElse(settings.accentColorIndex) { AccentPreset.TERRACOTTA }
    val seedColor = Color(preset.colorLong)

    val controller = remember(
        settings.themeMode,
        settings.useMonet,
        settings.accentColorIndex,
        settings.pureBlackDark,
        isDark,
    ) {
        if (settings.useMonet) {
            val mode = when (settings.themeMode) {
                1 -> ColorSchemeMode.MonetLight
                2 -> ColorSchemeMode.MonetDark
                else -> ColorSchemeMode.MonetSystem
            }
            ThemeController(
                colorSchemeMode = mode,
                keyColor = seedColor,
                isDark = isDark,
            )
        } else {
            val light = parkPureWhiteLightColors(seedColor)
            val dark = parkWarmDarkColors(seedColor, pureBlack = settings.pureBlackDark)
            val mode = when (settings.themeMode) {
                1 -> ColorSchemeMode.Light
                2 -> ColorSchemeMode.Dark
                else -> ColorSchemeMode.System
            }
            ThemeController(
                colorSchemeMode = mode,
                lightColors = light,
                darkColors = dark,
                isDark = isDark,
            )
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
        }
    }

    val glassAvailable = settings.useGlassEffect && isRuntimeShaderSupported()

    MiuixTheme(controller = controller) {
        val effectiveColors = if (settings.useMonet && settings.pureBlackDark && isDark) {
            MiuixTheme.colorScheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color(0xFF0B0B0B),
            )
        } else {
            MiuixTheme.colorScheme
        }

        MiuixTheme(colors = effectiveColors) {
            CompositionLocalProvider(
                LocalGlassEnabled provides glassAvailable,
                LocalDarkTheme provides isDark,
            ) {
                content()
            }
        }
    }
}

@Composable
fun rememberParkBackdrop(enabled: Boolean = LocalGlassEnabled.current): LayerBackdrop? {
    if (!enabled || !isRenderEffectSupported()) return null
    return rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
}

private fun parkPureWhiteLightColors(accent: Color): Colors {
    return lightColorScheme(
        primary = accent,
        onPrimary = Color.White,
        primaryVariant = accent.copy(alpha = 0.85f),
        onPrimaryVariant = Color.White,
        primaryContainer = accent.copy(alpha = 0.14f),
        onPrimaryContainer = accent,
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF1A1A1A),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1A1A1A),
        surfaceContainer = Color(0xFFF6F6F7),
        onSurfaceContainer = Color(0xFF1A1A1A),
        surfaceContainerHigh = Color(0xFFEEEEF0),
        surfaceContainerHighest = Color(0xFFE4E4E7),
        outline = Color(0xFF8A8A8E),
        dividerLine = Color(0xFFE5E5EA),
    )
}

private fun parkWarmDarkColors(accent: Color, pureBlack: Boolean): Colors {
    val lifted = if (accent == Color(AccentPreset.TERRACOTTA.colorLong)) Color(0xFFD97757) else accent
    val bg = if (pureBlack) Color.Black else Color(0xFF11100F)
    val card = if (pureBlack) Color(0xFF161514) else Color(0xFF1E1D1A)
    return darkColorScheme(
        primary = lifted,
        onPrimary = Color.White,
        primaryVariant = lifted.copy(alpha = 0.88f),
        onPrimaryVariant = Color.White,
        primaryContainer = lifted.copy(alpha = 0.22f),
        onPrimaryContainer = lifted,
        background = bg,
        onBackground = Color(0xFFECE9E3),
        surface = bg,
        onSurface = Color(0xFFECE9E3),
        surfaceContainer = card,
        onSurfaceContainer = Color(0xFFECE9E3),
        surfaceContainerHigh = Color(0xFF272522),
        surfaceContainerHighest = Color(0xFF312F2B),
        outline = Color(0xFF827C72),
        dividerLine = Color(0xFF34322E),
    )
}
