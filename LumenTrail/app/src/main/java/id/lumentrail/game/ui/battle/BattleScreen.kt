package id.lumentrail.game.ui.battle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.domain.BattleEngine
import id.lumentrail.game.domain.Challenge
import id.lumentrail.game.domain.ChallengeKind
import id.lumentrail.game.ui.kit.glow
import id.lumentrail.game.domain.Trait
import id.lumentrail.game.domain.SkillCard
import id.lumentrail.game.domain.Rarity
import id.lumentrail.game.domain.Effect
import id.lumentrail.game.domain.Item
import id.lumentrail.game.data.Reward
import id.lumentrail.game.platform.LocalAudio
import id.lumentrail.game.platform.Music
import id.lumentrail.game.platform.PlayMusic
import id.lumentrail.game.platform.Sfx
import id.lumentrail.game.ui.GameViewModel
import id.lumentrail.game.ui.kit.BeastSprite
import id.lumentrail.game.ui.kit.DialogueBox
import id.lumentrail.game.ui.kit.OutlinedPixelText
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Pose
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.Scenery
import id.lumentrail.game.ui.kit.TrainerSprite
import id.lumentrail.game.ui.kit.pixelPanel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private enum class Phase { INTRO, COUNTDOWN, FIGHT, DONE }

/**
 * A real-time battle in the classic two-platform layout. Tap the field for fast attacks,
 * hold the special button when energy is full, swipe sideways to dodge telegraphed hits
 * and tap a benched teammate to switch.
 */
@Composable
fun BattleScreen(vm: GameViewModel, s: GameSnapshot, challenge: Challenge, teamIds: List<String>) {
    // A rematch restarts the round from scratch with the same team.
    var attempt by remember { mutableIntStateOf(0) }
    key(attempt) { BattleRound(vm, s, challenge, teamIds) { attempt++ } }
}

