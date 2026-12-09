package id.lumentrail.game.ui.battle

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import id.lumentrail.game.domain.Element
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.SpriteBank
import id.lumentrail.game.ui.kit.lighten
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** How long a projectile takes to cross the field. Impacts land when it arrives. */
internal const val SHOT_MS = 200L
internal const val ENEMY_SHOT_MS = 260L
private const val IMPACT_MS = 420L
private const val CHARGED_IMPACT_MS = 700L

/** A move in flight. A missed shot sails past its target and fades out. */
internal data class Shot(val id: Int, val element: Element, val charged: Boolean, val fromFoe: Boolean,
                         val born: Long, val flightMs: Long = SHOT_MS, val missed: Boolean = false)

/** The element-specific splash where a move connects. */
internal data class Impact(val id: Int, val element: Element, val charged: Boolean, val onFoe: Boolean, val start: Long) {
    val duration get() = if (charged) CHARGED_IMPACT_MS else IMPACT_MS
}

internal fun Shot.alive(now: Long) = now - born < (if (missed) flightMs * 2 else flightMs)
internal fun Impact.alive(now: Long) = now - start < duration

/** The sprite strips under assets/fx. Every frame is square, so frame count = width / height. */
internal class FxSheets(private val sheets: Map<String, ImageBitmap>) {
    fun projectile(e: Element) = sheets.getValue("proj_${e.name.lowercase()}")
    fun impact(e: Element) = sheets["hit_${e.name.lowercase()}"]
    val burn get() = sheets.getValue("burn")
    val shield get() = sheets.getValue("shield")
}

@Composable
internal fun rememberFxSheets(): FxSheets {
    val context = LocalContext.current
    return remember {
        val names = Element.entries.map { "proj_${it.name.lowercase()}" } +
            listOf("hit_fire", "hit_water", "hit_electric", "hit_shadow", "burn", "shield")
        FxSheets(names.associateWith { SpriteBank.bitmap(context, "fx/$it.png").asImageBitmap() })
    }
}

/** Everything the battle draws on top of the beasts: shots, impacts and lingering status effects. */
@Composable
internal fun BattleFxLayer(
    fx: FxSheets, clock: Long, shots: List<Shot>, impacts: List<Impact>,
    foeAt: Offset, playerAt: Offset, foeSize: Float,
    incoming: Shot?, incomingProgress: Float,
    burning: Boolean, soaked: Boolean, frozen: Boolean, shieldAge: Long?,
    modifier: Modifier
) {
    Canvas(modifier) {
        val px = foeSize / 64f
        if (burning) drawFlames(fx.burn, foeAt, foeSize, clock)
        if (soaked) drawDrips(foeAt, foeSize, clock, px)
        if (frozen) drawFrost(foeAt, foeSize, clock, px)
        shots.forEach { s ->
            val from = if (s.fromFoe) foeAt else playerAt
            val to = if (s.fromFoe) playerAt else foeAt
            val t = (clock - s.born) / s.flightMs.toFloat()
            drawShot(fx, s, from, to, t, px)
        }
        incoming?.let { drawShot(fx, it, foeAt, playerAt, incomingProgress, px) }
        impacts.forEach { i ->
            val t = (clock - i.start) / i.duration.toFloat()
            if (t >= 0f) drawImpact(fx, i, if (i.onFoe) foeAt else playerAt, t.coerceAtMost(1f), px)
        }
        shieldAge?.let { age ->
            if (age < 700) drawStrip(fx.shield, ((age / 700f) * frameCount(fx.shield)).toInt(), foeAt, foeSize * 1.1f, alpha = 1f - age / 900f)
        }
    }
}

private fun frameCount(sheet: ImageBitmap) = (sheet.width / sheet.height).coerceAtLeast(1)

private fun DrawScope.drawStrip(sheet: ImageBitmap, frame: Int, center: Offset, size: Float, alpha: Float = 1f) {
    val side = sheet.height
    val f = frame.coerceIn(0, frameCount(sheet) - 1)
    val s = size.roundToInt()
    drawImage(sheet, IntOffset(f * side, 0), IntSize(side, side),
        IntOffset((center.x - size / 2).roundToInt(), (center.y - size / 2).roundToInt()), IntSize(s, s),
        alpha = alpha.coerceIn(0f, 1f), filterQuality = FilterQuality.None)
}

