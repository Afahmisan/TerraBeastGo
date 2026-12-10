package id.lumentrail.game.ui.catching

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.domain.Item
import id.lumentrail.game.domain.Rarity
import id.lumentrail.game.domain.Rules
import id.lumentrail.game.domain.ThrowQuality
import id.lumentrail.game.platform.LocalAudio
import id.lumentrail.game.platform.Music
import id.lumentrail.game.platform.PlayMusic
import id.lumentrail.game.platform.Sfx
import id.lumentrail.game.platform.rememberDeviceOrientation
import id.lumentrail.game.ui.Encounter
import id.lumentrail.game.ui.GameViewModel
import id.lumentrail.game.ui.Screen
import id.lumentrail.game.ui.kit.ArtImage
import id.lumentrail.game.ui.kit.Arts
import id.lumentrail.game.ui.kit.Badge
import id.lumentrail.game.ui.kit.BeastSprite
import id.lumentrail.game.ui.kit.BodyText
import id.lumentrail.game.ui.kit.ElementChip
import id.lumentrail.game.ui.kit.HudButton
import id.lumentrail.game.ui.kit.ItemIcon
import id.lumentrail.game.ui.kit.OutlinedPixelText
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.glow
import id.lumentrail.game.ui.kit.Scenery
import id.lumentrail.game.ui.kit.pixelPanel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private enum class Stage { APPEAR, READY, FLYING, CAPTURING, DONE }

