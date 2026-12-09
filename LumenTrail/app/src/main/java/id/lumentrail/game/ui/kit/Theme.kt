package id.lumentrail.game.ui.kit

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import id.lumentrail.game.R
import id.lumentrail.game.domain.Element

/** A 16-colour palette in the spirit of handheld-era games. */
object Px {
    val Ink = Color(0xFF1A1C2C)
    val Plum = Color(0xFF5D275D)
    val Red = Color(0xFFB13E53)
    val Orange = Color(0xFFEF7D57)
    val Yellow = Color(0xFFFFCD75)
    val Lime = Color(0xFFA7F070)
    val Green = Color(0xFF38B764)
    val Teal = Color(0xFF257179)
    val Navy = Color(0xFF29366F)
    val Blue = Color(0xFF3B5DC9)
    val Sky = Color(0xFF41A6F6)
    val Cyan = Color(0xFF73EFF7)
    val White = Color(0xFFF4F4F4)
    val Mist = Color(0xFF94B0C2)
    val Slate = Color(0xFF566C86)
    val Night = Color(0xFF333C57)
    val Paper = Color(0xFFFFF6E0)
    val PaperShade = Color(0xFFE9D8B4)
    val Gold = Color(0xFFFFB238)

    val Pixel = FontFamily(Font(R.font.press_start))
    val Body = FontFamily(Font(R.font.pixelify, FontWeight.Normal))

    fun element(e: Element) = Color(e.color)
}

fun pixel(size: TextUnit = 10.sp, color: Color = Px.Ink) =
    TextStyle(fontFamily = Px.Pixel, fontSize = size, color = color, lineHeight = size * 1.5f)

fun body(size: TextUnit = 16.sp, color: Color = Px.Ink) =
    // Pixelify's standard ligatures merge "fi"/"fl" into glyphs that read like a single letter.
    TextStyle(fontFamily = Px.Body, fontSize = size, color = color, lineHeight = size * 1.3f, fontFeatureSettings = "liga 0, clig 0")

@Composable
fun RetroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Px.Sky, onPrimary = Px.Ink, secondary = Px.Yellow, background = Px.Ink,
            surface = Px.Paper, onSurface = Px.Ink, error = Px.Red
        ),
        typography = MaterialTheme.typography.copy(bodyLarge = body(), bodyMedium = body(14.sp), labelLarge = pixel()),
        content = content
    )
}