private fun DrawScope.drawShot(fx: FxSheets, s: Shot, from: Offset, to: Offset, t: Float, px: Float) {
    if (t < 0f) return
    val dir = to - from
    val pos = from + dir * t          // past 1.0 a miss keeps flying beyond the target
    val alpha = if (t > 1f) 2f - t else 1f
    val angle = Math.toDegrees(atan2(dir.y, dir.x).toDouble()).toFloat()
    val size = px * (if (s.charged) 44f else 26f)
    val sheet = fx.projectile(s.element)
    // A short trail of fading after-images sells the speed.
    for (k in 2 downTo 0) {
        val back = pos - dir * (k * .06f)
        rotate(angle, back) {
            drawStrip(sheet, ((t * 12).toInt() + k), back, size * (1f - k * .18f), alpha * (1f - k * .35f))
        }
    }
    if (s.charged) drawCircle(Px.element(s.element).copy(alpha = .35f * alpha), size * .55f, pos)
}

private fun DrawScope.drawImpact(fx: FxSheets, i: Impact, at: Offset, t: Float, px: Float) {
    val color = Px.element(i.element)
    val scale = if (i.charged) 1.7f else .7f
    if (i.charged && t < .35f) {
        // A full-screen flash in the move's colour.
        drawRect(lighten(color, .3f).copy(alpha = (.35f - t) * 1.1f))
        if (i.element == Element.ELECTRIC) drawLightning(at, t, px)
    }
    fx.impact(i.element)?.let { sheet ->
        val size = px * 64f * scale * (if (i.element == Element.FIRE) 1.25f else 1f)
        val center = if (i.element == Element.WATER) at + Offset(0f, px * 14f) else at
        drawStrip(sheet, (t * frameCount(sheet)).toInt(), center, size)
    }
    when (i.element) {
        Element.NATURE -> drawLeaves(at, t, px * scale, if (i.charged) 18 else 9)
        Element.EARTH -> drawRocks(at, t, px * scale, if (i.charged) 16 else 8)
        Element.FROST -> drawShards(at, t, px * scale, if (i.charged) 14 else 8)
        Element.SKY -> drawGust(at, t, px * scale)
        Element.SHADOW -> drawCircle(Color(0xFF2A0F3D).copy(alpha = .5f * (1f - t)), px * scale * 34f * t, at)
        Element.FIRE -> drawEmbers(at, t, px * scale, if (i.charged) 14 else 6)
        else -> Unit
    }
}

private fun DrawScope.square(c: Offset, s: Float, color: Color) =
    drawRect(color, Offset(c.x - s / 2, c.y - s / 2), Size(s, s))

private fun DrawScope.drawLeaves(at: Offset, t: Float, px: Float, n: Int) {
    val greens = listOf(Color(0xFF38B764), Color(0xFFA7F070), Color(0xFF257179))
    for (k in 0 until n) {
        val a = k * 2 * PI / n + t * 2
        val d = px * 36f * t
        val c = Offset(at.x + cos(a).toFloat() * d, at.y + sin(a).toFloat() * d + t * t * px * 20f)
        rotate(t * 540f + k * 40f, c) {
            drawRect(greens[k % 3].copy(alpha = 1f - t), Offset(c.x - px * 3, c.y - px * 1.5f), Size(px * 6, px * 3))
        }
    }
}

private fun DrawScope.drawRocks(at: Offset, t: Float, px: Float, n: Int) {
    val browns = listOf(Color(0xFF8B5A2B), Color(0xFFC08A4D), Color(0xFF5A3A1E))
    for (k in 0 until n) {
        val a = -PI / 2 + (k - n / 2f) * .32
        val v = px * (26f + (k % 3) * 8f)
        val c = Offset(at.x + cos(a).toFloat() * v * t, at.y + sin(a).toFloat() * v * t + px * 70f * t * t)
        square(c, px * (4f + k % 3), browns[k % 3].copy(alpha = 1f - t * .7f))
    }
    drawRect(Color(0x55C08A4D).copy(alpha = .4f * (1f - t)), Offset(at.x - px * 40, at.y + px * 18), Size(px * 80, px * 8))
}

