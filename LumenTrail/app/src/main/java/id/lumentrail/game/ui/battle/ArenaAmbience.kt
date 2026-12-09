package id.lumentrail.game.ui.battle

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import id.lumentrail.game.domain.Element
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.lighten
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A special move's moment in the spotlight: the arena darkens and fills with its element. */
internal data class SpecialMoment(val element: Element, val start: Long, val byFoe: Boolean)

internal const val SPECIAL_MS = 1_300L

/**
 * Living background between the scenery and the beasts: drifting particles themed on the arena's
 * element, a dramatic spotlight while a special move plays, and a red warning pulse while the foe
 * charges one. Particles are pure functions of (index, clock), so there is no state to manage.
 */
@Composable
internal fun ArenaAmbience(
    arena: Element, clock: Long, special: SpecialMoment?, danger: Boolean,
    playerAt: Offset, foeAt: Offset, modifier: Modifier
) {
    Canvas(modifier) {
        val u = size.width / 180f                       // one "art pixel"
        drawParticles(arena, clock, 22, u, 1f, 0.75f)

        if (special != null) {
            val t = ((clock - special.start) / SPECIAL_MS.toFloat()).coerceIn(0f, 1f)
            if (t < 1f) {
                // Fade in fast, hold, fade out.
                val env = when { t < .12f -> t / .12f; t > .75f -> (1f - t) / .25f; else -> 1f }
                val color = Px.element(special.element)
                val from = if (special.byFoe) foeAt else playerAt
                val to = if (special.byFoe) playerAt else foeAt
                drawRect(Color(0xFF0B0C18).copy(alpha = .55f * env))
                drawRect(Brush.radialGradient(listOf(color.copy(alpha = .45f * env), Color.Transparent), from, size.maxDimension * .6f))
                drawSpeedLines(from, color, clock, env, u)
                // Shockwave rings rolling out of the target as the move lands.
                for (k in 0 until 3) {
                    val rt = (t * 1.6f - .35f - k * .15f)
                    if (rt in 0f..1f) drawCircle(lighten(color, .3f).copy(alpha = (1f - rt) * env), u * 20 + rt * size.width * .7f, to, style = Stroke(u * (4 - k)))
                }
                drawParticles(special.element, clock, 70, u, 2.2f, env)
            }
        }

        if (danger) {
            val pulse = .5f + .5f * sin(clock / 90.0).toFloat()
            val edge = Px.Red.copy(alpha = .45f * pulse)
            drawRect(Brush.verticalGradient(listOf(edge, Color.Transparent), 0f, size.height * .18f))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, edge), size.height * .82f, size.height))
            drawRect(Brush.horizontalGradient(listOf(edge, Color.Transparent), 0f, size.width * .2f))
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, edge), size.width * .8f, size.width))
        }
    }
}

/** Deterministic pseudo-random 0..1 for particle k, channel c. */
private fun rnd(k: Int, c: Int): Float {
    var x = k * 374761393 + c * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
}

private fun DrawScope.px(c: Offset, s: Float, color: Color) = drawRect(color, Offset(c.x - s / 2, c.y - s / 2), Size(s, s))

