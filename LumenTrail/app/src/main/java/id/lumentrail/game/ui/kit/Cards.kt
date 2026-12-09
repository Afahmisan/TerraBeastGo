package id.lumentrail.game.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import id.lumentrail.game.domain.Rarity
import id.lumentrail.game.domain.Species
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Rarity follows the colour language players already know from loot games:
 * grey Common, green Uncommon, blue Rare, purple Epic, orange-gold Legendary.
 */
val Rarity.color: Color get() = when (this) {
    Rarity.COMMON -> Color(0xFFB4BCC8)
    Rarity.UNCOMMON -> Color(0xFF4CD25A)
    Rarity.RARE -> Color(0xFF3D8BFF)
    Rarity.EPIC -> Color(0xFFB45CF5)
    Rarity.LEGENDARY -> Color(0xFFFF9F1C)
}

/** Brighter companion colour for sparkles and highlights. */
val Rarity.glow: Color get() = lighten(color, .45f)

private const val CARD_W = 56f
private const val CARD_H = 80f
const val CARD_RATIO = CARD_W / CARD_H

/** Animation clock shared by all the shimmering bits of one card. */
@Composable
fun rememberFrameClock(): Long {
    var clock by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { clock = it } }
    return clock
}

/**
 * A collectible card whose frame, backdrop, pips, shimmer and glow all scale with rarity,
 * so a Legendary pull feels different at a glance. Layout matches assets/cards/card_<rarity>.png.
 */
@Composable
fun RarityCard(
    species: Species, name: String, cp: Int?, shiny: Boolean, modifier: Modifier = Modifier,
    animate: Boolean = true, corner: (@Composable () -> Unit)? = null
) {
    val rarity = species.rarity
    val frame = rememberImage("cards/card_${rarity.name.lowercase()}.png")
    val clock = if (animate) rememberFrameClock() else 0L
    BoxWithConstraints(
        modifier.aspectRatio(CARD_RATIO)
            .drawBehind { if (rarity >= Rarity.EPIC) cardGlow(rarity, clock) }
    ) {
        val u = maxWidth / CARD_W
        val textUnit = with(LocalDensity.current) { (u * 4.6f).toSp() }
        Canvas(Modifier.fillMaxSize()) {
            drawImage(frame, IntOffset.Zero, IntSize(CARD_W.toInt(), CARD_H.toInt()), IntOffset.Zero,
                IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.None)
        }
        // Behind the beast: each rarity has its own motion, so they're told apart even in motion.
        Canvas(Modifier.fillMaxSize()) {
            val px = size.width / CARD_W
            when (rarity) {
                Rarity.COMMON -> Unit
                Rarity.UNCOMMON -> risingMotes(clock, px, rarity)
                Rarity.RARE -> scanline(clock, px, rarity)
                Rarity.EPIC -> orbit(clock, px, rarity, front = false)
                Rarity.LEGENDARY -> sunburst(clock, px, rarity)
            }
        }
        // Rarer beasts float higher and faster; a Common just breathes.
        val bobPeriod = 1_800.0 - rarity.ordinal * 250
        val bob = sin(clock / bobPeriod * 2 * PI).toFloat() * (.5f + rarity.ordinal * .45f)
        BeastSprite(species.id, Modifier.offset(u * 6, u * (4 + bob)).size(u * 44), shiny = shiny)
        Canvas(Modifier.fillMaxSize()) {
            val px = size.width / CARD_W
            if (rarity >= Rarity.RARE) holoSweep(rarity, clock, px)
            if (rarity == Rarity.EPIC) orbit(clock, px, rarity, front = true)
            if (rarity == Rarity.RARE) cornerBlink(clock, px, rarity)
        }
        if (cp != null) OutlinedPixelText("CP$cp", Modifier.offset(u * 6, u * 6), size = textUnit * .8f)
        Box(Modifier.offset(u * 44, u * 6).size(u * 5).drawBehind {
            drawRect(Px.Ink); drawRect(Px.element(species.element), Offset(1.5f, 1.5f), Size(size.width - 3f, size.height - 3f))
        })
        if (shiny) OutlinedPixelText("★", Modifier.offset(u * 44, u * 12), size = textUnit, color = Px.Yellow)
        corner?.let { Box(Modifier.offset(u * 5, u * 44)) { it() } }
        PixelText(name, Modifier.offset(u * 5, u * 55.5f).width(u * 46).wrapContentHeight(Alignment.CenterVertically),
            size = textUnit, color = Px.White, align = TextAlign.Center, maxLines = 1)
        if (rarity == Rarity.LEGENDARY) Canvas(Modifier.fillMaxSize()) { twinkles(clock, rarity) }
    }
}

