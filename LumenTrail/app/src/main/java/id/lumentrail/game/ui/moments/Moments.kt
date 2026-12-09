package id.lumentrail.game.ui.moments

import androidx.compose.animation.core.Animatable
import id.lumentrail.game.ui.kit.lighten
import id.lumentrail.game.ui.kit.glow
import id.lumentrail.game.ui.kit.color
import id.lumentrail.game.ui.kit.CardBack
import id.lumentrail.game.ui.kit.RarityCard
import id.lumentrail.game.domain.Rarity
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.data.MonsterEntity
import id.lumentrail.game.data.Reward
import id.lumentrail.game.domain.Dex
import id.lumentrail.game.domain.Shrine
import id.lumentrail.game.platform.LocalAudio
import id.lumentrail.game.platform.Music
import id.lumentrail.game.platform.PlayMusic
import id.lumentrail.game.platform.Sfx
import id.lumentrail.game.ui.GameViewModel
import id.lumentrail.game.ui.Screen
import id.lumentrail.game.ui.kit.ArtImage
import id.lumentrail.game.ui.kit.Arts
import id.lumentrail.game.ui.kit.Badge
import id.lumentrail.game.ui.kit.BeastSprite
import id.lumentrail.game.ui.kit.BodyText
import id.lumentrail.game.ui.kit.DialogueBox
import id.lumentrail.game.ui.kit.ElementChip
import id.lumentrail.game.ui.kit.ItemIcon
import id.lumentrail.game.ui.kit.OutlinedPixelText
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.RewardList
import id.lumentrail.game.ui.kit.checker
import id.lumentrail.game.ui.kit.darken
import id.lumentrail.game.ui.kit.pixelPanel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Rays of light behind a featured sprite. */
@Composable
private fun Rays(color: Color, modifier: Modifier) {
    var clock by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { clock = it } }
    androidx.compose.foundation.Canvas(modifier) {
        val c = center
        val r = size.minDimension
        val turn = (clock / 40L % 360).toFloat()
        for (i in 0 until 12) {
            val a = Math.toRadians((i * 30 + turn).toDouble())
            val b = Math.toRadians((i * 30 + 12 + turn).toDouble())
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(c.x, c.y)
                lineTo(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r)
                lineTo(c.x + cos(b).toFloat() * r, c.y + sin(b).toFloat() * r)
                close()
            }
            drawPath(path, color)
        }
    }
}

@Composable
private fun Stage(background: Color, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().checker(background, darken(background, .9f), 16.dp)) { content() }
}

