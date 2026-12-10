package id.lumentrail.game.ui.battle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import id.lumentrail.game.domain.SkillCard
import id.lumentrail.game.domain.Rarity
import androidx.compose.ui.draw.drawBehind
import id.lumentrail.game.ui.kit.glow
import id.lumentrail.game.ui.kit.color
import id.lumentrail.game.ui.kit.darken
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.data.MonsterEntity
import id.lumentrail.game.domain.BattleEngine
import id.lumentrail.game.domain.Challenge
import id.lumentrail.game.domain.ChallengeKind
import id.lumentrail.game.domain.Item
import id.lumentrail.game.data.Reward
import id.lumentrail.game.ui.kit.ArtImage
import id.lumentrail.game.ui.kit.Arts
import id.lumentrail.game.ui.kit.BeastSprite
import id.lumentrail.game.ui.kit.BodyText
import id.lumentrail.game.ui.kit.ElementChip
import id.lumentrail.game.ui.kit.HpBar
import id.lumentrail.game.ui.kit.ItemIcon
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.RewardList
import id.lumentrail.game.ui.kit.SegmentBar
import id.lumentrail.game.ui.kit.TrainerSprite
import id.lumentrail.game.ui.kit.pixelPanel
import kotlin.math.cos
import kotlin.math.sin

/** Floating damage numbers and callouts. */
internal data class Floater(val id: Int, val text: String, val color: Color, val onFoe: Boolean, val born: Long)

/** A burst of square "pixels" thrown out from a hit, tinted with the attacker's element. */
internal data class Burst(val id: Int, val color: Color, val big: Boolean, val born: Long)

internal const val BURST_MS = 480L

@Composable
internal fun BurstLayer(bursts: List<Burst>, clock: Long, modifier: Modifier) {
    Canvas(modifier) {
        val center = Offset(size.width / 2, size.height * .55f)
        val unit = size.width / 40f
        bursts.forEach { b ->
            val t = ((clock - b.born) / BURST_MS.toFloat()).coerceIn(0f, 1f)
            val count = if (b.big) 16 else 9
            val reach = size.width * (if (b.big) .62f else .38f) * t
            val sq = unit * (if (b.big) 3f else 2f) * (1f - t * .6f)
            for (i in 0 until count) {
                val a = i * 2 * Math.PI / count + b.id
                val p = center + Offset((cos(a) * reach).toFloat(), (sin(a) * reach).toFloat())
                drawRect(Color.White.copy(alpha = 1f - t), p - Offset(sq * .7f, sq * .7f), Size(sq * 1.4f, sq * 1.4f))
                drawRect(b.color.copy(alpha = 1f - t), p - Offset(sq / 2, sq / 2), Size(sq, sq))
            }
        }
    }
}

/** The opponent's status box: name, level, HP and how many beasts they have left. */
@Composable
internal fun FoeStatus(engine: BattleEngine, shownFoe: Int, hp: Int, challenge: Challenge, modifier: Modifier) {
    // The engine is plain mutable state, so the HP is passed in as a value: that's what makes this redraw.
    val foe = engine.foes[shownFoe]
    val shownHp by animateIntAsState(hp, tween(450), label = "foeHp")
    Column(modifier.pixelPanel().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText(foe.stats.species.name.uppercase(), Modifier.weight(1f), size = 10.sp, maxLines = 1)
            PixelText("Lv${foe.stats.level}", size = 8.sp, color = Px.Slate)
        }
        Spacer(Modifier.height(6.dp))
        HpBar(shownHp, foe.maxHp, Modifier.fillMaxWidth())
        if (challenge.kind != ChallengeKind.RAID) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                engine.foes.forEach { f -> PartyDot(f.alive) }
                Spacer(Modifier.width(6.dp))
                ElementChip(foe.stats.species.element)
            }
        }
    }
}

@Composable
private fun PartyDot(alive: Boolean) = ItemIcon(Item.ORB, Modifier.size(14.dp), alpha = if (alive) 1f else .25f)

/** Your active beast: HP, energy toward the special move. */
@Composable
internal fun PlayerStatus(engine: BattleEngine, shown: Int, hp: Int, energy: Int, team: List<MonsterEntity>, modifier: Modifier) {
    val f = engine.fighters[shown]
    val shownHp by animateIntAsState(hp, tween(350), label = "playerHp")
    Column(modifier.pixelPanel().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText(team[shown].displayName.uppercase(), Modifier.weight(1f), size = 9.sp, maxLines = 1)
            PixelText("Lv${f.stats.level}", size = 8.sp, color = Px.Slate)
        }
        Spacer(Modifier.height(6.dp))
        HpBar(shownHp, f.maxHp, Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelText("EN", size = 7.sp, color = Px.Slate)
            Spacer(Modifier.width(4.dp))
            SegmentBar(energy / 100f, Modifier.weight(1f), color = Px.Cyan, segments = 5, height = 10.dp)
            Spacer(Modifier.width(6.dp))
            PixelText("$hp/${f.maxHp}", size = 7.sp)
        }
    }
}