/** The face-down card shown before a reveal. */
@Composable
fun CardBack(modifier: Modifier = Modifier) {
    val back = rememberImage("cards/card_back.png")
    Canvas(modifier.aspectRatio(CARD_RATIO)) {
        drawImage(back, IntOffset.Zero, IntSize(CARD_W.toInt(), CARD_H.toInt()), IntOffset.Zero,
            IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.None)
    }
}

/** Pulsing pixel halo around Epic and Legendary cards. */
private fun DrawScope.cardGlow(rarity: Rarity, clock: Long) {
    val pulse = .5f + .5f * sin(clock / 300.0).toFloat()
    val step = size.width / CARD_W
    for (i in 1..3) {
        val grow = step * i * (1.2f + pulse * .6f)
        drawRect(rarity.color.copy(alpha = .28f / i), Offset(-grow, -grow), Size(size.width + grow * 2, size.height + grow * 2))
    }
}

/** A diagonal holographic band sliding across the art window. Wider and more colourful for rarer cards. */
private fun DrawScope.holoSweep(rarity: Rarity, clock: Long, u: Float) {
    val period = when (rarity) { Rarity.LEGENDARY -> 1_800L; Rarity.EPIC -> 2_400L; else -> 3_200L }
    val t = (clock % period) / period.toFloat()
    val window = androidx.compose.ui.geometry.Rect(4 * u, 4 * u, 52 * u, 52 * u)
    val travel = window.width * 3
    val x = window.left - window.width + travel * t
    val colors = when (rarity) {
        Rarity.LEGENDARY -> listOf(Color.Transparent, Color(0x55FF6B6B), Color(0x66FFE066), Color(0x5566FFAA), Color(0x5566CCFF), Color.Transparent)
        Rarity.EPIC -> listOf(Color.Transparent, Color(0x44FF88EE), Color(0x66FFFFFF), Color(0x4488AAFF), Color.Transparent)
        else -> listOf(Color.Transparent, Color(0x55FFFFFF), Color.Transparent)
    }
    clipRect(window.left, window.top, window.right, window.bottom) {
        drawRect(Brush.linearGradient(colors, Offset(x, window.top), Offset(x + window.width * .7f, window.bottom)),
            window.topLeft, window.size)
    }
}

/** Four-point stars that blink in and out across a Legendary card. */
private fun DrawScope.twinkles(clock: Long, rarity: Rarity) {
    val u = size.width / CARD_W
    val spots = listOf(8f to 10f, 47f to 18f, 10f to 38f, 45f to 46f, 28f to 8f, 50f to 70f, 6f to 70f)
    spots.forEachIndexed { i, (sx, sy) ->
        val phase = ((clock + i * 377L) % 1_400L) / 1_400f
        val a = sin(phase * PI).toFloat()
        if (a <= .05f) return@forEachIndexed
        val c = Offset(sx * u, sy * u)
        val arm = u * (1f + 2f * a)
        drawRect(rarity.glow.copy(alpha = a), Offset(c.x - u / 2, c.y - arm), Size(u, arm * 2))
        drawRect(rarity.glow.copy(alpha = a), Offset(c.x - arm, c.y - u / 2), Size(arm * 2, u))
        drawRect(Color.White.copy(alpha = a), Offset(c.x - u / 2, c.y - u / 2), Size(u, u))
    }
}