@Composable
fun CaughtScreen(vm: GameViewModel, reward: Reward) {
    val m = reward.monster ?: return
    val rarity = m.species.rarity
    val audio = LocalAudio.current
    PlayMusic(Music.VICTORY)
    // The card arrives face down, then flips; rarer cards wait longer and land harder.
    val flip = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    var revealed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun reveal() {
        if (revealed) return
        revealed = true
        scope.launch {
            // Rarer cards rattle before they turn: none for Common, a long tremble for Legendary.
            repeat(rarity.ordinal * 2) { k ->
                val amp = 4f + k * 1.5f
                shake.animateTo(if (k % 2 == 0) amp else -amp, tween(55)); audio.sfx(Sfx.WOBBLE, 1f + k * .05f, .4f)
            }
            shake.animateTo(0f, tween(60))
            flip.animateTo(1f, tween(420 + rarity.ordinal * 90))
            if (rarity >= Rarity.EPIC) launch { flash.snapTo(if (rarity == Rarity.LEGENDARY) 1f else .6f); flash.animateTo(0f, tween(700)) }
            audio.sfx(if (rarity >= Rarity.EPIC) Sfx.EVOLVE else if (rarity >= Rarity.RARE) Sfx.LEVEL_UP else Sfx.CAUGHT)
            if (rarity >= Rarity.RARE) audio.buzz(40L + rarity.ordinal * 40L)
            audio.cry(m.speciesId)
            pop.snapTo(1.18f + rarity.ordinal * .03f); pop.animateTo(1f, tween(380))
        }
    }
    LaunchedEffect(Unit) { delay(500L + rarity.ordinal * 250L); reveal() }
    val faceUp = flip.value >= .5f
    Stage(if (faceUp && rarity >= Rarity.RARE) darken(rarity.color, .45f) else Px.Teal) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.weight(.3f))
            OutlinedPixelText(if (faceUp) rarity.label.uppercase() + "!" else "GOTCHA!", size = 22.sp,
                color = if (faceUp) rarity.glow else Px.Yellow)
            Box(Modifier.size(width = 250.dp, height = 300.dp).clickable { reveal() }, contentAlignment = Alignment.Center) {
                if (faceUp) Rays(rarity.color.copy(alpha = .18f + rarity.ordinal * .06f), Modifier.fillMaxSize())
                val angle = flip.value * 180f
                Box(Modifier.height(260.dp).graphicsLayer {
                    rotationY = if (faceUp) angle - 180f else angle
                    translationX = shake.value * density; rotationZ = shake.value * .6f
                    cameraDistance = 12 * density
                    scaleX = pop.value; scaleY = pop.value
                }) {
                    if (faceUp) RarityCard(m.species, m.displayName, m.stats.cp, m.shiny, Modifier.height(260.dp))
                    else CardBack(Modifier.height(260.dp))
                }
            }
            Column(Modifier.fillMaxWidth().pixelPanel().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(m.displayName + if (m.shiny) " ★" else "", Modifier.weight(1f), size = 13.sp)
                    if (reward.newSpecies) Badge("NEW!", Px.Red, textColor = Px.White)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PixelText("CP ${m.stats.cp}", Modifier.weight(1f), size = 11.sp, color = Px.Blue)
                    Badge(rarity.label.uppercase(), rarity.color)
                    ElementChip(m.species.element)
                }
                RewardList(reward)
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PixelButton("VIEW", { vm.replace(Screen.Detail(m.id)) }, Modifier.weight(1f), color = Px.Paper)
                PixelButton("OK", vm::back, Modifier.weight(1f), color = Px.Lime)
            }
        }
        if (flash.value > 0f) Box(Modifier.fillMaxSize().background(lighten(rarity.color, .7f).copy(alpha = flash.value)))
    }
}

@Composable
fun SpinScreen(vm: GameViewModel, s: GameSnapshot, shrine: Shrine) {
    val audio = LocalAudio.current
    val scope = rememberCoroutineScope()
    val turn = remember { Animatable(0f) }
    var reward by remember { mutableStateOf<Reward?>(null) }
    val cooling = s.onCooldown(shrine.id, vm.now) && reward == null
    PlayMusic(Music.MENU)

    fun spin(direction: Float) {
        if (reward != null || cooling || vm.busy) return
        scope.launch {
            audio.sfx(Sfx.SPIN)
            launch { turn.animateTo(turn.value + direction * 720f, tween(700)) }
            val r = vm.spin(shrine) ?: return@launch
            delay(450)
            audio.sfx(Sfx.COIN)
            audio.buzz(30)
            reward = r
        }
    }

    Stage(if (cooling || reward != null) Px.Plum else Px.Navy) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PixelText("WAYSHRINE", size = 14.sp, color = Px.Yellow)
            BodyText("An old stone that hums with energy.", color = Px.White)
            Spacer(Modifier.weight(.3f))
            Box(
                Modifier.size(260.dp)
                    .pointerInput(cooling, reward) {
                        var total = 0f
                        detectHorizontalDragGestures(onDragStart = { total = 0f }, onDragEnd = {
                            if (abs(total) > 80) spin(if (total > 0) 1f else -1f)
                        }) { _, d -> total += d; scope.launch { turn.snapTo(turn.value + d * .4f) } }
                    }
                    .semantics { contentDescription = "Shrine disc. Swipe sideways to spin" },
                contentAlignment = Alignment.Center
            ) {
                if (reward != null) Rays(Color(0x22FFFFFF), Modifier.fillMaxSize())
                ArtImage(if (cooling || reward != null) Arts.shrineUsed else Arts.shrine,
                    Modifier.size(220.dp).graphicsLayer { rotationY = turn.value; cameraDistance = 30f })
            }
            reward?.let { r ->
                // Items fan out from the shrine.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    r.items.forEach { (item, count) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ItemIcon(item, Modifier.size(44.dp))
                            OutlinedPixelText("×$count", size = 9.sp)
                        }
                    }
                    r.eggKm?.let { Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ArtImage(Arts.egg, Modifier.size(44.dp)); OutlinedPixelText("${it}km", size = 9.sp)
                    } }
                }
            }
            Spacer(Modifier.weight(1f))
            DialogueBox(when {
                reward != null -> "You received ${reward!!.items.values.sum()} items and ${reward!!.xp} XP!" +
                    (reward!!.eggKm?.let { " An egg rolled out too!" } ?: "")
                cooling -> "This shrine is recharging. Come back in a few minutes."
                else -> "Swipe the stone sideways to spin it!"
            })
            PixelButton(if (reward != null || cooling) "DONE" else "SPIN", {
                if (reward != null || cooling) vm.back() else spin(1f)
            }, Modifier.fillMaxWidth(), color = if (reward != null || cooling) Px.Paper else Px.Yellow)
        }
    }
}

