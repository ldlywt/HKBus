package com.ldlywt.hkbuseta.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.ldlywt.hkbuseta.data.DarkMode

/** IdeaMemo-style tokens: light grey background, white cards, warm accent. */
object AppColors {
    val BgLight = Color(0xFFF2F3F5)
    val CardLight = Color(0xFFFFFFFF)
    val InkLight = Color(0xFF1C1E21)
    val SubLight = Color(0xFF8A8F98)
    val LineLight = Color(0xFFECEEF0)

    val BgDark = Color(0xFF17181A)
    val CardDark = Color(0xFF232527)
    val InkDark = Color(0xFFF2F3F5)
    val SubDark = Color(0xFF9AA0A8)
    val LineDark = Color(0xFF303336)

    /** Five switchable theme colours, same as IdeaMemo. */
    val Accents = listOf(
        Color(0xFFF2762E), // warm orange (default)
        Color(0xFF3B82F6), // blue
        Color(0xFF22A06B), // green
        Color(0xFFE5484D), // red
        Color(0xFF8B5CF6), // purple
    )
}

data class Palette(
    val bg: Color,
    val card: Color,
    val ink: Color,
    val sub: Color,
    val line: Color,
    val accent: Color,
    val accentSoft: Color,
    val dark: Boolean,
)

val LocalPalette = staticCompositionLocalOf<Palette> {
    error("Palette not provided")
}

/** Font scale from the font-size setting (web fontSize, base 14sp). */
val LocalFontScale = staticCompositionLocalOf { 1f }

@Composable
fun HkBusEtaTheme(
    accentIndex: Int,
    darkMode: DarkMode,
    fontSize: Int = 14,
    content: @Composable () -> Unit,
) {
    val dark = when (darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
    }
    val accent = AppColors.Accents.getOrElse(accentIndex) { AppColors.Accents.first() }
    val targetPalette = if (dark) {
        Palette(
            bg = AppColors.BgDark,
            card = AppColors.CardDark,
            ink = AppColors.InkDark,
            sub = AppColors.SubDark,
            line = AppColors.LineDark,
            accent = accent,
            accentSoft = accent.copy(alpha = 0.18f),
            dark = true,
        )
    } else {
        Palette(
            bg = AppColors.BgLight,
            card = AppColors.CardLight,
            ink = AppColors.InkLight,
            sub = AppColors.SubLight,
            line = AppColors.LineLight,
            accent = accent,
            accentSoft = accent.copy(alpha = 0.12f),
            dark = false,
        )
    }
    // Smoothly cross-fade the key colours when the accent or dark mode
    // changes instead of snapping the whole UI at once.
    val bg by animateColorAsState(targetPalette.bg, tween(300), label = "paletteBg")
    val card by animateColorAsState(targetPalette.card, tween(300), label = "paletteCard")
    val ink by animateColorAsState(targetPalette.ink, tween(300), label = "paletteInk")
    val sub by animateColorAsState(targetPalette.sub, tween(300), label = "paletteSub")
    val line by animateColorAsState(targetPalette.line, tween(300), label = "paletteLine")
    val animatedAccent by animateColorAsState(
        targetPalette.accent, tween(300), label = "paletteAccent",
    )
    val accentSoft by animateColorAsState(
        targetPalette.accentSoft, tween(300), label = "paletteAccentSoft",
    )
    val palette = Palette(
        bg = bg,
        card = card,
        ink = ink,
        sub = sub,
        line = line,
        accent = animatedAccent,
        accentSoft = accentSoft,
        dark = dark,
    )
    val scheme = if (dark) {
        darkColorScheme(
            primary = palette.accent,
            background = palette.bg,
            surface = palette.card,
            onBackground = palette.ink,
            onSurface = palette.ink,
            onSurfaceVariant = palette.sub,
            outlineVariant = palette.line,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            background = palette.bg,
            surface = palette.card,
            onBackground = palette.ink,
            onSurface = palette.ink,
            onSurfaceVariant = palette.sub,
            outlineVariant = palette.line,
        )
    }
    // Status/navigation bars must match the app background and their
    // icons must follow the in-app dark mode, not just the system one
    // (enableEdgeToEdge only knows the system theme).
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            @Suppress("DEPRECATION")
            window.statusBarColor = android.graphics.Color.argb(
                255,
                (palette.bg.red * 255).toInt(),
                (palette.bg.green * 255).toInt(),
                (palette.bg.blue * 255).toInt(),
            )
            // Fully transparent: the floating glass capsule sits above
            // the navigation-bar inset and page content shows through
            // the gesture / three-button area underneath it. Icon
            // appearance still follows the in-app dark mode below.
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                // No system contrast scrim behind the gesture bar; the
                // glass capsule provides its own contrast.
                window.isNavigationBarContrastEnforced = false
            }
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    // No custom fontFamily: the system default font is used everywhere.
    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalFontScale provides (fontSize / 14f).coerceIn(0.8f, 1.5f),
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