/** Bench buttons: tap a teammate to swap in for a better matchup. */
@Composable
internal fun SwitchBar(engine: BattleEngine, team: List<MonsterEntity>, clock: Long, live: Boolean, onSwitch: (Int) -> Unit) {
    val foeElement = engine.activeFoe.stats.species.element
    val cooldown = ((engine.switchReadyAt - clock) / 1000 + 1).toInt()
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        team.forEachIndexed { i, m ->
            val f = engine.fighters[i]
            val active = i == engine.active
            val enabled = live && engine.canSwitch(i, clock)
            val effect = m.species.element.against(foeElement)
            Box(
                Modifier.size(54.dp)
                    .pixelPanel(fill = when { active -> Px.Yellow; !f.alive -> Px.Slate; effect > 1.0 -> Px.Lime; else -> Px.Paper })
                    .clickable(enabled = enabled) { onSwitch(i) }
                    .semantics { contentDescription = "Switch to ${m.displayName}" },
                contentAlignment = Alignment.Center
            ) {
                BeastSprite(m.speciesId, Modifier.size(40.dp), shiny = m.shiny, alpha = if (f.alive) 1f else .3f)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp).background(Px.Ink)) {
                    Box(Modifier.fillMaxWidth(f.hp / f.maxHp.toFloat()).height(4.dp).background(if (f.hp * 4 < f.maxHp) Px.Red else Px.Green))
                }
                if (!active && f.alive && cooldown > 0 && engine.switchReadyAt > clock) {
                    Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                        PixelText("$cooldown", size = 10.sp, color = Px.White)
                    }
                }
            }
        }
    }
}

/** Win/lose card with rewards, the bonus catch after arena wins, and a rematch after losses. */
@Composable
internal fun ResultCard(
    won: Boolean, timeUp: Boolean, challenge: Challenge, reward: Reward?, foeName: String, battle: BattleEngine,
    onContinue: () -> Unit, onBonus: () -> Unit, onRetry: () -> Unit
) {
    Box(Modifier.fillMaxSize().background(Color(0xAA000000)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(24.dp).fillMaxWidth().pixelPanel().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PixelText(if (won) "VICTORY!" else if (timeUp) "TIME UP!" else "DEFEATED…", size = 18.sp, color = if (won) Px.Green else Px.Red)
            challenge.trainer?.let { t ->
                TrainerSprite(t.avatar, Modifier.size(width = 48.dp, height = 96.dp))
                BodyText("${t.title}: “${if (won) defeatLine(t.title) else winLine(t.title)}”", align = TextAlign.Center)
            } ?: BeastSprite(challenge.foes.first().speciesId, Modifier.size(96.dp), silhouette = !won)
            PixelText("DODGES ${battle.dodges} · PERFECT ${battle.perfectDodges} · DAMAGE ${battle.damageTaken}",
                size = 6.sp, color = Px.Slate, align = TextAlign.Center)
            if (won) {
                reward?.let { RewardList(it) } ?: BodyText("Saving rewards…")
                if (challenge.kind == ChallengeKind.RAID) {
                    PixelButton("BONUS CATCH", onBonus, Modifier.fillMaxWidth(), color = Px.Yellow, enabled = reward != null,
                        leading = { ArtImage(Arts.sparkle, Modifier.size(18.dp)) })
                }
            } else {
                BodyText("Tip: swap in beasts strong against $foeName, and swipe to dodge the big attacks marked “!!”.", align = TextAlign.Center)
                PixelButton("TRY AGAIN", onRetry, Modifier.fillMaxWidth(), color = Px.Yellow)
            }
            PixelButton(if (won) "CONTINUE" else "BACK", onContinue, Modifier.fillMaxWidth(), color = Px.Paper, enabled = !won || reward != null)
        }
    }
}

private fun defeatLine(title: String) = listOf(
    "Whoa, you're the real deal!", "I'll train harder. Take this!", "Your beasts trust you. I can tell.",
    "Lost fair and square. Nice moves!"
)[Math.floorMod(title.hashCode(), 4)]

private fun winLine(title: String) = listOf(
    "Come back when you're stronger!", "Not bad! Try a different team.", "Type matchups matter, rookie!",
    "Better luck next time!"
)[Math.floorMod(title.hashCode(), 4)]

/** Active status effects, enrage and remaining shields, shown under the foe's name plate. */
@Composable
internal fun StatusChips(engine: BattleEngine, clock: Long) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (engine.enraged) Chip("ENRAGED", Px.Red, Px.White)
        engine.foeStatuses(clock).forEach { Chip(it.label.uppercase(), Px.Orange, Px.Ink) }
        if (engine.challenge.kind == ChallengeKind.RIVAL && engine.shields > 0) Chip("SHIELD x${engine.shields}", Px.Sky, Px.Ink)
    }
}

