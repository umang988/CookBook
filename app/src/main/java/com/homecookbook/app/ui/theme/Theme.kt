package com.homecookbook.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecookbook.app.R
import com.homecookbook.app.domain.Accent

// Editorial: white paper, near-black ink, one accent colour (green unless changed in Settings).
// No wallpaper-based dynamic colour, so food photos always sit on calm white.

val Fraunces = FontFamily(Font(R.font.fraunces_display, FontWeight.Medium))
val FrauncesText = FontFamily(Font(R.font.fraunces_text, FontWeight.Medium))
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

/** Colours Material's scheme has no slot for. */
@Immutable
data class ExtraColors(
    val hairline: Color,
    val hairlineSoft: Color,
    val tint: Color,
    val onTint: Color,
    val saved: Color,
    val muted: Color,
    /** The accent on the always-white photo buttons (the favourite heart): the deep shade in both looks. */
    val overlayAccent: Color,
    /** The thin line beside a part's ingredients: a softer accent shade, at least 3:1 on the page. */
    val partLine: Color,
)

private fun lightExtra(a: Accent) = ExtraColors(
    hairline = Color(0xFFE6E6E6),
    hairlineSoft = Color(0xFFF0F0F0),
    tint = Color(a.lightTint),
    onTint = Color(a.light),
    saved = Color(a.lightSaved),
    muted = Color(0xFF6B6B6B),
    overlayAccent = Color(a.light),
    partLine = Color(a.lightSaved),
)

private fun darkExtra(a: Accent) = ExtraColors(
    hairline = Color(0xFF2E322F),
    hairlineSoft = Color(0xFF242725),
    tint = Color(a.darkTint),
    onTint = Color(a.dark),
    saved = Color(a.dark),
    muted = Color(0xFFA3A8A4),
    overlayAccent = Color(a.light),
    partLine = Color(a.dark),
)

// Everything but the accent; [lightScheme] and [darkScheme] add the chosen colour.
private val Light = lightColorScheme(
    onPrimary = Color.White,
    secondary = Color(0xFF9A5B00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFBF1E2),
    onSecondaryContainer = Color(0xFF5C3600),
    onTertiary = Color.White,
    background = Color.White,
    onBackground = Color(0xFF151515),
    surface = Color.White,
    onSurface = Color(0xFF151515),
    surfaceVariant = Color(0xFFF5F5F3),
    onSurfaceVariant = Color(0xFF6B6B6B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFF5F5F3),
    surfaceTint = Color.Transparent,
    outline = Color(0xFFD6D6D6),
    outlineVariant = Color(0xFFE6E6E6),
    scrim = Color(0xFF141414),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

private val Dark = darkColorScheme(
    secondary = Color(0xFFE0B068),
    onSecondary = Color(0xFF2E1C00),
    secondaryContainer = Color(0xFF3A2A12),
    onSecondaryContainer = Color(0xFFF2D6A8),
    background = Color(0xFF121412),
    onBackground = Color(0xFFECEDEA),
    surface = Color(0xFF121412),
    onSurface = Color(0xFFECEDEA),
    surfaceVariant = Color(0xFF1C1F1D),
    onSurfaceVariant = Color(0xFFA3A8A4),
    surfaceContainerLowest = Color(0xFF0E100E),
    surfaceContainerLow = Color(0xFF161917),
    surfaceContainer = Color(0xFF1A1D1B),
    surfaceContainerHigh = Color(0xFF1E211F),
    surfaceContainerHighest = Color(0xFF242725),
    surfaceTint = Color.Transparent,
    outline = Color(0xFF3A3F3B),
    outlineVariant = Color(0xFF2E322F),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
)

private fun lightScheme(a: Accent) = Color(a.light).let { c ->
    Light.copy(primary = c, primaryContainer = Color(a.lightTint), onPrimaryContainer = c, tertiary = c)
}

private fun darkScheme(a: Accent) = Color(a.dark).let { c ->
    val on = Color(a.onDark)
    Dark.copy(primary = c, onPrimary = on, primaryContainer = Color(a.darkTint), onPrimaryContainer = c, tertiary = c, onTertiary = on)
}

private val LocalExtraColors = staticCompositionLocalOf { lightExtra(Accent.GREEN) }

val MaterialTheme.extra: ExtraColors
    @Composable @ReadOnlyComposable get() = LocalExtraColors.current

private val base = Typography()

private val CookbookTypography = Typography(
    displaySmall = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 31.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = FrauncesText, fontWeight = FontWeight.Medium, fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
    // Styles the app doesn't use keep Material's sizes but in Inter, so nothing falls back to Roboto.
    displayLarge = base.displayLarge.copy(fontFamily = Fraunces),
    displayMedium = base.displayMedium.copy(fontFamily = Fraunces),
    headlineLarge = base.headlineLarge.copy(fontFamily = Fraunces),
)

private val CookbookShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Small uppercase label above sections and in meta lines; callers uppercase the text. */
val OverlineStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.2.sp)

/** Amounts line up in columns: tabular figures. */
val AmountStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum")

@Composable
fun CookbookTheme(darkTheme: Boolean = isSystemInDarkTheme(), accent: Accent = Accent.GREEN, content: @Composable () -> Unit) {
    val scheme = remember(darkTheme, accent) { if (darkTheme) darkScheme(accent) else lightScheme(accent) }
    val extra = remember(darkTheme, accent) { if (darkTheme) darkExtra(accent) else lightExtra(accent) }
    CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(
            colorScheme = scheme,
            typography = CookbookTypography,
            shapes = CookbookShapes,
            content = content,
        )
    }
}
