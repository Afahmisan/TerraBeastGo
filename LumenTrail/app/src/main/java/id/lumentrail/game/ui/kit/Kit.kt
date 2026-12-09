package id.lumentrail.game.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.domain.Element
import id.lumentrail.game.platform.LocalAudio
import id.lumentrail.game.platform.Sfx
import kotlinx.coroutines.delay

val PixelShape: Shape = CutCornerShape(4.dp)
val SmallPixelShape: Shape = CutCornerShape(2.dp)

/** A handheld-style text box: ink outline, light inner rim, paper fill and a hard drop shadow. */
fun Modifier.pixelPanel(fill: Color = Px.Paper, rim: Color = Px.White, outline: Color = Px.Ink, shadow: Boolean = true): Modifier =
    this
        .then(if (shadow) Modifier.drawBehind {
            drawRect(Color(0x55000000), topLeft = Offset(4.dp.toPx(), 4.dp.toPx()), size = size)
        } else Modifier)
        .background(outline, PixelShape)
        .padding(3.dp)
        .background(rim, SmallPixelShape)
        .padding(2.dp)
        .background(fill, SmallPixelShape)

/** Retro dithered backdrop: a two-colour checker of [cell] squares. */
fun Modifier.checker(a: Color, b: Color, cell: Dp = 8.dp): Modifier = drawBehind {
    drawRect(a)
    val c = cell.toPx()
    var y = 0f
    var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) 0f else c
        while (x < size.width) { drawRect(b, Offset(x, y), Size(c, c)); x += 2 * c }
        y += c; row++
    }
}

/** Horizontal scanline stripes for screens that want a CRT feel. */
fun Modifier.scanlines(color: Color = Color(0x14000000), gap: Dp = 4.dp): Modifier = drawBehind {
    val g = gap.toPx()
    var y = 0f
    while (y < size.height) { drawRect(color, Offset(0f, y), Size(size.width, g / 2)); y += g }
}

@Composable
fun PixelText(text: String, modifier: Modifier = Modifier, size: TextUnit = 10.sp, color: Color = Px.Ink,
              align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) {
    Text(text, modifier, style = pixel(size, color), textAlign = align, maxLines = maxLines)
}

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier, size: TextUnit = 16.sp, color: Color = Px.Ink,
             align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) {
    Text(text, modifier, style = body(size, color), textAlign = align, maxLines = maxLines)
}

/** Text with a 1-pixel ink outline, readable over the map or camera. */
@Composable
fun OutlinedPixelText(text: String, modifier: Modifier = Modifier, size: TextUnit = 10.sp, color: Color = Px.White,
                      outline: Color = Px.Ink, align: TextAlign? = null) {
    Box(modifier) {
        for ((dx, dy) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1, 1 to 1)) {
            Text(text, Modifier.offset(dx.dp, dy.dp), style = pixel(size, outline), textAlign = align)
        }
        Text(text, style = pixel(size, color), textAlign = align)
    }
}

/** A chunky button with a darker lip that sinks when pressed. */
@Composable
fun PixelButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Px.Sky,
    textColor: Color = Px.Ink, enabled: Boolean = true, sound: Sfx = Sfx.SELECT, textSize: TextUnit = 10.sp,
    leading: (@Composable RowScope.() -> Unit)? = null
) {
    val audio = LocalAudio.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val face = if (enabled) color else Px.Mist
    val lip = 4.dp
    Box(
        modifier
            .clickable(interaction, null, enabled = enabled, role = Role.Button) { audio.sfx(sound); onClick() }
            .padding(top = if (pressed) lip else 0.dp)
            .background(Px.Ink, PixelShape)
            .padding(2.dp)
            .background(darken(face), SmallPixelShape)
            .padding(bottom = if (pressed) 0.dp else lip)
            .background(face, SmallPixelShape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            leading?.let { it(); Spacer(Modifier.width(8.dp)) }
            PixelText(text, size = textSize, color = if (enabled) textColor else Px.Slate, align = TextAlign.Center)
        }
    }
}

fun darken(c: Color, f: Float = .72f) = Color(c.red * f, c.green * f, c.blue * f, c.alpha)
fun lighten(c: Color, f: Float = .35f) = Color(c.red + (1 - c.red) * f, c.green + (1 - c.green) * f, c.blue + (1 - c.blue) * f, c.alpha)

/** A round icon button for the map HUD. */
@Composable
fun HudButton(onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Px.Paper, size: Dp = 56.dp,
              description: String, content: @Composable BoxScope.() -> Unit) {
    val audio = LocalAudio.current
    Box(
        modifier.size(size)
            .drawBehind { drawCircle(Color(0x55000000), radius = this.size.minDimension / 2, center = center + Offset(0f, 4.dp.toPx())) }
            .background(Px.Ink, CutCornerShape(30))
            .padding(3.dp)
            .background(color, CutCornerShape(30))
            .clickable(onClickLabel = description, role = Role.Button) { audio.sfx(Sfx.TAP); onClick() },
        contentAlignment = Alignment.Center, content = content
    )
}