/** The classic evolution sequence: the sprite flickers between forms, faster and faster, then bursts. */
@Composable
fun EvolveScreen(vm: GameViewModel, fromSpecies: String, reward: Reward) {
    val audio = LocalAudio.current
    val to = reward.monster ?: return
    var showNew by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val glow = remember { Animatable(0f) }
    PlayMusic(Music.RARE)
    LaunchedEffect(Unit) {
        audio.cry(fromSpecies)
        delay(900)
        glow.animateTo(1f, tween(500))
        var gap = 420L
        audio.sfx(Sfx.EVOLVE)
        while (gap > 50) {
            showNew = !showNew
            delay(gap)
            gap = (gap * .82).toLong()
        }
        showNew = true
        audio.sfx(Sfx.POWER_UP)
        audio.buzz(80)
        glow.animateTo(0f, tween(700))
        audio.cry(to.speciesId)
        done = true
    }
    Stage(Px.Ink) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.weight(.5f))
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                if (done) Rays(Color(0x33FFCD75), Modifier.fillMaxSize())
                BeastSprite(if (showNew) to.speciesId else fromSpecies, Modifier.size(220.dp), shiny = to.shiny, flash = glow.value)
            }
            Spacer(Modifier.weight(.3f))
            DialogueBox(if (done) "Congratulations! Your ${Dex[fromSpecies].name} evolved into ${to.species.name}!"
                else "What? ${Dex[fromSpecies].name} is evolving!")
            if (done) {
                RewardList(reward, Modifier.pixelPanel().padding(12.dp))
                PixelButton("AWESOME!", { vm.replace(Screen.Detail(to.id)) }, Modifier.fillMaxWidth(), color = Px.Lime)
            }
            Spacer(Modifier.weight(.2f))
        }
    }
}

@Composable
fun HatchScreen(vm: GameViewModel, km: Int, reward: Reward) {
    val audio = LocalAudio.current
    val m: MonsterEntity = reward.monster ?: return
    val wobble = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    var hatched by remember { mutableStateOf(false) }
    PlayMusic(Music.RARE)
    LaunchedEffect(Unit) {
        delay(600)
        repeat(4) { i ->
            audio.sfx(Sfx.WOBBLE)
            wobble.animateTo(12f + i * 4, tween(120, easing = LinearEasing))
            wobble.animateTo(-12f - i * 4, tween(200, easing = LinearEasing))
            wobble.animateTo(0f, tween(120))
            delay(500L - i * 90)
        }
        audio.sfx(Sfx.CAUGHT)
        flash.animateTo(1f, tween(250))
        hatched = true
        audio.cry(m.speciesId)
        flash.animateTo(0f, tween(600))
    }
    Stage(Px.Teal) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.weight(.5f))
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                if (hatched) {
                    Rays(Color(0x33FFFFFF), Modifier.fillMaxSize())
                    BeastSprite(m.speciesId, Modifier.size(200.dp), shiny = m.shiny)
                } else ArtImage(Arts.egg, Modifier.size(150.dp).rotate(wobble.value))
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
            }
            Spacer(Modifier.weight(.3f))
            DialogueBox(if (hatched) "${m.species.name} hatched from the $km km egg!" else "Oh? The egg is hatching!")
            if (hatched) {
                RewardList(reward, Modifier.pixelPanel().padding(12.dp))
                PixelButton("OK", vm::back, Modifier.fillMaxWidth(), color = Px.Lime)
            }
            Spacer(Modifier.weight(.2f))
        }
    }
}

