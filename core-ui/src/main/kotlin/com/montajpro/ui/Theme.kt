package com.montajpro.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * MONTAJ PRO STUDIO design tokens: charcoal surfaces, violet to electric-blue identity.
 * The browsing screens can switch to a light palette; editing screens stay dark.
 * Each colour is read from snapshot state, so screens redraw when the palette changes.
 */
object MpColors {
    private var light by mutableStateOf(false)

    val isLight: Boolean get() = light

    internal fun use(value: Boolean) {
        if (light != value) light = value
    }

    private fun pick(dark: Long, bright: Long) = Color(if (light) bright else dark)

    val Background get() = pick(0xFF0F0F12, 0xFFF6F5FA)
    val Surface get() = pick(0xFF17171C, 0xFFFFFFFF)
    val SurfaceHigh get() = pick(0xFF202029, 0xFFECEAF3)
    val Outline get() = pick(0xFF30303C, 0xFFD4D1E0)
    val OnSurface get() = pick(0xFFF4F3F8, 0xFF17151F)
    val Muted get() = pick(0xFFA5A3B5, 0xFF5E5B6E)

    /** Filled controls; white text on it is 5.7:1. */
    val Violet = Color(0xFF7C3AED)

    /** Accents drawn directly on the background. */
    val VioletLight get() = pick(0xFFA78BFA, 0xFF6D28D9)
    val Blue get() = pick(0xFF3AA8FF, 0xFF1D6FD6)
    val Danger get() = pick(0xFFFF6B7A, 0xFFC8303F)
    val Warning get() = pick(0xFFFBBF24, 0xFFB06F00)
    val Success get() = pick(0xFF3DD9A0, 0xFF0F8A60)

    // Timeline lanes. Each hue carries meaning: it identifies the track type.
    val TrackVideo get() = pick(0xFF3B2A6B, 0xFFDCD3F7)
    val TrackText get() = pick(0xFF6E2A66, 0xFFF2D3EC)
    val TrackMusic get() = pick(0xFF16466E, 0xFFD0E3F5)
    val TrackSfx get() = pick(0xFF12544F, 0xFFCFEDE9)
    val TrackVoice get() = pick(0xFF4A4318, 0xFFF0E9C6)
    val TrackGraphic get() = pick(0xFF5C3A12, 0xFFF5DFC6)
    val TrackTactic get() = pick(0xFF1F5A2C, 0xFFD2ECD7)
    val TrackOverlay get() = pick(0xFF1E3F66, 0xFFCFE0F5)
    val TrackAdjust get() = pick(0xFF4A3A12, 0xFFF3E6C4)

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

private fun mpScheme(light: Boolean) = if (light) {
    lightColorScheme(
        primary = MpColors.Violet,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE9DDFF),
        onPrimaryContainer = Color(0xFF2E1F5C),
        secondary = MpColors.Blue,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE9DDFF),
        onSecondaryContainer = Color(0xFF2E1F5C),
        background = MpColors.Background,
        onBackground = MpColors.OnSurface,
        surface = MpColors.Background,
        onSurface = MpColors.OnSurface,
        surfaceVariant = MpColors.SurfaceHigh,
        onSurfaceVariant = MpColors.Muted,
        surfaceContainerLowest = MpColors.Surface,
        surfaceContainerLow = MpColors.Surface,
        surfaceContainer = MpColors.Surface,
        surfaceContainerHigh = MpColors.SurfaceHigh,
        surfaceContainerHighest = MpColors.SurfaceHigh,
        outline = MpColors.Outline,
        outlineVariant = MpColors.Outline,
        error = MpColors.Danger,
    )
} else {
    darkColorScheme(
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
}

private val mpShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/**
 * Dark is the default: footage is judged against neutral dark surfaces, so editing screens
 * always pass light = false. The browsing screens follow the user's choice.
 */
@Composable
fun MontajTheme(light: Boolean = false, content: @Composable () -> Unit) {
    MpColors.use(light)
    MaterialTheme(colorScheme = mpScheme(light), typography = mpTypography, shapes = mpShapes, content = content)
}