private fun DrawScope.drawShards(at: Offset, t: Float, px: Float, n: Int) {
    for (k in 0 until n) {
        val a = k * 2 * PI / n
        val c = Offset(at.x + cos(a).toFloat() * px * 34f * t, at.y + sin(a).toFloat() * px * 34f * t)
        rotate(Math.toDegrees(a).toFloat(), c) {
            drawRect((if (k % 2 == 0) Color.White else Px.Cyan).copy(alpha = 1f - t), Offset(c.x - px * 5, c.y - px), Size(px * 10, px * 2))
        }
    }
    if (t < .5f) drawCircle(Color.White.copy(alpha = .6f - t), px * 20f * (1 + t), at, style = Stroke(px * 2))
}

private fun DrawScope.drawGust(at: Offset, t: Float, px: Float) {
    for (k in 0 until 3) {
        val r = px * (12f + k * 9f) * (.5f + t)
        drawArc(Color.White.copy(alpha = (1f - t) * .9f), t * 360f + k * 120f, 220f, false,
            Offset(at.x - r, at.y - r), Size(r * 2, r * 2), style = Stroke(px * 2.5f))
    }
}

private fun DrawScope.drawEmbers(at: Offset, t: Float, px: Float, n: Int) {
    for (k in 0 until n) {
        val x = at.x + ((k * 37) % 50 - 25) * px
        val y = at.y - px * 50f * t * (1f + (k % 3) * .3f)
        square(Offset(x, y), px * 3, (if (k % 2 == 0) Px.Yellow else Px.Orange).copy(alpha = 1f - t))
    }
}

/** A jagged bolt from the top of the screen down onto the target. */
private fun DrawScope.drawLightning(at: Offset, t: Float, px: Float) {
    val path = Path().apply {
        moveTo(at.x + px * 10, 0f)
        var y = 0f
        var k = 0
        while (y < at.y) {
            y += px * 18
            lineTo(at.x + (if (k++ % 2 == 0) -px * 12 else px * 12), y.coerceAtMost(at.y))
        }
    }
    val a = 1f - t / .35f
    drawPath(path, Px.Yellow.copy(alpha = a), style = Stroke(px * 7))
    drawPath(path, Color.White.copy(alpha = a), style = Stroke(px * 3))
}

private fun DrawScope.drawFlames(sheet: ImageBitmap, at: Offset, size: Float, clock: Long) {
    val n = frameCount(sheet)
    for (k in 0 until 3) {
        val c = at + Offset((k - 1) * size * .28f, size * .3f - (k % 2) * size * .08f)
        drawStrip(sheet, ((clock / 90 + k * 3) % n).toInt(), c, size * .32f, alpha = .95f)
    }
}

private fun DrawScope.drawDrips(at: Offset, size: Float, clock: Long, px: Float) {
    for (k in 0 until 6) {
        val phase = ((clock + k * 173) % 700) / 700f
        val x = at.x + ((k * 29) % 60 - 30) / 64f * size
        val y = at.y - size * .4f + phase * size * .8f
        drawRect(Color(0xFF41A6F6).copy(alpha = 1f - phase), Offset(x, y), Size(px * 2, px * 5))
    }
}

private fun DrawScope.drawFrost(at: Offset, size: Float, clock: Long, px: Float) {
    for (k in 0 until 5) {
        val a = clock / 900.0 + k * 2 * PI / 5
        val c = Offset(at.x + cos(a).toFloat() * size * .45f, at.y + sin(a).toFloat() * size * .2f)
        val blink = .5f + .5f * sin(clock / 120.0 + k).toFloat()
        drawRect(Color.White.copy(alpha = blink), Offset(c.x - px * 2, c.y - px * .5f), Size(px * 4, px))
        drawRect(Color.White.copy(alpha = blink), Offset(c.x - px * .5f, c.y - px * 2), Size(px, px * 4))
    }
}