/** Uncommon: little green motes drifting up through the art window. */
private fun DrawScope.risingMotes(clock: Long, u: Float, rarity: Rarity) {
    for (i in 0 until 7) {
        val period = 2_600L + i * 230L
        val t = ((clock + i * 811L) % period) / period.toFloat()
        val x = (8 + (i * 37 % 40)) * u + sin(t * 6 + i) * u
        val y = (50 - t * 44) * u
        val a = sin(t * PI).toFloat() * .8f
        drawRect(rarity.glow.copy(alpha = a), Offset(x, y), Size(u, u))
    }
}

/** Rare: a bright scanline rolling down the art window, like an old CRT. */
private fun DrawScope.scanline(clock: Long, u: Float, rarity: Rarity) {
    val t = (clock % 2_200L) / 2_200f
    val y = (4 + t * 48) * u
    clipRect(4 * u, 4 * u, 52 * u, 52 * u) {
        drawRect(rarity.color.copy(alpha = .35f), Offset(4 * u, y), Size(48 * u, u))
        drawRect(rarity.glow.copy(alpha = .15f), Offset(4 * u, y - 2 * u), Size(48 * u, 2 * u))
    }
}

/** Rare: the frame's corner brackets flash in turn. */
private fun DrawScope.cornerBlink(clock: Long, u: Float, rarity: Rarity) {
    val which = ((clock / 350L) % 4).toInt()
    val corners = listOf(Offset(5 * u, 5 * u), Offset(48 * u, 5 * u), Offset(48 * u, 48 * u), Offset(5 * u, 48 * u))
    val c = corners[which]
    drawRect(Color.White.copy(alpha = .9f), c, Size(3 * u, u))
    drawRect(Color.White.copy(alpha = .9f), c, Size(u, 3 * u))
    drawRect(rarity.glow.copy(alpha = .5f), c - Offset(u, u), Size(5 * u, 5 * u), alpha = .4f)
}

/** Epic: purple sparkles orbiting the beast, passing behind and in front of it. */
private fun DrawScope.orbit(clock: Long, u: Float, rarity: Rarity, front: Boolean) {
    val center = Offset(28 * u, 28 * u)
    for (i in 0 until 4) {
        val a = clock / 900.0 + i * PI / 2
        val depth = sin(a)
        if ((depth > 0) != front) continue
        val p = center + Offset((kotlin.math.cos(a) * 20 * u).toFloat(), (depth * 6 * u).toFloat())
        val s = u * (if (front) 2f else 1.2f)
        drawRect(rarity.glow.copy(alpha = if (front) 1f else .5f), Offset(p.x - s / 2, p.y - s * 1.5f), Size(s, s * 3))
        drawRect(rarity.glow.copy(alpha = if (front) 1f else .5f), Offset(p.x - s * 1.5f, p.y - s / 2), Size(s * 3, s))
    }
}

/** Legendary: slowly turning golden rays behind the beast. */
private fun DrawScope.sunburst(clock: Long, u: Float, rarity: Rarity) {
    val center = Offset(28 * u, 28 * u)
    val spin = clock / 4_000.0
    clipRect(4 * u, 4 * u, 52 * u, 52 * u) {
        for (i in 0 until 10) {
            val a = spin + i * 2 * PI / 10
            val b = a + PI / 18
            val r = 50 * u
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(center.x, center.y)
                lineTo(center.x + kotlin.math.cos(a).toFloat() * r, center.y + sin(a).toFloat() * r)
                lineTo(center.x + kotlin.math.cos(b).toFloat() * r, center.y + sin(b).toFloat() * r)
                close()
            }
            drawPath(path, rarity.glow.copy(alpha = .22f))
        }
    }
}