@Composable
fun ElementChip(element: Element, modifier: Modifier = Modifier) {
    Box(modifier.background(Px.Ink, SmallPixelShape).padding(2.dp).background(Px.element(element), SmallPixelShape)
        .padding(horizontal = 8.dp, vertical = 5.dp)) {
        PixelText(element.label.uppercase(), size = 8.sp, color = Px.Ink)
    }
}

/** Classic handheld HP gauge: green, then yellow, then red. */
@Composable
fun HpBar(current: Int, max: Int, modifier: Modifier = Modifier, height: Dp = 10.dp, showLabel: Boolean = true) {
    val fraction by animateFloatAsState((current.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f), tween(400), label = "hp")
    val color = when {
        fraction > .5f -> Px.Green
        fraction > .2f -> Px.Yellow
        else -> Px.Red
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (showLabel) {
            Box(Modifier.background(Px.Ink, SmallPixelShape).padding(horizontal = 4.dp, vertical = 2.dp)) {
                PixelText("HP", size = 7.sp, color = Px.Yellow)
            }
            Spacer(Modifier.width(4.dp))
        }
        Box(Modifier.weight(1f).height(height).background(Px.Ink).padding(2.dp).background(Px.Night)) {
            Box(Modifier.fillMaxWidth(fraction).height(height).background(color))
            Box(Modifier.fillMaxWidth(fraction).height(height / 3).background(lighten(color, .4f)))
        }
    }
}

/** A thin segmented meter for energy, XP and progress. */
@Composable
fun SegmentBar(fraction: Float, modifier: Modifier = Modifier, color: Color = Px.Sky, segments: Int = 10, height: Dp = 10.dp) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(350), label = "segments")
    Row(modifier.height(height).background(Px.Ink).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until segments) {
            val fill = ((animated * segments) - i).coerceIn(0f, 1f)
            Box(Modifier.weight(1f).fillMaxSize().background(Px.Night)) {
                Box(Modifier.fillMaxWidth(fill).fillMaxSize().background(color))
            }
        }
    }
}

@Composable
fun Stars(count: Int, modifier: Modifier = Modifier, size: Dp = 14.dp) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(3) { i ->
            ArtImage(Arts.sparkle, Modifier.size(size), alpha = if (i < count.coerceAtMost(3)) 1f else .2f)
        }
    }
}

/** Typewriter text inside a handheld dialogue box. */
@Composable
fun DialogueBox(text: String, modifier: Modifier = Modifier, onDone: (() -> Unit)? = null) {
    var shown by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) {
        while (shown < text.length) { delay(22); shown++ }
    }
    Box(modifier.fillMaxWidth().pixelPanel().padding(16.dp)
        .then(if (onDone != null) Modifier.clickable { if (shown < text.length) shown = text.length else onDone() } else Modifier)) {
        BodyText(text.take(shown), size = 18.sp)
        if (onDone != null && shown >= text.length) {
            PixelText("▼", Modifier.align(Alignment.BottomEnd), size = 8.sp, color = Px.Red)
        }
    }
}

/** Standard full-screen menu page with a retro title bar and back button. */
@Composable
fun MenuPage(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, background: Color = Px.Navy,
             actions: (@Composable RowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().checker(background, darken(background, .88f), 12.dp)) {
        Row(
            Modifier.fillMaxWidth().background(Px.Ink).statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PixelButton("◀", onBack, color = Px.Paper, sound = Sfx.BACK, textSize = 10.sp)
            Spacer(Modifier.width(14.dp))
            PixelText(title.uppercase(), Modifier.weight(1f), size = 13.sp, color = Px.Yellow)
            actions?.invoke(this)
        }
        Box(Modifier.fillMaxWidth().height(4.dp).background(Px.Yellow))
        Column(Modifier.fillMaxSize().navigationBarsPadding(), content = content)
    }
}

@Composable
fun StatLine(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PixelText(label, Modifier.weight(1f), size = 9.sp, color = Px.Slate)
        PixelText(value, size = 10.sp)
    }
}

@Composable
fun Badge(text: String, color: Color, modifier: Modifier = Modifier, textColor: Color = Px.Ink) {
    Box(modifier.border(2.dp, Px.Ink, SmallPixelShape).background(color, SmallPixelShape).padding(horizontal = 6.dp, vertical = 4.dp)) {
        PixelText(text, size = 7.sp, color = textColor)
    }
}
