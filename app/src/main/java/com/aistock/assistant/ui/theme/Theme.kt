package com.aistock.assistant.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

// A clean, modern look: cool neutral background, white cards outlined (not shadowed), one confident accent.
private val Light = lightColorScheme(
    primary = Color(0xFF0D7A68), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDF3E9), onPrimaryContainer = Color(0xFF002019),
    secondary = Color(0xFF4F6660), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2F1EC), onSecondaryContainer = Color(0xFF0B201B),
    tertiary = Color(0xFFB26A00), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE3BF), onTertiaryContainer = Color(0xFF2C1A00),
    error = Color(0xFFD93A2B), onError = Color.White,
    errorContainer = Color(0xFFFFE4E0), onErrorContainer = Color(0xFF5C0B04),
    background = Color(0xFFF4F6F8), onBackground = Color(0xFF111827),
    surface = Color(0xFFF4F6F8), onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE8ECF0), onSurfaceVariant = Color(0xFF5B6472),
    outline = Color(0xFF8A94A3), outlineVariant = Color(0xFFE1E6EC),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF0F3F6), surfaceContainerHigh = Color(0xFFEAEEF2), surfaceContainerHighest = Color(0xFFE3E8ED),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF5EE0C3), onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF0A4F43), onPrimaryContainer = Color(0xFFCDF3E9),
    secondary = Color(0xFFB4CCC5), onSecondary = Color(0xFF1C352F),
    secondaryContainer = Color(0xFF223330), onSecondaryContainer = Color(0xFFD5EAE3),
    tertiary = Color(0xFFFFC857), onTertiary = Color(0xFF452B00),
    tertiaryContainer = Color(0xFF5C3B00), onTertiaryContainer = Color(0xFFFFE3BF),
    error = Color(0xFFFF8A7A), onError = Color(0xFF5C0B04),
    errorContainer = Color(0xFF6E1A12), onErrorContainer = Color(0xFFFFE4E0),
    background = Color(0xFF0B0F14), onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF0B0F14), onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF1E2530), onSurfaceVariant = Color(0xFF9AA4B2),
    outline = Color(0xFF6B7584), outlineVariant = Color(0xFF232B36),
    surfaceContainerLowest = Color(0xFF080B0F), surfaceContainerLow = Color(0xFF131921),
    surfaceContainer = Color(0xFF161D26), surfaceContainerHigh = Color(0xFF1C242E), surfaceContainerHighest = Color(0xFF242D38),
)

/** The accent of each colour theme, light and dark; backgrounds and text colours stay the same. */
private data class Accent(val p: Long, val pc: Long, val opc: Long, val s: Long, val sc: Long, val dp: Long, val dpc: Long, val dopc: Long, val ds: Long, val dsc: Long)

private val ACCENTS = mapOf(
    "teal" to Accent(0xFF0D7A68, 0xFFCDF3E9, 0xFF002019, 0xFF4F6660, 0xFFE2F1EC, 0xFF5EE0C3, 0xFF0A4F43, 0xFFCDF3E9, 0xFFB4CCC5, 0xFF223330),
    "blue" to Accent(0xFF1F5FAF, 0xFFD5E3FF, 0xFF001B3E, 0xFF555F71, 0xFFD9E3F8, 0xFFA7C8FF, 0xFF00468C, 0xFFD5E3FF, 0xFFBDC7DC, 0xFF3E4759),
    "purple" to Accent(0xFF6A4BA8, 0xFFEADDFF, 0xFF22005D, 0xFF625B71, 0xFFE8DEF8, 0xFFD0BCFF, 0xFF51358E, 0xFFEADDFF, 0xFFCCC2DC, 0xFF4A4458),
    "saffron" to Accent(0xFFA14F00, 0xFFFFDCC4, 0xFF331200, 0xFF755845, 0xFFFFDCC6, 0xFFFFB683, 0xFF7B3B00, 0xFFFFDCC4, 0xFFE5BFA8, 0xFF5B4130),
    "rose" to Accent(0xFFA3355C, 0xFFFFD9E2, 0xFF3E001B, 0xFF74565F, 0xFFFFD9E2, 0xFFFFB1C8, 0xFF831E45, 0xFFFFD9E2, 0xFFE3BDC6, 0xFF5B3F47),
)

private fun androidx.compose.material3.ColorScheme.with(a: Accent, dark: Boolean) = if (dark) copy(
    primary = Color(a.dp), primaryContainer = Color(a.dpc), onPrimaryContainer = Color(a.dopc), secondary = Color(a.ds), secondaryContainer = Color(a.dsc),
) else copy(
    primary = Color(a.p), primaryContainer = Color(a.pc), onPrimaryContainer = Color(a.opc), secondary = Color(a.s), secondaryContainer = Color(a.sc),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun AIStockTheme(mode: String, color: String = "teal", content: @Composable () -> Unit) {
    val dark = when (mode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val base = Typography()
    // Bold, slightly tighter headings and figures read as modern; body text stays at the default comfortable size.
    val typography = base.copy(
        displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
        labelLarge = base.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    )
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scheme = when {
        color == "phone" && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
            if (dark) androidx.compose.material3.dynamicDarkColorScheme(ctx) else androidx.compose.material3.dynamicLightColorScheme(ctx)
        else -> (if (dark) Dark else Light).with(ACCENTS[color] ?: ACCENTS.getValue("teal"), dark)
    }
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = AppShapes, content = content)
}
