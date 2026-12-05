package com.montajpro.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** MONTAJ PRO STUDIO design tokens: charcoal surfaces, violet to electric-blue identity. */
object MpColors {
    val Background = Color(0xFF0F0F12)
    val Surface = Color(0xFF17171C)
    val SurfaceHigh = Color(0xFF202029)
    val Outline = Color(0xFF30303C)
    val OnSurface = Color(0xFFF4F3F8)
    val Muted = Color(0xFFA5A3B5)

    /** Filled controls; white text on it is 5.7:1. */
    val Violet = Color(0xFF7C3AED)

    /** Accents drawn directly on the dark background. */
    val VioletLight = Color(0xFFA78BFA)
    val Blue = Color(0xFF3AA8FF)
    val Danger = Color(0xFFFF6B7A)
    val Warning = Color(0xFFFBBF24)
    val Success = Color(0xFF3DD9A0)

    // Timeline lanes. Each hue carries meaning: it identifies the track type.
    val TrackVideo = Color(0xFF3B2A6B)
    val TrackText = Color(0xFF6E2A66)
    val TrackMusic = Color(0xFF16466E)
    val TrackSfx = Color(0xFF12544F)
    val TrackVoice = Color(0xFF4A4318)
    val TrackGraphic = Color(0xFF5C3A12)
    val TrackTactic = Color(0xFF1F5A2C)

    val Identity: Brush get() = Brush.horizontalGradient(listOf(Violet, Color(0xFF2F6FED)))
}

object MpDimens {
    val Touch = 48.dp
    val SpaceXs = 4.dp
    val SpaceS = 8.dp
    val SpaceM = 12.dp
    val SpaceL = 16.dp
    val SpaceXl = 24.dp
}

const val MP_MOTION_MS = 200

val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_medium, FontWeight.Medium),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
)

private fun TextStyle.cairo(weight: FontWeight? = null) =
    copy(fontFamily = Cairo, fontWeight = weight ?: fontWeight)

private val mpTypography = Typography().run {
    copy(
        displayLarge = displayLarge.cairo(),
        displayMedium = displayMedium.cairo(),
        displaySmall = displaySmall.cairo(),
        headlineLarge = headlineLarge.cairo(FontWeight.Bold),
        headlineMedium = headlineMedium.cairo(FontWeight.Bold),
        headlineSmall = headlineSmall.cairo(FontWeight.Bold),
        titleLarge = titleLarge.cairo(FontWeight.Bold),
        titleMedium = titleMedium.cairo(FontWeight.SemiBold),
        titleSmall = titleSmall.cairo(FontWeight.SemiBold),
        bodyLarge = bodyLarge.cairo(),
        bodyMedium = bodyMedium.cairo(),
        bodySmall = bodySmall.cairo(),
        labelLarge = labelLarge.cairo(FontWeight.SemiBold),
        labelMedium = labelMedium.cairo(FontWeight.Medium),
        labelSmall = labelSmall.cairo(FontWeight.Medium),
    )
}

private val mpScheme = darkColorScheme(
    primary = MpColors.Violet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2E1F5C),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = MpColors.Blue,
    onSecondary = Color(0xFF04121F),
    secondaryContainer = Color(0xFF2E1F5C),
    onSecondaryContainer = Color(0xFFE9DDFF),
    background = MpColors.Background,
    onBackground = MpColors.OnSurface,
    surface = MpColors.Background,
    onSurface = MpColors.OnSurface,
    surfaceVariant = MpColors.SurfaceHigh,
    onSurfaceVariant = MpColors.Muted,
    surfaceContainerLowest = MpColors.Background,
    surfaceContainerLow = MpColors.Surface,
    surfaceContainer = MpColors.Surface,
    surfaceContainerHigh = MpColors.SurfaceHigh,
    surfaceContainerHighest = MpColors.SurfaceHigh,
    outline = MpColors.Outline,
    outlineVariant = MpColors.Outline,
    error = MpColors.Danger,
)

private val mpShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Dark is the only theme: footage is judged against neutral dark surfaces. */
@Composable
fun MontajTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = mpScheme, typography = mpTypography, shapes = mpShapes, content = content)
}