@Composable
fun CatchScreen(vm: GameViewModel, s: GameSnapshot, encounter: Encounter) {
    val audio = LocalAudio.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val stats = encounter.stats
    val species = stats.species
    val limited = encounter.throwsLimit != null
    val behavior = remember(species.rarity) { Rules.catchBehavior(species.rarity) }
    PlayMusic(if (encounter.shiny || species.rarity >= Rarity.RARE) Music.RARE else Music.ENCOUNTER)

    // ---- Options ------------------------------------------------------------------------------
    fun cameraGranted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var ar by remember { mutableStateOf(s.settings.arMode && cameraGranted()) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        ar = granted
        vm.updateSettings { it.copy(arMode = granted) }
        if (!granted) vm.say("Camera permission is needed for AR mode")
    }
    var orb by remember { mutableStateOf(Item.orbs.firstOrNull { s.count(it) > 0 } ?: Item.ORB) }
    var berry by remember { mutableStateOf<Item?>(null) }
    var throwsLeft by remember { mutableStateOf(encounter.throwsLimit) }
    var showBerries by remember { mutableStateOf(false) }

    // ---- Layout -------------------------------------------------------------------------------
    var screen by remember { mutableStateOf(IntSize.Zero) }
    val beastSize = 210.dp
    val beastPx = with(density) { beastSize.toPx() }
    val orbSizePx = with(density) { 64.dp.toPx() }
    val restY = screen.height - with(density) { 150.dp.toPx() }
    val rest = Offset(screen.width / 2f, restY)

    // ---- Animation state ---------------------------------------------------------------------
    var stage by remember { mutableStateOf(Stage.APPEAR) }
    var clock by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { clock = it } }
    val beastScale = remember { Animatable(0f) }
    val beastFlash = remember { Animatable(1f) }
    val beastAlpha = remember { Animatable(1f) }
    val beastLift = remember { Animatable(0f) }
    val orbPos = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val orbScale = remember { Animatable(1f) }
    val orbTurn = remember { Animatable(0f) }
    val orbAlpha = remember { Animatable(1f) }
    val burst = remember { Animatable(0f) }
    val beam = remember { Animatable(0f) }
    val breakFx = remember { Animatable(0f) }
    var message by remember { mutableStateOf<String?>(null) }
    var popup by remember { mutableStateOf<String?>(null) }
    var hopStart by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var frozenRing by remember { mutableFloatStateOf(1f) }
    // Epic and legendary beasts raise a guard that bats orbs away while it glows.
    var guardStart by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var guardEnd by remember { mutableLongStateOf(Long.MIN_VALUE) }
    // Curveball: circle the orb before flicking it. Tracks how far the drag direction has turned.
    var turned by remember { mutableFloatStateOf(0f) }
    var lastDir by remember { mutableStateOf<Float?>(null) }
    val curving = abs(turned) >= CURVE_TURN
    // Rarer beasts sidestep; the position freezes once an orb is on its way.
    var strafeX by remember { mutableFloatStateOf(0f) }

    val ringPeriod = behavior.ringPeriodMs
    val ring = if (stage == Stage.READY || stage == Stage.APPEAR) 1f - ((clock % ringPeriod) / ringPeriod.toFloat()) * .8f else frozenRing
    val hopAge = clock - hopStart
    val squatting = hopAge in 0 until 260
    val hopping = hopAge in 260 until 900
    // In AR the beast stays pinned to its spot, so its hops are kept low to avoid jumping off screen.
    val hopHeight = if (ar) .16f else .3f
    val hopOffset = if (hopping) -sin((hopAge - 260) / 640.0 * PI).toFloat() * beastPx * hopHeight else 0f

    // Sensors anchor the beast in camera space during AR.
    val orientation by rememberDeviceOrientation(ar)
    var anchor by remember { mutableStateOf<FloatArray?>(null) }
    LaunchedEffect(ar) { anchor = null }
    val arOffset = orientation?.let { o ->
        val a = anchor ?: o.copyOf().also { anchor = it }
        val yaw = Math.IEEEremainder((o[0] - a[0]).toDouble(), 2 * PI).toFloat()
        // Clamped so a fast wave of the phone can't fling the beast out of frame.
        Offset(
            (-yaw / Math.toRadians(60.0).toFloat() * screen.width).coerceIn(-screen.width * .3f, screen.width * .3f),
            ((o[1] - a[1]) / Math.toRadians(60.0).toFloat() * screen.height).coerceIn(-screen.height * .2f, screen.height * .2f)
        )
    } ?: Offset.Zero
    // Sidestepping is still on in AR, but gentler: the beast should read as standing in the room.
    if (stage == Stage.READY) strafeX = sin(clock / 850.0).toFloat() * screen.width * behavior.strafe * (if (ar) .35f else 1f)
    val guarding = clock in guardStart until guardEnd
    val beastCenter = Offset(screen.width / 2f + arOffset.x + strafeX, screen.height * .42f + arOffset.y)

    LaunchedEffect(screen) {
        if (screen == IntSize.Zero || stage != Stage.APPEAR) return@LaunchedEffect
        orbPos.snapTo(rest)
        audio.sfx(Sfx.APPEAR)
        beastScale.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        beastFlash.animateTo(0f, tween(350))
        audio.cry(species.id)
        message = when {
            encounter.shiny -> "A shiny ${species.name} appeared!"
            species.rarity >= Rarity.EPIC -> "A ${species.rarity.label.uppercase()} ${species.name} appeared! It looks tough…"
            else -> "A wild ${species.name} appeared!"
        }
        if (species.rarity >= Rarity.EPIC) audio.buzz(120)
        stage = Stage.READY
        delay(1_800)
        if (message?.endsWith("appeared!") == true) message = null
    }
    // Wild beasts hop now and then; an orb thrown mid-hop bounces off.
    LaunchedEffect(Unit) {
        val r = Random(stats.hashCode())
        while (true) {
            delay(behavior.hopEveryMs.first + r.nextLong(behavior.hopEveryMs.last - behavior.hopEveryMs.first))
            if (stage == Stage.READY || stage == Stage.FLYING) hopStart = clock
        }
    }
    LaunchedEffect(Unit) {
        val every = behavior.guardEveryMs ?: return@LaunchedEffect
        val r = Random(stats.hashCode() + 1)
        while (true) {
            delay(every.first + r.nextLong(every.last - every.first))
            if (stage == Stage.READY) {
                guardStart = clock + GUARD_WARNING_MS
                guardEnd = guardStart + behavior.guardMs
                audio.sfx(Sfx.GUARD, .8f, .5f)
            }
        }
    }

    fun resetOrb() = scope.launch {
        turned = 0f; lastDir = null
        orbAlpha.snapTo(1f); orbTurn.snapTo(0f); orbScale.snapTo(.4f); orbPos.snapTo(rest)
        orbScale.animateTo(1f, tween(180))
    }

    suspend fun flee(text: String) {
        stage = Stage.DONE
        audio.sfx(Sfx.FLEE)
        message = text
        scope.launch { beastLift.animateTo(-beastPx, tween(700)) }
        beastAlpha.animateTo(0f, tween(700))
        delay(1_300)
        vm.escape(encounter, fled = true)
    }

    fun throwOrb(release: Offset, velocity: Offset) {
        if (stage != Stage.READY) return
        val free = limited
        if (!free && s.count(orb) <= 0) { audio.sfx(Sfx.ERROR); vm.say("You're out of ${orb.label}s!"); resetOrb(); return }
        val power = -velocity.y
        if (power < 500f) { resetOrb(); return }
        stage = Stage.FLYING
        frozenRing = ring
        val curve = curving
        // The orb lands about 430 ms after release; a guard active then knocks it away.
        val landsAt = clock + 430
        val blocked = landsAt in guardStart until guardEnd
        val reach = (power / 1_500f).coerceAtMost(1f)
        val targetY = release.y - (release.y - beastCenter.y) * reach
        val drift = velocity.x / power
        val targetX = release.x + drift * (release.y - targetY)
        val lateral = abs(targetX - beastCenter.x)
        val ringRadius = beastPx * .42f * frozenRing
        val reached = reach >= 1f
        scope.launch {
            audio.sfx(Sfx.THROW)
            val start = release
            val end = Offset(targetX, targetY)
            val flight = Animatable(0f)
            launch2 { orbScale.animateTo(.55f, tween(430)) }
            launch2 { orbTurn.animateTo(720f, tween(430, easing = LinearEasing)) }
            flight.animateTo(1f, tween(430, easing = LinearEasing)) {
                val t = value
                val arc = -sin(t * PI).toFloat() * beastPx * .5f
                scope.launch { orbPos.snapTo(Offset(start.x + (end.x - start.x) * t, start.y + (end.y - start.y) * t + arc)) }
            }
            val dodged = hopping || squatting || blocked
            val hit = reached && lateral <= beastPx * .32f && !dodged
            val quality = when {
                !hit || lateral > ringRadius -> ThrowQuality.NORMAL
                frozenRing < .4f -> ThrowQuality.EXCELLENT
                frozenRing < .7f -> ThrowQuality.GREAT
                else -> ThrowQuality.NICE
            }
            val result = vm.throwOrb(encounter, if (free) Item.ORB else orb, hit, quality,
                berry = berry == Item.BERRY, golden = berry == Item.GOLDEN_BERRY, free = free, curve = curve)
            if (result == null) { stage = Stage.READY; resetOrb(); return@launch }
            throwsLeft = throwsLeft?.minus(1)
            if (!result.hit) {
                popup = when { blocked && reached -> "Blocked!"; dodged && reached -> "Dodged!"; else -> "Missed!" }
                audio.sfx(Sfx.BACK)
                launch2 { orbPos.animateTo(orbPos.value + Offset(0f, beastPx * .9f), tween(380)) }
                orbAlpha.animateTo(0f, tween(380))
                delay(250); popup = null
                if (throwsLeft == 0) { flee("${species.name} got away…"); return@launch }
                stage = Stage.READY; resetOrb(); return@launch
            }
            // Hit: the orb bounces, the beast is drawn inside, and the orb drops to the ground.
            stage = Stage.CAPTURING
            val label = listOfNotNull(quality.label.takeIf { it.isNotEmpty() }, "Curveball!".takeIf { curve }).joinToString(" ")
            if (label.isNotEmpty()) { popup = label; audio.sfx(Sfx.NICE) }
            audio.sfx(Sfx.HIT_ORB)
            audio.buzz(40)
            berry = null
            orbTurn.snapTo(0f)
            launch2 { orbPos.animateTo(orbPos.value + Offset(0f, -beastPx * .25f), tween(220)) }
            launch2 { beam.snapTo(0f); beam.animateTo(1f, tween(520 + species.rarity.ordinal * 80)) }
            beastFlash.animateTo(1f, tween(120))
            beastScale.animateTo(0f, tween(260 + species.rarity.ordinal * 60))
            orbScale.animateTo(.7f, tween(120))
            popup = null
            orbPos.animateTo(Offset(beastCenter.x, beastCenter.y + beastPx * .38f), tween(320, easing = FastOutSlowInEasing))
            audio.sfx(Sfx.TAP)
            delay(350)
            repeat(result.wobbles.coerceAtMost(if (result.caught) 3 else 2)) {
                audio.sfx(Sfx.WOBBLE)
                orbTurn.animateTo(-22f, tween(140)); orbTurn.animateTo(22f, tween(220)); orbTurn.animateTo(0f, tween(140))
                delay(420)
            }
            if (result.caught) {
                stage = Stage.DONE
                audio.sfx(Sfx.CAUGHT)
                audio.buzz(80)
                message = "Gotcha! ${species.name} was caught!"
                if (species.rarity >= Rarity.EPIC) audio.sfx(Sfx.EVOLVE, 1.2f)
                burst.animateTo(1f, tween(700 + species.rarity.ordinal * 150))
                delay(800L + species.rarity.ordinal * 150L)
                result.reward?.let { vm.replace(Screen.Caught(it)) }
                return@launch
            }
            audio.sfx(Sfx.BREAKOUT)
            orbAlpha.snapTo(0f)
            launch2 { breakFx.snapTo(0f); breakFx.animateTo(1f, tween(520)) }
            beastScale.animateTo(1f, tween(220))
            beastFlash.animateTo(0f, tween(260))
            audio.cry(species.id)
            if (result.fled) { delay(300); flee("Oh no! ${species.name} fled!"); return@launch }
            if (throwsLeft == 0) { delay(300); flee("${species.name} got away…"); return@launch }
            message = listOf("Argh! Almost had it!", "Aww! It appeared to be caught!", "Shoot! It was so close!")[Random.nextInt(3)]
            stage = Stage.READY
            resetOrb()
            delay(1_400)
            message = null
        }
    }

    // ---- UI -----------------------------------------------------------------------------------
    Box(Modifier.fillMaxSize().background(Px.Ink).onSizeChanged { screen = it }) {
        if (ar) CameraBackdrop(Modifier.fillMaxSize()) { ar = false; vm.say("Camera unavailable — AR turned off") }
        else Scenery(species.element, vm.phase, Modifier.fillMaxSize(), platformY = .42f + (beastPx * .36f) / screen.height.coerceAtLeast(1))

        // Target rings around the beast.
        if (stage == Stage.READY || stage == Stage.FLYING) Canvas(Modifier.fillMaxSize()) {
            val color = Color(Rules.ringColor(vm.catchChance(encounter, orb, berry == Item.BERRY)))
            val outer = beastPx * .42f
            val c = beastCenter + Offset(0f, hopOffset)
            drawCircle(Color.White.copy(alpha = .9f), outer, c, style = Stroke(4.dp.toPx()))
            drawCircle(color, outer * ring, c, style = Stroke(6.dp.toPx()))
        }

        // The beast.
        val squash = if (squatting) .86f else 1f + sin(clock / 1_200.0 * 2 * PI).toFloat() * .035f
        Box(
            Modifier.offset { IntOffset((beastCenter.x - beastPx / 2).roundToInt(), (beastCenter.y - beastPx / 2 + hopOffset + beastLift.value).roundToInt()) }
                .size(beastSize)
                .graphicsLayer {
                    scaleX = beastScale.value * (2f - squash)
                    scaleY = beastScale.value * squash
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f)
                    alpha = beastAlpha.value
                }
                .semantics { contentDescription = "Wild ${species.name}" }
        ) {
            val warning = clock in (guardStart - GUARD_WARNING_MS) until guardStart
            BeastSprite(species.id, Modifier.fillMaxSize(), shiny = encounter.shiny,
                flash = maxOf(beastFlash.value, if (warning) ((clock / 80) % 2).toFloat() * .6f else 0f),
                tint = if (guarding) Color(0x66FFFFFF) else null)
            if (guarding) Canvas(Modifier.fillMaxSize()) {
                drawCircle(Color(0xAA73EFF7), size.minDimension * .48f, style = Stroke(6.dp.toPx()))
                drawCircle(Color(0x3373EFF7), size.minDimension * .48f)
            }
        }
        if (berry != null && stage == Stage.READY) {
            ArtImage(Arts.heart, Modifier.offset { IntOffset((beastCenter.x + beastPx * .3f).roundToInt(), (beastCenter.y - beastPx * .5f).roundToInt()) }.size(22.dp))
        }

        // Capture effects, coloured and scaled by rarity.
        CaptureFx(
            species.rarity, orbPos.value, beastCenter.y - beastPx / 2, orbSizePx, clock,
            beam = beam.value, aura = stage == Stage.CAPTURING, burst = burst.value, breakout = breakFx.value,
            modifier = Modifier.fillMaxSize()
        )

        popup?.let {
            OutlinedPixelText(it, Modifier.offset { IntOffset((beastCenter.x - beastPx * .35f).roundToInt(), (beastCenter.y - beastPx * .75f).roundToInt()) },
                size = 18.sp, color = Px.Yellow)
        }

        // The orb: drag it up and let go to throw.
        val velocity = remember { VelocityTracker() }
        Box(
            Modifier.offset { IntOffset((orbPos.value.x - orbSizePx / 2).roundToInt(), (orbPos.value.y - orbSizePx / 2).roundToInt()) }
                .size(64.dp)
                .graphicsLayer { scaleX = orbScale.value; scaleY = orbScale.value; rotationZ = orbTurn.value; alpha = orbAlpha.value }
                .pointerInput(stage) {
                    if (stage != Stage.READY) return@pointerInput
                    detectDragGestures(
                        onDragStart = { velocity.resetTracking() },
                        onDragEnd = { throwOrb(orbPos.value, velocity.calculateVelocity().let { Offset(it.x, it.y) }) },
                        onDragCancel = { resetOrb() }
                    ) { change, drag ->
                        velocity.addPosition(change.uptimeMillis, change.position + orbPos.value)
                        if (drag.getDistance() > 2f) {
                            val dir = kotlin.math.atan2(drag.y, drag.x)
                            lastDir?.let { prev ->
                                val d = Math.IEEEremainder((dir - prev).toDouble(), 2 * PI).toFloat()
                                val was = curving
                                turned += d
                                if (!was && curving) { audio.sfx(Sfx.POWER_UP, 1.4f, .6f); audio.buzz(20) }
                            }
                            lastDir = dir
                            if (curving) scope.launch { orbTurn.snapTo(orbTurn.value + 25f) }
                        }
                        scope.launch { orbPos.snapTo(orbPos.value + drag) }
                    }
                }
                .semantics { contentDescription = "Orb. Swipe up to throw" }
        ) { ItemIcon(if (limited) Item.GREAT_ORB else orb, Modifier.fillMaxSize()) }

        // Top: run, info, AR.
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.Top) {
            HudButton({ audio.sfx(Sfx.BACK); vm.escape(encounter, fled = false) }, size = 52.dp, description = "Run away") {
                PixelText("RUN", size = 8.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).pixelPanel().padding(10.dp)) {
                encounter.label?.let { PixelText(it, size = 8.sp, color = Px.Red); Spacer(Modifier.height(4.dp)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(species.name + if (encounter.shiny) " ★" else "", Modifier.weight(1f), size = 11.sp, maxLines = 1)
                    PixelText("Lv${stats.level}", size = 9.sp, color = Px.Slate)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText("CP ${stats.cp}", Modifier.weight(1f), size = 10.sp, color = Px.Blue)
                    ElementChip(species.element)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(species.rarity.label.uppercase(), Modifier.weight(1f), size = 7.sp, color = species.rarity.glow)
                    repeat(5) { i ->
                        ArtImage(Arts.sparkle, Modifier.size(12.dp), alpha = if (i < species.rarity.difficulty) 1f else .2f)
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            HudButton({
                if (ar) { ar = false; vm.updateSettings { it.copy(arMode = false) } }
                else if (cameraGranted()) { ar = true; vm.updateSettings { it.copy(arMode = true) } }
                else cameraLauncher.launch(Manifest.permission.CAMERA)
            }, size = 52.dp, color = if (ar) Px.Lime else Px.Paper, description = "Toggle AR camera") {
                PixelText("AR", size = 10.sp)
            }
        }

        message?.let {
            Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 110.dp, start = 24.dp, end = 24.dp)
                .pixelPanel().padding(12.dp)) { BodyText(it, size = 17.sp) }
        }

        // Bottom: berry and orb pickers.
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (showBerries) Column(Modifier.pixelPanel().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Item.BERRY, Item.GOLDEN_BERRY).forEach { b ->
                        Row(Modifier.clickable(enabled = s.count(b) > 0) {
                            showBerries = false
                            scope.launch { if (vm.useBerry(b)) { berry = b; audio.sfx(Sfx.BERRY) } }
                        }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            ItemIcon(b, Modifier.size(32.dp), alpha = if (s.count(b) > 0) 1f else .35f)
                            Spacer(Modifier.width(6.dp))
                            PixelText("×${s.count(b)}", size = 9.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                HudButton({ if (berry == null && stage == Stage.READY) showBerries = !showBerries }, size = 58.dp,
                    color = if (berry != null) Px.Lime else Px.Paper, description = "Berries") {
                    ItemIcon(berry ?: Item.BERRY, Modifier.size(38.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            if (limited) {
                Badge("THROWS ${throwsLeft ?: 0}", Px.Yellow)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    HudButton({
                        val available = Item.orbs.filter { s.count(it) > 0 }
                        if (available.isNotEmpty()) orb = available[(available.indexOf(orb) + 1) % available.size]
                    }, size = 58.dp, description = "Switch orb") {
                        ItemIcon(orb, Modifier.size(40.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedPixelText("×${s.count(orb)}", size = 9.sp)
                }
            }
        }
    }
}

/** Fire-and-forget child animation inside a launched block. */
private fun kotlinx.coroutines.CoroutineScope.launch2(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) { launch(block = block) }

private const val CURVE_TURN = 5.5f          // ~315° of turning while dragging
private const val GUARD_WARNING_MS = 450L

