package net.ynno.ynnochat.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Все цвета — динамические: читают текущую палитру из ThemeManager.
// Compose отслеживает эти чтения и перерисовывает экран при смене темы.
val YnnoGreen: Color get() = ThemeManager.palette.accent
val YnnoGreenDeep: Color get() = ThemeManager.palette.accentDeep
val YnnoMint: Color get() = ThemeManager.palette.accentSoft
val YnnoBlack: Color get() = ThemeManager.palette.background
val YnnoSurface: Color get() = ThemeManager.palette.surface
val YnnoSurfaceHigh: Color get() = ThemeManager.palette.surfaceHigh
val YnnoOutline: Color get() = ThemeManager.palette.outline
val YnnoText: Color get() = ThemeManager.palette.text
val YnnoTextDim: Color get() = ThemeManager.palette.textDim
val YnnoDanger: Color get() = ThemeManager.palette.danger
val YnnoInk: Color get() = ThemeManager.palette.ink
val YnnoWarn: Color get() = ThemeManager.palette.warn
val YnnoWarnBg: Color get() = ThemeManager.palette.warnBg
val YnnoChip: Color get() = ThemeManager.palette.surfaceHigh

private fun mix(first: Color, second: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = first.red + (second.red - first.red) * t,
        green = first.green + (second.green - first.green) * t,
        blue = first.blue + (second.blue - first.blue) * t,
        alpha = 1f,
    )
}

private fun colorSchemeFor(palette: YnnoPalette): ColorScheme {
    val base = if (palette.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = palette.accent,
        onPrimary = palette.ink,
        primaryContainer = mix(palette.surfaceHigh, palette.accent, 0.22f),
        onPrimaryContainer = palette.text,
        secondary = palette.accentSoft,
        onSecondary = palette.ink,
        secondaryContainer = palette.surfaceHigh,
        onSecondaryContainer = palette.text,
        tertiary = palette.accentDeep,
        onTertiary = palette.ink,
        tertiaryContainer = mix(palette.surfaceHigh, palette.accentSoft, 0.25f),
        onTertiaryContainer = palette.text,
        background = palette.background,
        onBackground = palette.text,
        surface = palette.surface,
        onSurface = palette.text,
        surfaceVariant = palette.surfaceHigh,
        onSurfaceVariant = palette.textDim,
        surfaceTint = palette.accent,
        inverseSurface = palette.text,
        inverseOnSurface = palette.background,
        outline = palette.outline,
        outlineVariant = mix(palette.outline, palette.surface, 0.5f),
        error = palette.danger,
        onError = palette.ink,
        scrim = Color(0xCC000000),
        surfaceBright = palette.surface,
        surfaceDim = palette.background,
        surfaceContainer = palette.surface,
        surfaceContainerLow = palette.surface,
        surfaceContainerLowest = palette.surface,
        surfaceContainerHigh = palette.surfaceHigh,
        surfaceContainerHighest = palette.surfaceHigh,
    )
}

private val YnnoTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp,
    ),
)

private val YnnoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private fun Context.findActivity(): ComponentActivity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    return (current as? Activity) as? ComponentActivity
}

@Composable
fun YnnochatTheme(content: @Composable () -> Unit) {
    val palette = ThemeManager.palette
    val context = LocalContext.current

    DisposableEffect(palette.dark, palette.background) {
        context.findActivity()?.enableEdgeToEdge(
            statusBarStyle = if (palette.dark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            },
            navigationBarStyle = if (palette.dark) {
                SystemBarStyle.dark(palette.background.toArgb())
            } else {
                SystemBarStyle.light(palette.background.toArgb(), palette.background.toArgb())
            },
        )
        onDispose { }
    }

    MaterialTheme(
        colorScheme = colorSchemeFor(palette),
        typography = YnnoTypography,
        shapes = YnnoShapes,
        content = content,
    )
}
