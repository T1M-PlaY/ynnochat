package net.ynno.ynnochat.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val YnnoGreen = Color(0xFF00E676)
val YnnoGreenDeep = Color(0xFF00B25A)
val YnnoMint = Color(0xFF69F0AE)
val YnnoBlack = Color(0xFF050706)
val YnnoSurface = Color(0xFF0C120E)
val YnnoSurfaceHigh = Color(0xFF131C16)
val YnnoOutline = Color(0xFF1E2B23)
val YnnoText = Color(0xFFE8F5EC)
val YnnoTextDim = Color(0xFF8CA096)
val YnnoDanger = Color(0xFFFF5C6C)
val YnnoInk = Color(0xFF04120A)

private val YnnoColors = darkColorScheme(
    primary = YnnoGreen,
    onPrimary = YnnoInk,
    primaryContainer = Color(0xFF0B3A22),
    onPrimaryContainer = Color(0xFFB9F6D3),
    secondary = YnnoMint,
    onSecondary = YnnoInk,
    secondaryContainer = Color(0xFF123024),
    onSecondaryContainer = Color(0xFFCFF5E1),
    tertiary = Color(0xFF1DE9B6),
    onTertiary = YnnoInk,
    background = YnnoBlack,
    onBackground = YnnoText,
    surface = YnnoSurface,
    onSurface = YnnoText,
    surfaceVariant = YnnoSurfaceHigh,
    onSurfaceVariant = YnnoTextDim,
    outline = YnnoOutline,
    outlineVariant = Color(0xFF16211A),
    error = YnnoDanger,
    onError = Color(0xFF1A0508),
    scrim = Color(0xCC000000),
)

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

@Composable
fun YnnochatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = YnnoColors,
        typography = YnnoTypography,
        shapes = YnnoShapes,
        content = content,
    )
}