@Composable
private fun Chip(text: String, fill: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color) =
    PixelText(text, Modifier.pixelPanel(fill = fill, shadow = false).padding(horizontal = 6.dp, vertical = 3.dp), size = 7.sp, color = ink)

/** Combo counter: fast taps without getting hit raise damage. */
@Composable
internal fun ComboBadge(combo: Int, multiplier: Double) {
    Column(Modifier.pixelPanel(fill = Px.Ink).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PixelText("$combo", size = 16.sp, color = if (combo >= 20) Px.Orange else Px.Yellow)
        PixelText("COMBO x${"%.1f".format(java.util.Locale.US, multiplier)}", size = 6.sp, color = Px.White)
    }
}

/** One-tap heal for the active beast; limited per battle. */
@Composable
internal fun PotionButton(left: Int, usable: Boolean, onUse: () -> Unit) {
    val enabled = left > 0 && usable
    Box(
        Modifier.size(56.dp).pixelPanel(fill = if (enabled) Px.Paper else Px.Slate)
            .clickable(enabled = enabled, onClick = onUse).semantics { contentDescription = "Potion, $left left" },
        contentAlignment = Alignment.Center
    ) {
        ArtImage(Arts.potion, Modifier.size(30.dp), alpha = if (enabled) 1f else .4f)
        PixelText("$left", Modifier.align(Alignment.BottomEnd).padding(3.dp), size = 8.sp, color = Px.Ink)
    }
}

/**
 * The hand of skill cards, framed in their rarity colour. A card lights up once there's enough
 * card power to play it; the meter on top fills over time, with hits and with perfect dodges.
 */
@Composable
internal fun SkillHand(engine: BattleEngine, power: Int, live: Boolean, clock: Long, onPlay: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.width(92.dp).pixelPanel(fill = Px.Ink, shadow = false).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            PixelText("⚡", size = 7.sp, color = Px.Yellow)
            Spacer(Modifier.width(3.dp))
            SegmentBar(power / 100f, Modifier.weight(1f), color = Px.Yellow, segments = 10, height = 7.dp)
        }
        engine.hand.forEachIndexed { i, card ->
            val ready = live && power >= card.cost
            val rarity = card.rarity
            val pulse = if (ready) 1f + sin(clock / 150.0 + i).toFloat() * .04f else 1f
            Column(
                Modifier.width(92.dp)
                    .graphicsLayer { scaleX = pulse; scaleY = pulse; alpha = if (ready) 1f else .8f }
                    .pixelPanel(fill = darken(rarity.color, if (ready) .55f else .28f), rim = if (ready) rarity.color else darken(rarity.color, .6f), shadow = ready)
                    .clickable(enabled = ready) { onPlay(i) }
                    .semantics { contentDescription = "${card.label}, ${rarity.label} skill card, costs ${card.cost}. ${card.description}" }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(rarity.color))
                    Spacer(Modifier.width(4.dp))
                    PixelText(card.label.uppercase(), Modifier.weight(1f), size = 6.sp, color = Px.White, maxLines = 1)
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(rarity.label.uppercase(), Modifier.weight(1f), size = 5.sp, color = rarity.glow, maxLines = 1)
                    PixelText("⚡${card.cost}", size = 6.sp, color = if (ready) Px.Yellow else Px.Mist)
                }
            }
        }
    }
}

/** The card you just played, popping up and fading out. Rarer cards burst bigger. */
@Composable
internal fun PlayedCardBanner(card: SkillCard, t: Float, modifier: Modifier) {
    val rarity = card.rarity
    val grow = 1f + (1f - t) * (.15f + rarity.ordinal * .08f)
    Column(
        modifier.graphicsLayer { scaleX = grow; scaleY = grow; alpha = if (t < .7f) 1f else (1f - t) / .3f }
            .drawBehind {
                if (rarity >= Rarity.RARE) for (k in 1..3) {
                    val g = k * 6.dp.toPx() * (1f + t)
                    drawRect(rarity.color.copy(alpha = .25f / k), Offset(-g, -g), Size(size.width + g * 2, size.height + g * 2))
                }
            }
            .pixelPanel(fill = darken(rarity.color, .45f), rim = rarity.color)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PixelText(rarity.label.uppercase() + " CARD", size = 7.sp, color = rarity.glow)
        Spacer(Modifier.height(6.dp))
        PixelText(card.label.uppercase(), size = 14.sp, color = Px.White)
        Spacer(Modifier.height(6.dp))
        PixelText(card.description, size = 6.sp, color = Px.Mist, align = TextAlign.Center)
    }
}