@Composable
private fun BattleRound(vm: GameViewModel, s: GameSnapshot, challenge: Challenge, teamIds: List<String>, onRetry: () -> Unit) {
    val audio = LocalAudio.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val team = remember(teamIds) { teamIds.mapNotNull { id -> s.monsters.firstOrNull { it.id == id } } }
    if (team.isEmpty()) { LaunchedEffect(Unit) { vm.back() }; return }

    val engine = remember { BattleEngine(team.map { it.stats }, challenge, Random.Default, Long.MAX_VALUE / 4) }
    var phase by remember { mutableStateOf(if (challenge.trainer != null) Phase.INTRO else Phase.COUNTDOWN) }
    var countdown by remember { mutableIntStateOf(3) }
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var started by remember { mutableStateOf<BattleEngine?>(null) }
    val battle = started ?: engine
    var shownFighter by remember { mutableIntStateOf(0) }
    var shownFoe by remember { mutableIntStateOf(0) }
    var reward by remember { mutableStateOf<Reward?>(null) }
    var timeUp by remember { mutableStateOf(false) }
    var potionPending by remember { mutableStateOf(false) }
    var lastSwipeAt by remember { mutableLongStateOf(0L) }
    val floaters = remember { mutableStateListOf<Floater>() }
    val bursts = remember { mutableStateListOf<Burst>() }
    var nextId by remember { mutableIntStateOf(0) }
    var callout by remember { mutableStateOf<String?>(null) }
    val shots = remember { mutableStateListOf<Shot>() }
    val impacts = remember { mutableStateListOf<Impact>() }
    var shieldAt by remember { mutableStateOf<Long?>(null) }
    var special by remember { mutableStateOf<SpecialMoment?>(null) }
    var cardFlash by remember { mutableStateOf<Pair<SkillCard, Long>?>(null) }
    val fx = rememberFxSheets()

    val foeFlash = remember { Animatable(0f) }
    val foeShake = remember { Animatable(0f) }
    val foeDodge = remember { Animatable(0f) }     // sidestep in dp when it evades your attack
    val foeLunge = remember { Animatable(0f) }     // 1 = lunged toward you
    val foeDrop = remember { Animatable(0f) }      // 0 = standing, 1 = fainted and sunk
    val playerFlash = remember { Animatable(0f) }
    val playerLunge = remember { Animatable(0f) }
    val playerDodge = remember { Animatable(0f) }
    val playerDrop = remember { Animatable(0f) }
    val screenShake = remember { Animatable(0f) }

    PlayMusic(if (challenge.kind == ChallengeKind.RAID) Music.BOSS else Music.BATTLE)

    fun float(text: String, color: Color, onFoe: Boolean) { floaters += Floater(nextId++, text, color, onFoe, clock) }
    fun say(text: String) {
        callout = text
        scope.launch { delay(1_100); if (callout == text) callout = null }
    }

    // Countdown, then a fresh engine whose clock starts now.
    LaunchedEffect(phase) {
        if (phase != Phase.COUNTDOWN) return@LaunchedEffect
        audio.cry(challenge.foes.first().speciesId)
        for (i in 3 downTo 1) { countdown = i; audio.sfx(Sfx.TAP, 1f + (3 - i) * .15f); delay(700) }
        countdown = 0
        audio.sfx(Sfx.SELECT, 1.2f)
        started = BattleEngine(team.map { it.stats }, challenge, Random.Default, System.currentTimeMillis())
        phase = Phase.FIGHT
    }

    // Game loop: advance the engine each frame and animate whatever it reports.
    LaunchedEffect(started) {
        val e = started ?: return@LaunchedEffect
        while (!e.finished || e.events.isNotEmpty()) {
            withFrameMillis { clock = System.currentTimeMillis() }
            if (!potionPending) e.tick(clock)
            while (e.events.isNotEmpty()) when (val ev = e.events.removeFirst()) {
                is BattleEngine.Event.PlayerHit -> {
                    val element = e.activeFighter.stats.species.element
                    val color = Px.element(element)
                    // Counters strike instantly; everything else flies across first.
                    val flight = if (ev.counter) 0L else SHOT_MS
                    if (ev.charged && ev.skill == null) {
                        special = SpecialMoment(element, clock, byFoe = false)
                        say(element.chargedMove.uppercase() + "!")
                    }
                    if (flight > 0) shots += Shot(nextId++, element, ev.charged, false, clock)
                    impacts += Impact(nextId++, element, ev.charged, true, clock + flight)
                    scope.launch {
                        delay(flight)
                        bursts += Burst(nextId++, color, ev.charged, clock)
                        float(if (ev.critical) "CRIT! -${ev.damage}" else "-${ev.damage}",
                            when { ev.critical -> Px.Orange; ev.effectiveness > 1 -> Px.Yellow; else -> Px.White }, true)
                        when {
                            ev.counter -> say("COUNTER!")
                            ev.critical -> say("CRITICAL HIT!")
                            ev.effectiveness > 1 -> say("SUPER EFFECTIVE!")
                            ev.effectiveness < 1 -> say("Not very effective…")
                            ev.combo > 0 && ev.combo % 10 == 0 -> say("${ev.combo} HIT COMBO!")
                        }
                        if (ev.critical) audio.buzz(25L)
                        audio.sfx(when { ev.charged -> Sfx.SPECIAL; ev.effectiveness > 1 -> Sfx.SUPER; else -> Sfx.HIT })
                        scope.launch { foeFlash.snapTo(1f); foeFlash.animateTo(0f, tween(220)) }
                        scope.launch { foeShake.snapTo(if (ev.charged) 14f else 6f); foeShake.animateTo(0f, tween(240)) }
                        if (ev.charged) scope.launch { screenShake.snapTo(10f); screenShake.animateTo(0f, tween(360)) }
                    }
                }
                BattleEngine.Event.PlayerMissed -> {
                    // Your shot visibly sails past as the foe sidesteps.
                    shots += Shot(nextId++, e.activeFighter.stats.species.element, false, false, clock, missed = true)
                    val side = if (nextId % 2 == 0) 46f else -46f
                    scope.launch { foeDodge.animateTo(side, tween(110)); delay(160); foeDodge.animateTo(0f, tween(220)) }
                    audio.sfx(Sfx.WIPE, 1.6f, .6f)
                    scope.launch { delay(SHOT_MS); float("MISS", Px.Mist, true) }
                }
                is BattleEngine.Event.EnemyHit -> {
                    val element = e.activeFoe.stats.species.element
                    scope.launch { foeLunge.snapTo(0f); foeLunge.animateTo(1f, tween(70)); foeLunge.animateTo(0f, tween(200)) }
                    if (ev.dodged) shots += Shot(nextId++, element, ev.charged, true, clock - ENEMY_SHOT_MS, ENEMY_SHOT_MS, missed = true)
                    else impacts += Impact(nextId++, element, ev.charged, false, clock)
                    float(when { ev.perfect -> "PERFECT!"; ev.dodged -> "DODGE! -${ev.damage}"; else -> "-${ev.damage}" },
                        when { ev.perfect -> Px.Yellow; ev.dodged -> Px.Cyan; else -> Px.Red }, false)
                    if (ev.perfect) { audio.sfx(Sfx.NICE, 1.2f); say("PERFECT DODGE!") }
                    audio.sfx(if (ev.dodged) Sfx.GUARD else Sfx.HIT, if (ev.dodged) 1f else .8f)
                    // Every hit the player takes rumbles; a dodge that still takes chip damage gets a light tap.
                    if (ev.damage > 0 || !ev.dodged) audio.hurt(heavy = ev.charged, dodged = ev.dodged)
                    if (!ev.dodged) {
                        scope.launch { playerFlash.snapTo(1f); playerFlash.animateTo(0f, tween(260)) }
                        if (ev.charged) scope.launch { screenShake.snapTo(14f); screenShake.animateTo(0f, tween(420)) }
                    }
                }
                is BattleEngine.Event.StatusApplied -> {
                    say("${e.activeFoe.stats.species.name} is ${ev.effect.label}!")
                    audio.sfx(Sfx.POWER_UP, 1.3f, .6f)
                }
                is BattleEngine.Event.StatusTick -> float("-${ev.damage}", Px.Orange, true)
                is BattleEngine.Event.Healed -> { float("+${ev.amount}", Px.Green, false); if (!ev.passive) audio.sfx(Sfx.BERRY) }
                is BattleEngine.Event.CardPlayed -> {
                    val card = ev.card
                    say(card.label.uppercase() + "!")
                    audio.sfx(when (card.rarity) {
                        Rarity.LEGENDARY, Rarity.EPIC -> Sfx.EVOLVE
                        Rarity.RARE -> Sfx.POWER_UP
                        else -> Sfx.SELECT
                    }, 1.1f)
                    if (card.rarity >= Rarity.RARE) special = SpecialMoment(e.activeFighter.stats.species.element, clock, byFoe = false)
                    if (card.rarity >= Rarity.EPIC) {
                        audio.buzz(60L)
                        scope.launch { screenShake.snapTo(12f); screenShake.animateTo(0f, tween(500)) }
                    }
                    cardFlash = card to clock
                }
                is BattleEngine.Event.Reflected -> {
                    float("REFLECT -${ev.damage}", Px.Cyan, true)
                    audio.sfx(Sfx.GUARD, 1.3f)
                    scope.launch { foeFlash.snapTo(1f); foeFlash.animateTo(0f, tween(260)) }
                    scope.launch { foeShake.snapTo(12f); foeShake.animateTo(0f, tween(300)) }
                }
                is BattleEngine.Event.TraitTriggered -> {
                    float(ev.trait.label.uppercase() + "!", e.activeFighter.stats.species.rarity.glow, ev.trait == Trait.KEEN_EYE || ev.trait == Trait.OVERDRIVE)
                    if (ev.trait == Trait.GRIT) { say("${e.activeFighter.stats.species.name} held on with GRIT!"); audio.sfx(Sfx.GUARD, .8f) }
                }
                BattleEngine.Event.Shielded -> {
                    shieldAt = clock
                    say("${challenge.trainer?.title?.substringAfter(' ') ?: "Foe"} used a SHIELD!")
                    audio.sfx(Sfx.GUARD, .7f)
                    scope.launch { screenShake.snapTo(6f); screenShake.animateTo(0f, tween(300)) }
                }
                BattleEngine.Event.Enraged -> {
                    say("${e.activeFoe.stats.species.name} is ENRAGED!")
                    audio.sfx(Sfx.APPEAR, .6f); audio.buzz(120L)
                    scope.launch { screenShake.snapTo(16f); screenShake.animateTo(0f, tween(600)) }
                }
                is BattleEngine.Event.Telegraph -> {
                    if (ev.charged) {
                        audio.sfx(Sfx.WIPE, .8f); say("${e.activeFoe.stats.species.name} is charging up!")
                        special = SpecialMoment(e.activeFoe.stats.species.element, clock, byFoe = true)
                    }
                }
                is BattleEngine.Event.Fainted -> {
                    audio.sfx(Sfx.FAINT)
                    say("${team[ev.fighter].displayName} fainted!")
                    scope.launch { playerDrop.animateTo(1f, tween(500)) }
                }
                is BattleEngine.Event.SwitchIn -> {
                    scope.launch {
                        if (!ev.forced) playerDrop.animateTo(1f, tween(200)) else delay(500)
                        shownFighter = ev.fighter
                        audio.cry(team[ev.fighter].speciesId)
                        playerDrop.animateTo(0f, tween(260))
                    }
                    say("Go, ${team[ev.fighter].displayName}!")
                }
                is BattleEngine.Event.FoeFainted -> {
                    audio.sfx(Sfx.FAINT)
                    say("${e.foes[ev.foe].stats.species.name} fainted!")
                    scope.launch { foeDrop.animateTo(1f, tween(500)) }
                }
                is BattleEngine.Event.FoeSwitchIn -> {
                    scope.launch {
                        delay(700)
                        shownFoe = ev.foe
                        audio.cry(e.foes[ev.foe].stats.speciesId)
                        foeDrop.animateTo(0f, tween(300))
                    }
                    challenge.trainer?.let { say("${it.title.substringAfter(' ')} sent out ${e.foes[ev.foe].stats.species.name}!") }
                }
                is BattleEngine.Event.Finished -> {
                    timeUp = !ev.won && e.fighters.any { it.alive }
                    if (ev.won) {
                        audio.sfx(Sfx.VICTORY)
                        vm.winBattle(challenge) { reward = it }
                    } else audio.sfx(Sfx.DEFEAT)
                    delay(900)
                    phase = Phase.DONE
                }
            }
            floaters.removeAll { clock - it.born > 900 }
            bursts.removeAll { clock - it.born > BURST_MS }
            shots.removeAll { !it.alive(clock) }
            impacts.removeAll { !it.alive(clock) && it.start <= clock }
        }
    }

    val live = phase == Phase.FIGHT && !battle.finished
    val telegraph = live && battle.incomingAt != null
    val foe = battle.foes[shownFoe]
    val me = team[shownFighter]

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .offset { IntOffset((sin(clock / 30.0) * screenShake.value * density).roundToInt(), 0) }
            .pointerInput(live) {
                if (!live) return@pointerInput
                detectTapGestures {
                    val now = System.currentTimeMillis()
                    if (now - lastSwipeAt > 250 && battle.fast(now)) scope.launch { playerLunge.snapTo(0f); playerLunge.animateTo(1f, tween(80)); playerLunge.animateTo(0f, tween(140)) }
                }
            }
            .pointerInput(live) {
                if (!live) return@pointerInput
                var total = 0f
                detectHorizontalDragGestures(onDragStart = { total = 0f; lastSwipeAt = System.currentTimeMillis() }, onDragEnd = {
                    lastSwipeAt = System.currentTimeMillis()
                    if (kotlin.math.abs(total) > 40 && battle.dodge(lastSwipeAt)) {
                        audio.sfx(Sfx.WIPE, 1.4f, .5f)
                        audio.buzz(25L)
                        scope.launch { playerDodge.snapTo(0f); playerDodge.animateTo(if (total > 0) 85f else -85f, tween(95)); playerDodge.animateTo(0f, tween(300)) }
                    } else if (kotlin.math.abs(total) > 40) say("DODGE NOT READY")
                }) { change, dx -> change.consume(); total += dx }
            }
            .semantics { contentDescription = "Battlefield. Tap to attack, swipe sideways to dodge" }
    ) {
        val h = maxHeight
        val w = maxWidth
        val foeSizeDp = if (challenge.kind == ChallengeKind.RAID) 220.dp else 180.dp
        val foeAt = Offset(((w / 2 + 40.dp + foeDodge.value.dp).value) * density, ((h * .36f - 170.dp + foeSizeDp * .55f).value) * density)
        val playerAt = Offset(((112.dp + playerDodge.value.dp).value) * density, ((h * .74f - 80.dp).value) * density)
        Scenery(foe.stats.species.element, vm.phase, Modifier.fillMaxSize(), platformY = .36f, secondPlatformY = .74f)
        ArenaAmbience(foe.stats.species.element, clock, special, danger = telegraph && battle.incomingCharged,
            playerAt = playerAt, foeAt = foeAt, modifier = Modifier.fillMaxSize())

        // Opponent beast on the far platform: it bobs and sways while idle, rears back while winding
        // up, lunges when it strikes and sidesteps when it evades.
        val breathe = 1f + sin(clock / 260.0).toFloat() * .025f
        val sway = sin(clock / 700.0).toFloat() * 10f
        val hop = if (live) kotlin.math.abs(sin(clock / 320.0)).toFloat() * 6f else 0f
        val windUp = if (telegraph) {
            val left = ((battle.incomingAt ?: clock) - clock).coerceAtLeast(0)
            (1f - left / (if (battle.incomingCharged) 1_100f else 750f)).coerceIn(0f, 1f)
        } else 0f
        val frozen = clock < battle.frozenUntil
        Box(
            Modifier.align(Alignment.TopCenter).offset(x = 40.dp, y = h * .36f - 170.dp).size(foeSizeDp)
                .offset {
                    val still = if (frozen) 0f else 1f
                    IntOffset(
                        ((foeShake.value * sin(clock / 20.0) + (sway + windUp * 8f * sin(clock / 25.0).toFloat()) * still + foeDodge.value - foeLunge.value * 60) * density).roundToInt(),
                        ((foeDrop.value * 60 - hop * still - windUp * 10 + foeLunge.value * 70) * density).roundToInt()
                    )
                }
                .graphicsLayer {
                    val sq = if (frozen) 1f else breathe
                    scaleY = sq * (1f + windUp * .08f); scaleX = (2f - sq) * (1f + windUp * .08f) * (1f + foeLunge.value * .1f)
                    rotationZ = (if (frozen) 0f else sway * .25f) + foeDodge.value * .15f
                    alpha = 1f - foeDrop.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f)
                }
        ) {
            BeastSprite(foe.stats.speciesId, Modifier.fillMaxSize(),
                flash = maxOf(foeFlash.value, if (telegraph) ((clock / 90) % 2).toFloat() * .7f else 0f),
                tint = when {
                    battle.enraged -> Color(0x55FF2020)
                    clock < battle.frozenUntil -> Color(0x6673EFF7)
                    else -> null
                })
            if (telegraph) OutlinedPixelText(if (battle.incomingCharged) "!!" else "!", Modifier.align(Alignment.TopEnd), size = 26.sp, color = Px.Red)
        }
        BurstLayer(bursts, clock, Modifier.align(Alignment.TopCenter).offset(x = 40.dp, y = h * .36f - 170.dp).size(200.dp))

        // Your beast, seen from behind on the near platform.
        Box(
            Modifier.align(Alignment.TopStart).offset(x = 12.dp, y = h * .74f - 190.dp).size(200.dp)
                .offset { IntOffset((playerDodge.value * density).roundToInt(), (-playerLunge.value * 30 * density + playerDrop.value * 80 * density).roundToInt()) }
                .graphicsLayer { alpha = 1f - playerDrop.value }
        ) {
            if (kotlin.math.abs(playerDodge.value) > 8f) BeastSprite(me.speciesId,
                Modifier.fillMaxSize().offset(x = (-playerDodge.value * .65f).dp).graphicsLayer { alpha = .28f },
                pose = Pose.BACK, shiny = me.shiny)
            BeastSprite(me.speciesId, Modifier.fillMaxSize(), pose = Pose.BACK, shiny = me.shiny, flash = playerFlash.value)
        }

        // Moves in flight, element impacts and lingering status effects.
        val incoming = if (telegraph) Shot(-1, foe.stats.species.element, battle.incomingCharged, true, 0L) else null
        val incomingLeft = ((battle.incomingAt ?: clock) - clock).toFloat()
        val statuses = battle.foeStatuses(clock)
        BattleFxLayer(
            fx, clock, shots, impacts, foeAt, playerAt, foeSizeDp.value * density,
            incoming = incoming?.takeIf { incomingLeft <= ENEMY_SHOT_MS },
            incomingProgress = 1f - incomingLeft / ENEMY_SHOT_MS,
            burning = live && Effect.BURN in statuses, soaked = live && Effect.SOAK in statuses, frozen = live && frozen,
            shieldAge = shieldAt?.let { clock - it },
            modifier = Modifier.fillMaxSize()
        )

        // Damage numbers rise from whoever was hit.
        floaters.forEach { f ->
            val t = ((clock - f.born) / 900f).coerceIn(0f, 1f)
            OutlinedPixelText(
                f.text,
                Modifier.align(Alignment.TopStart)
                    .offset(x = if (f.onFoe) 200.dp + ((f.id % 5) * 14).dp else 70.dp, y = (if (f.onFoe) h * .36f - 150.dp else h * .74f - 150.dp) - (t * 50).dp)
                    .graphicsLayer { alpha = 1f - t * t },
                size = if (f.text.length > 5) 12.sp else 16.sp, color = f.color
            )
        }

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FoeStatus(battle, shownFoe, battle.foes[shownFoe].hp, challenge, Modifier.width(220.dp))
                    StatusChips(battle, clock)
                }
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                if (phase == Phase.FIGHT) {
                    val left = ((battle.endsAt - clock).coerceAtLeast(0) / 1000).toInt()
                    PixelText("${left / 60}:${(left % 60).toString().padStart(2, '0')}",
                        Modifier.pixelPanel(fill = if (left < 15) Px.Red else Px.Paper).padding(8.dp), size = 10.sp,
                        color = if (left < 15) Px.White else Px.Ink)
                }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            callout?.let { OutlinedPixelText(it, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp), size = 11.sp, color = Px.Yellow) }
            Row(verticalAlignment = Alignment.Bottom) {
                if (battle.combo >= 3) ComboBadge(battle.combo, battle.comboMultiplier)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                PlayerStatus(battle, shownFighter, battle.fighters[shownFighter].hp, battle.fighters[shownFighter].energy, team, Modifier.width(230.dp))
            }
            androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SwitchBar(battle, team, clock, live) { i ->
                    if (battle.switchTo(i, System.currentTimeMillis())) audio.sfx(Sfx.SELECT)
                }
                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                PotionButton(s.count(Item.POTION), live && !potionPending && battle.canUsePotion(clock)) {
                    potionPending = true
                    scope.launch {
                        val spent = runCatching { vm.repository.useItem(Item.POTION) }.getOrDefault(false)
                        if (spent) battle.usePotion(System.currentTimeMillis()) else say("NO POTIONS")
                        potionPending = false
                    }
                }
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                val ready = live && battle.energy >= 100
                val pulse = if (ready) 1f + sin(clock / 120.0).toFloat() * .06f else 1f
                Box(
                    Modifier.size(86.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }
                        .pixelPanel(fill = if (ready) Px.element(me.species.element) else Px.Slate)
                        .pointerInput(ready) {
                            if (!ready) return@pointerInput
                            detectTapGestures {
                                if (battle.charged(System.currentTimeMillis())) {
                                    scope.launch { playerLunge.snapTo(0f); playerLunge.animateTo(1.6f, tween(120)); playerLunge.animateTo(0f, tween(200)) }
                                }
                            }
                        }
                        .semantics { contentDescription = "Special move ${me.species.element.chargedMove}" },
                    contentAlignment = Alignment.Center
                ) {
                    PixelText(me.species.element.chargedMove.uppercase().replace(' ', '\n'), size = 7.sp, align = TextAlign.Center,
                        color = if (ready) Px.Ink else Px.Mist)
                }
            }
            if (live) PixelText(if (telegraph) "INCOMING · SWIPE L/R · ${((battle.incomingAt ?: clock) - clock).coerceAtLeast(0)} MS" else
                if (clock < battle.dodgeReadyAt) "DODGE COOLDOWN · ${((battle.dodgeReadyAt - clock + 999) / 1000)}S" else "TAP: ATTACK · SWIPE: DODGE · CARDS: SKILLS",
                Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp), size = 7.sp, color = if (telegraph) Px.Yellow else Px.White)
        }

        // Skill cards on the right, clear of both beasts.
        if (phase == Phase.FIGHT) Box(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).offset(y = 30.dp)) {
            SkillHand(battle, battle.cardPower, live, clock) { i -> battle.playCard(i, System.currentTimeMillis()) }
        }
        // A played card flashes up big in the middle, framed in its rarity colour.
        cardFlash?.let { (card, at) ->
            val t = (clock - at) / 900f
            if (t in 0f..1f) PlayedCardBanner(card, t, Modifier.align(Alignment.Center))
        }

        when (phase) {
            Phase.INTRO -> challenge.trainer?.let { t ->
                Box(Modifier.fillMaxSize().background(Color(0x99000000)).navigationBarsPadding().padding(16.dp)) {
                    TrainerSprite(t.avatar, Modifier.align(Alignment.Center).offset(y = (-60).dp).size(width = 96.dp, height = 192.dp))
                    val line = when (challenge.kind) {
                        ChallengeKind.TRAINING -> "${t.title}: Let's practise! Tap fast to build a combo. Swipe just before a hit lands for a PERFECT dodge and a free counter. Special moves add status effects!"
                        else -> "${t.title} wants to battle! ${t.element?.let { "They love ${it.label}-type beasts." } ?: "Their team is full of surprises."}"
                    }
                    DialogueBox(line, Modifier.align(Alignment.BottomCenter)) { audio.sfx(Sfx.SELECT); phase = Phase.COUNTDOWN }
                }
            }
            Phase.COUNTDOWN -> Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                OutlinedPixelText(if (countdown > 0) "$countdown" else "GO!", size = 56.sp, color = Px.Yellow)
            }
            Phase.DONE -> ResultCard(
                won = battle.won == true, timeUp = timeUp, challenge = challenge, reward = reward, foeName = foe.stats.species.name, battle = battle,
                onContinue = { vm.back() },
                onBonus = { vm.startBonusCatch(challenge) },
                onRetry = onRetry
            )
            Phase.FIGHT -> Unit
        }
    }
}
