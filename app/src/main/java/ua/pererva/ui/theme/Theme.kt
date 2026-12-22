package ua.pererva.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ua.pererva.R

/** Neutral "paper and ink" base. The colour comes from the widget art palette below. */
object Ink {
    val paper = Color(0xFF0E0E11)    // app background
    val card = Color(0xFF18181D)     // raised surfaces
    val ink = Color(0xFFF1EEE6)      // main text, selected chips
    val onInk = Color(0xFF0E0E11)    // text on [ink] / [accent] fills
    val soft = Color(0xFFABA8B2)     // second-level text, about 8:1 on [paper]
    val faint = Color(0xFF86838E)    // third-level text; still 4.5:1 on [card], so it stays readable
    val rail = Color(0xFF45434C)     // drawn lines that aren't text (the day rail, unchecked rings)
    val line = Color(0xFF2A2930)
    val chip = Color(0xFF232228)
    val danger = Color(0xFFFF4D5E)
    /** The one accent colour: the bell yellow from the widget art. */
    val accent = Color(0xFFFFD536)
}

/**
 * Corner radii. A few steps only, so surfaces read as one family instead of a pile of bubbles:
 * the one coloured card, big blocks, things you press, and small labels.
 */
object Corner {
    val hero = RoundedCornerShape(28.dp)
    val card = RoundedCornerShape(20.dp)
    val control = RoundedCornerShape(14.dp)
    val tag = RoundedCornerShape(6.dp)
}

/**
 * Gradients sampled from the widget backgrounds (top → bottom). They belong to the widget art and
 * the countdown card that mirrors it; the rest of the app is drawn with [Ink] and its one accent.
 */
@Immutable
data class Duo(val top: Color, val bottom: Color, val onColor: Color)

object Palette {
    val crimson = Duo(Color(0xFFA1143D), Color(0xFFDC1F59), Color.White)    // > 30 min left
    val sky = Duo(Color(0xFF20BDDD), Color(0xFF97F2F9), Ink.onInk)             // 20–30 min
    val mint = Duo(Color(0xFF64D5B9), Color(0xFFECF1A1), Ink.onInk)            // 10–20 min
    val lemon = Duo(Color(0xFFFFD536), Color(0xFFFFF693), Ink.onInk)           // < 10 min
    val sun = Duo(Color(0xFFFFCE03), Color(0xFFFFE530), Ink.onInk)             // break
    val lime = Duo(Color(0xFF07FEC3), Color(0xFF81E526), Ink.onInk)            // no lessons

    val duoGreen = Color(0xFF58CC02)
    val orange = Color(0xFFFF9600)
    val pink = Color(0xFFFF8FB1)
}

val Kelly = FontFamily(Font(R.font.kelly_slab))
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    Font(R.font.inter_black, FontWeight.Black),
)

private val typography = Typography(
    displayLarge = TextStyle(fontFamily = Kelly, fontSize = 52.sp, lineHeight = 56.sp),
    headlineLarge = TextStyle(fontFamily = Kelly, fontSize = 34.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = Kelly, fontSize = 28.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.01).em),
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 16.sp),
    // Tabular figures: these two styles show bell times, and columns of times should line up.
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
    labelMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum"),
    labelSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
)

private val colors = darkColorScheme(
    primary = Ink.ink,
    onPrimary = Ink.onInk,
    secondary = Ink.accent,
    onSecondary = Ink.onInk,
    background = Ink.paper,
    onBackground = Ink.ink,
    surface = Ink.card,
    onSurface = Ink.ink,
    surfaceVariant = Ink.chip,
    onSurfaceVariant = Ink.soft,
    surfaceContainerLow = Ink.card,
    surfaceContainer = Ink.card,
    surfaceContainerHigh = Ink.card,
    surfaceContainerHighest = Ink.chip,
    outline = Ink.line,
    outlineVariant = Ink.line,
    error = Ink.danger,
    primaryContainer = Ink.chip,
    onPrimaryContainer = Ink.ink,
    secondaryContainer = Ink.chip,
    onSecondaryContainer = Ink.ink,
    surfaceTint = Color.Transparent,
)

/** Material components (sheets, text fields, the time picker) follow the same radii as [Corner]. */
private val shapes = Shapes(
    extraSmall = Corner.tag,
    small = RoundedCornerShape(10.dp),
    medium = Corner.control,
    large = Corner.card,
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun PerervaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes) {
        // Plain Text() outside a Surface falls back to LocalContentColor (black by default): make it ink.
        CompositionLocalProvider(LocalContentColor provides Ink.ink, content = content)
    }
}
