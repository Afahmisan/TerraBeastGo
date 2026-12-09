package id.lumentrail.game.ui.catching

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import id.lumentrail.game.domain.Rarity
import id.lumentrail.game.ui.kit.color
import id.lumentrail.game.ui.kit.glow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Capture effects tinted and scaled by rarity: the beam that pulls the beast in, the aura while
 * the orb wobbles, and the burst on success or breakout. A Common catch is a modest puff of grey;
 * a Legendary one floods the screen with gold.
 */
@Composable
internal fun CaptureFx(
    rarity: Rarity, orb: Offset, beastTop: Float, orbPx: Float, clock: Long,
    beam: Float, aura: Boolean, burst: Float, breakout: Float, modifier: Modifier
) {
    Canvas(modifier) {
        val px = size.minDimension / 160f          // one "art pixel"
        val tier = rarity.ordinal
        if (beam > 0f && beam < 1f) drawBeam(rarity, orb, beastTop, orbPx, beam)
        if (aura) drawAura(rarity, orb, orbPx, clock, px)
        if (burst > 0f) {
            if (tier >= Rarity.EPIC.ordinal && burst < .3f) {
                drawRect(rarity.glow.copy(alpha = (.3f - burst) * (if (tier == 4) 2.4f else 1.4f)))
            }
            drawShards(rarity, orb, orbPx * (1.6f + tier * .55f), burst, 8 + tier * 6, px)
            drawCircle(rarity.color.copy(alpha = (1f - burst) * .9f), orbPx * (.4f + burst * (1.2f + tier * .4f)), orb,
                style = Stroke(px * (3f + tier)))
        }
        if (breakout > 0f && breakout < 1f) {
            drawCircle(rarity.color.copy(alpha = 1f - breakout), orbPx * (.3f + breakout * 1.8f), orb, style = Stroke(px * 3))
            drawShards(rarity, orb, orbPx * 1.4f, breakout, 6 + tier * 2, px)
        }
    }
}

private fun DrawScope.drawBeam(rarity: Rarity, orb: Offset, top: Float, orbPx: Float, t: Float) {
    val fade = sin(t * PI).toFloat()
    val w = orbPx * (.35f + rarity.ordinal * .08f) * fade
    drawRect(rarity.color.copy(alpha = .55f * fade), Offset(orb.x - w, top), Size(w * 2, orb.y - top))
    drawRect(Color.White.copy(alpha = .8f * fade), Offset(orb.x - w * .35f, top), Size(w * .7f, orb.y - top))
}

private fun DrawScope.drawAura(rarity: Rarity, orb: Offset, orbPx: Float, clock: Long, px: Float) {
    val tier = rarity.ordinal
    val pulse = .5f + .5f * sin(clock / 180.0).toFloat()
    val r = orbPx * (.42f + .06f * pulse)
    drawCircle(rarity.color.copy(alpha = .18f + .1f * tier * pulse / 4f + .1f), r * (1.2f + tier * .12f), orb)
    drawCircle(rarity.glow.copy(alpha = .7f), r, orb, style = Stroke(px * 2))
    // Rising motes: more of them, and faster, the rarer the beast.
    val motes = 3 + tier * 3
    val period = 1_300L - tier * 150L
    for (i in 0 until motes) {
        val phase = ((clock + i * 211L) % period) / period.toFloat()
        val x = orb.x + sin(i * 2.39 + phase * 3).toFloat() * orbPx * .6f
        val y = orb.y - phase * orbPx * (1.4f + tier * .3f)
        val s = px * (2.5f + (i % 2))
        drawRect((if (i % 3 == 0) Color.White else rarity.glow).copy(alpha = 1f - phase), Offset(x - s / 2, y - s / 2), Size(s, s))
    }
    // Epic and Legendary orbs are circled by sparks.
    if (rarity >= Rarity.EPIC) for (i in 0 until tier) {
        val a = clock / 260.0 + i * 2 * PI / tier
        val c = Offset(orb.x + cos(a).toFloat() * orbPx * .75f, orb.y + sin(a).toFloat() * orbPx * .35f)
        val s = px * 4
        drawRect(rarity.glow, Offset(c.x - s / 2, c.y - s / 2), Size(s, s))
        drawRect(Color.White, Offset(c.x - s / 4, c.y - s / 4), Size(s / 2, s / 2))
    }
}

private fun DrawScope.drawShards(rarity: Rarity, at: Offset, reach: Float, t: Float, count: Int, px: Float) {
    val palette = listOf(rarity.color, rarity.glow, Color.White)
    for (i in 0 until count) {
        val a = i * 2 * PI / count + i * .37
        val d = reach * t * (.7f + (i % 3) * .15f)
        val s = px * (5f - 3f * t) * (if (i % 4 == 0) 1.5f else 1f)
        val c = Offset(at.x + cos(a).toFloat() * d, at.y + sin(a).toFloat() * d - t * t * reach * .2f)
        drawRect(palette[i % palette.size].copy(alpha = (1f - t).coerceIn(0f, 1f)), Offset(c.x - s / 2, c.y - s / 2), Size(s, s))
    }
}
