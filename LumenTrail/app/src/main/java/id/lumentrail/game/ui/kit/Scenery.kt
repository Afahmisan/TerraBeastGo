package id.lumentrail.game.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import id.lumentrail.game.domain.Element
import id.lumentrail.game.domain.Phase
import kotlin.math.sqrt
import kotlin.random.Random

private class Biome(val sky: List<Color>, val far: Color, val near: Color, val ground: Color, val groundDark: Color, val detail: Color)

private fun biome(element: Element): Biome = when (element) {
    Element.FIRE -> Biome(listOf(Px.Orange, Px.Yellow), Color(0xFF7D3A3A), Px.Red, Color(0xFF8A4A3A), Color(0xFF5D2A2A), Px.Orange)
    Element.WATER -> Biome(listOf(Px.Sky, Px.Cyan), Px.Blue, Px.Sky, Color(0xFFE9D8B4), Color(0xFFC9B48A), Px.White)
    Element.NATURE -> Biome(listOf(Px.Sky, Px.Cyan), Px.Teal, Px.Green, Px.Green, Color(0xFF257A4A), Px.Lime)
    Element.ELECTRIC -> Biome(listOf(Px.Navy, Px.Blue), Px.Night, Px.Slate, Color(0xFFD9C27A), Color(0xFFA8924F), Px.Yellow)
    Element.EARTH -> Biome(listOf(Px.Yellow, Color(0xFFFFE6B0)), Color(0xFFB47A4F), Color(0xFFC28E5C), Color(0xFFD9A66A), Color(0xFFA8784A), Color(0xFF8A5A3A))
    Element.FROST -> Biome(listOf(Px.Mist, Px.White), Px.Slate, Px.Mist, Px.White, Px.Cyan, Px.Sky)
    Element.SKY -> Biome(listOf(Px.Sky, Px.Cyan), Px.White, Px.Mist, Color(0xFFB8E0A0), Color(0xFF7FB870), Px.White)
    Element.SHADOW -> Biome(listOf(Px.Plum, Px.Navy), Px.Ink, Px.Night, Color(0xFF3D3060), Color(0xFF2A2045), Color(0xFFA05BC8))
}

private fun tintFor(phase: Phase): Pair<Color, Float> = when (phase) {
    Phase.DAY -> Color.Transparent to 0f
    Phase.DUSK -> Px.Orange to .22f
    Phase.NIGHT -> Px.Navy to .45f
}

private fun mix(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

/**
 * A blocky battle backdrop in the style of handheld games: banded sky, layered hills,
 * a textured ground and an oval platform where the beast stands.
 * [platformY] is the platform centre as a fraction of height; [secondPlatformY] adds a near-left one.
 */
@Composable
fun Scenery(element: Element, phase: Phase, modifier: Modifier, platformY: Float = .5f, secondPlatformY: Float? = null) {
    Canvas(modifier) {
        val b = biome(element)
        val (tint, amount) = tintFor(phase)
        fun c(color: Color) = if (amount == 0f) color else mix(color, tint, amount)
        val px = (size.width / 96f).coerceAtLeast(2f) // one "art pixel"
        val horizon = size.height * (platformY - .12f)

        // Sky: hard-edged colour bands.
        val bands = 7
        for (i in 0 until bands) {
            val t = i / (bands - 1f)
            val color = c(if (phase == Phase.NIGHT) mix(Px.Ink, Px.Navy, t) else mix(b.sky[0], b.sky[1], t))
            val top = horizon * i / bands
            drawRect(color, Offset(0f, top), Size(size.width, horizon / bands + 1))
        }
        val r = Random(element.ordinal * 31 + phase.ordinal)
        if (phase == Phase.NIGHT) repeat(40) {
            drawRect(Px.White, Offset(snap(r.nextFloat() * size.width, px), snap(r.nextFloat() * horizon * .8f, px)), Size(px, px))
        } else repeat(4) { cloud(r.nextFloat() * size.width, horizon * (.1f + r.nextFloat() * .5f), px * (3 + r.nextInt(3)), c(Px.White)) }

        // Far and near hills as stepped silhouettes.
        hills(horizon, px * 18, px * 6, c(b.far), r)
        hills(horizon, px * 10, px * 4, c(b.near), r)

        // Ground with stripes of texture.
        drawRect(c(b.ground), Offset(0f, horizon), Size(size.width, size.height - horizon))
        var y = horizon + px * 3
        var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else px * 6
            while (x < size.width) {
                drawRect(c(b.groundDark), Offset(x, y), Size(px * 3, px))
                x += px * 12
            }
            y += px * 4 + row * px * .6f
            row++
        }

        // Platforms: pixel ovals.
        platform(size.width / 2, size.height * platformY, size.width * .36f, px, c(b.groundDark), c(b.detail))
        // An optional near-left platform for the player's beast in battles.
        secondPlatformY?.let { platform(size.width * .28f, size.height * it, size.width * .3f, px, c(b.groundDark), c(b.detail)) }
    }
}

private fun snap(v: Float, px: Float) = (v / px).toInt() * px

private fun DrawScope.cloud(x: Float, y: Float, unit: Float, color: Color) {
    drawRect(color, Offset(snap(x, unit / 3), snap(y, unit / 3)), Size(unit * 4, unit))
    drawRect(color, Offset(snap(x + unit, unit / 3), snap(y - unit * .7f, unit / 3)), Size(unit * 2, unit))
}

private fun DrawScope.hills(base: Float, height: Float, step: Float, color: Color, r: Random) {
    var x = -step * r.nextInt(4).toFloat()
    while (x < size.width) {
        val h = height * (.4f + r.nextFloat() * .6f)
        val width = step * (4 + r.nextInt(5))
        // Stair-stepped mound.
        val tiers = 4
        for (t in 0 until tiers) {
            val inset = width * t / (tiers * 2.6f)
            drawRect(color, Offset(x + inset, base - h * (t + 1) / tiers), Size(width - inset * 2, h / tiers + 1))
        }
        x += width * .75f
    }
}

private fun DrawScope.platform(cx: Float, cy: Float, radiusX: Float, px: Float, dark: Color, light: Color) {
    val radiusY = radiusX * .26f
    val rows = (radiusY * 2 / px).toInt()
    for (i in 0..rows) {
        val dy = -radiusY + i * px
        val half = radiusX * sqrt((1 - (dy / radiusY) * (dy / radiusY)).coerceAtLeast(0f))
        val color = if (i < rows / 2) light else dark
        drawRect(color, Offset(snap(cx - half, px), cy + dy), Size(snap(half * 2, px), px + 1))
    }
}