private fun DrawScope.drawParticles(e: Element, clock: Long, count: Int, u: Float, speed: Float, alpha: Float) {
    val w = size.width; val h = size.height
    for (k in 0 until count) {
        val x0 = rnd(k, 1) * w
        val off = rnd(k, 2)
        val v = (.6f + rnd(k, 3)) * speed
        val big = 1f + (k % 3) * .5f
        // Position along the particle's lifetime loop.
        fun loop(periodMs: Float) = ((clock * v / periodMs + off) % 1f)
        when (e) {
            Element.FIRE -> {           // embers rising and flickering
                val p = loop(3_200f)
                val c = Offset(x0 + sin(clock / 300.0 + k).toFloat() * u * 4, h * (1f - p))
                val flick = if ((clock / 80 + k) % 3 == 0L) Px.Yellow else Px.Orange
                px(c, u * 1.6f * big, flick.copy(alpha = alpha * (1f - p * .8f)))
            }
            Element.WATER -> {          // bubbles wobbling upward
                val p = loop(4_000f)
                val c = Offset(x0 + sin(clock / 400.0 + k).toFloat() * u * 6, h * (1f - p))
                drawCircle(Px.Cyan.copy(alpha = alpha * .8f * (1f - p * .5f)), u * 2.2f * big, c, style = Stroke(u * .8f))
                px(c + Offset(-u * big * .8f, -u * big * .8f), u * .8f, Color.White.copy(alpha = alpha * .8f))
            }
            Element.NATURE -> {         // leaves tumbling down
                val p = loop(5_000f)
                val c = Offset(x0 + sin(clock / 500.0 + k).toFloat() * u * 14, h * p)
                rotate((clock / 6f + k * 40) % 360f, c) {
                    drawRect((if (k % 2 == 0) Px.Green else Px.Lime).copy(alpha = alpha * .9f), Offset(c.x - u * 2 * big, c.y - u * big * .7f), Size(u * 4 * big, u * 1.4f * big))
                }
            }
            Element.ELECTRIC -> {       // sparks that blink in and out
                val slot = (clock / 140 + k * 7) / 6
                val x = rnd(k, slot.toInt()) * w; val y = rnd(k + 99, slot.toInt()) * h
                if ((clock / 140 + k) % 6 < 2) {
                    val col = (if (k % 2 == 0) Px.Yellow else Color.White).copy(alpha = alpha)
                    drawLine(col, Offset(x, y), Offset(x + u * 3 * big, y + u * 3), u)
                    drawLine(col, Offset(x + u * 3 * big, y + u * 3), Offset(x + u * big, y + u * 6), u)
                }
            }
            Element.EARTH -> {          // dust drifting sideways
                val p = loop(7_000f)
                val c = Offset(w * p, rnd(k, 4) * h + sin(clock / 700.0 + k).toFloat() * u * 5)
                px(c, u * 1.4f * big, Color(0xFFC08A4D).copy(alpha = alpha * .7f))
            }
            Element.FROST -> {          // snow falling
                val p = loop(6_000f)
                val c = Offset(x0 + sin(clock / 600.0 + k).toFloat() * u * 8, h * p)
                px(c, u * 1.4f * big, Color.White.copy(alpha = alpha * .9f))
                if (k % 4 == 0) { px(c + Offset(u * 1.6f, 0f), u * .7f, Color.White.copy(alpha = alpha * .6f)); px(c - Offset(u * 1.6f, 0f), u * .7f, Color.White.copy(alpha = alpha * .6f)) }
            }
            Element.SKY -> {            // gusts streaking across
                val p = loop(1_800f)
                val y = rnd(k, 5) * h
                val x = w * (p * 1.4f - .2f)
                drawLine(Color.White.copy(alpha = alpha * .6f * sin(p * PI).toFloat()), Offset(x, y), Offset(x + u * 18 * big, y), u * .8f)
            }
            Element.SHADOW -> {         // wisps curling upward
                val p = loop(5_500f)
                val c = Offset(x0 + sin(clock / 350.0 + k).toFloat() * u * 10, h * (1f - p))
                drawCircle(Color(0xFF8A4FBF).copy(alpha = alpha * .5f * sin(p * PI).toFloat()), u * 3 * big, c)
            }
        }
    }
}

/** Anime-style speed lines spinning out from the attacker. */
private fun DrawScope.drawSpeedLines(from: Offset, color: Color, clock: Long, env: Float, u: Float) {
    val n = 28
    val reach = size.maxDimension
    for (k in 0 until n) {
        val a = k * 2 * PI / n + clock / 900.0
        val inner = u * 30 + rnd(k, (clock / 60).toInt()) * u * 40
        val c = cos(a).toFloat(); val s = sin(a).toFloat()
        drawLine((if (k % 2 == 0) color else Color.White).copy(alpha = .35f * env),
            Offset(from.x + c * inner, from.y + s * inner), Offset(from.x + c * reach, from.y + s * reach), u * (1.5f + (k % 3)))
    }
}
