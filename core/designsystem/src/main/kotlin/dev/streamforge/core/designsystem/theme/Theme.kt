package dev.streamforge.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ForgeColorScheme = darkColorScheme(
    primary = ForgeColors.Ember,
    onPrimary = ForgeColors.Ash,
    primaryContainer = ForgeColors.EmberDeep,
    onPrimaryContainer = ForgeColors.Bone,
    secondary = ForgeColors.Molten,
    onSecondary = ForgeColors.Ash,
    tertiary = ForgeColors.Verdant,
    background = ForgeColors.Ash,
    onBackground = ForgeColors.Bone,
    surface = ForgeColors.Coal,
    onSurface = ForgeColors.Bone,
    surfaceVariant = ForgeColors.Slate,
    onSurfaceVariant = ForgeColors.Fog,
    surfaceContainer = ForgeColors.Coal,
    surfaceContainerHigh = ForgeColors.Slate,
    surfaceContainerHighest = ForgeColors.Iron,
    outline = ForgeColors.Iron,
    outlineVariant = ForgeColors.Slate,
    error = ForgeColors.Signal,
    onError = ForgeColors.Ash,
)

/** System sans-serif with display tracking; no bundled fonts (see ENGINEERING_DECISIONS D13). */
private val Display = FontFamily.SansSerif

private val ForgeTypography = Typography(
    displayLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Black, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Black, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.25).sp),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp),
)

private val ForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Immutable
data class ForgeSpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val gutter: Dp = 16.dp,
)

val LocalSpacing = staticCompositionLocalOf { ForgeSpacing() }

@Composable
fun StreamForgeTheme(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalSpacing provides ForgeSpacing()) {
        MaterialTheme(
            colorScheme = ForgeColorScheme,
            typography = ForgeTypography,
            shapes = ForgeShapes,
            content = content,
        )
    }
}

object ForgeTheme {
    val spacing: ForgeSpacing @Composable get() = LocalSpacing.current
}
