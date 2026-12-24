package io.github.amandhakar.pinpoint.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.amandhakar.pinpoint.R

/**
 * The design system's calm look: shared neutrals and one accent, Pinpoint's orange. The colours
 * are also used outside Compose (the Navigation SDK's header), so they're plain ARGB ints.
 */
object Brand {
    const val ACCENT_LIGHT = 0xFF9A4600.toInt()
    const val ACCENT_DARK = 0xFFFFB77C.toInt()
    const val HEADER_SECONDARY_LIGHT = 0xFF7A3700.toInt()
    const val HEADER_DARK = 0xFF9A4600.toInt()
    const val HEADER_SECONDARY_DARK = 0xFF6E3200.toInt()
}

private fun scheme(dark: Boolean): ColorScheme {
    val bg = Color(if (dark) 0xFF0F1118 else 0xFFF7F7FA)
    val surface = Color(if (dark) 0xFF181B24 else 0xFFFFFFFF)
    val c1 = Color(if (dark) 0xFF1F2330 else 0xFFF0F0F5)
    val c2 = Color(if (dark) 0xFF272B3A else 0xFFE9E9F0)
    val on = Color(if (dark) 0xFFF2F1F7 else 0xFF1A1B22)
    val onv = Color(if (dark) 0xFFA8ACBD else 0xFF4B4E5C)
    val outline = Color(if (dark) 0xFF7A8096 else 0xFF767A8C)
    val outv = Color(if (dark) 0xFF2C3040 else 0xFFDCDDE5)
    val err = Color(if (dark) 0xFFFF8A8A else 0xFFBA1A1A)
    val errc = Color(if (dark) 0xFF4A1F24 else 0xFFFFDAD6)
    val warnc = Color(if (dark) 0xFF3D2F14 else 0xFFFFE9C9)
    val acc = Color(if (dark) Brand.ACCENT_DARK else Brand.ACCENT_LIGHT)
    val onacc = Color(if (dark) 0xFF0F1118 else 0xFFFFFFFF)
    // The accent mixed into the surface, for tonal buttons and highlighted lines.
    val tonal = Color(if (dark) 0xFF402F2E else 0xFFEEE0D4)
    val soft = Color(if (dark) 0xFF463230 else 0xFFEBDACC)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = acc,
        onPrimary = onacc,
        primaryContainer = soft,
        onPrimaryContainer = on,
        inversePrimary = Color(if (dark) Brand.ACCENT_LIGHT else Brand.ACCENT_DARK),
        secondary = acc,
        onSecondary = onacc,
        secondaryContainer = tonal,
        onSecondaryContainer = on,
        tertiary = acc,
        onTertiary = onacc,
        tertiaryContainer = warnc,
        onTertiaryContainer = on,
        background = bg,
        onBackground = on,
        surface = surface,
        onSurface = on,
        surfaceVariant = c1,
        onSurfaceVariant = onv,
        surfaceTint = surface,
        inverseSurface = on,
        inverseOnSurface = bg,
        error = err,
        onError = onacc,
        errorContainer = errc,
        onErrorContainer = on,
        outline = outline,
        outlineVariant = outv,
        surfaceBright = surface,
        surfaceDim = bg,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = c1,
        surfaceContainerHighest = c2,
    )
}

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weights: List<FontWeight>) = FontFamily(
    weights.map { Font(res, weight = it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

private val Weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)

/** Outfit for titles, Manrope for everything else. */
val TitleFont = variable(R.font.outfit, Weights)
val BodyFont = variable(R.font.manrope, Weights)

private fun title(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontFamily = TitleFont, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private fun body(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontFamily = BodyFont, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val PinpointType = Typography(
    displayLarge = title(48, 56, FontWeight.Bold),
    displayMedium = title(40, 48, FontWeight.Bold),
    displaySmall = title(32, 40, FontWeight.Bold),
    headlineLarge = title(32, 40, FontWeight.Bold),
    headlineMedium = title(28, 36, FontWeight.Bold),
    headlineSmall = title(24, 32, FontWeight.Bold),
    titleLarge = title(20, 28, FontWeight.SemiBold),
    titleMedium = body(16, 24, FontWeight.Bold),
    titleSmall = body(14, 20, FontWeight.Bold),
    bodyLarge = body(16, 24, FontWeight.Normal),
    bodyMedium = body(14, 20, FontWeight.Normal),
    bodySmall = body(12, 16, FontWeight.Normal),
    labelLarge = body(14, 20, FontWeight.Bold),
    labelMedium = body(12, 16, FontWeight.Bold),
    labelSmall = body(12, 16, FontWeight.SemiBold),
)

/** Fields 12, cards 16, sheets 28. */
private val PinpointShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PinpointTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = scheme(isSystemInDarkTheme()),
        typography = PinpointType,
        shapes = PinpointShapes,
        content = content,
    )
}
