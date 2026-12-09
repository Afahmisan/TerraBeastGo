package id.lumentrail.game.ui.map

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.domain.Item
import id.lumentrail.game.domain.Phase
import id.lumentrail.game.domain.Rules
import id.lumentrail.game.domain.Dex
import id.lumentrail.game.domain.WildSpawn
import id.lumentrail.game.platform.LocalAudio
import id.lumentrail.game.platform.Music
import id.lumentrail.game.platform.Sfx
import id.lumentrail.game.platform.PlayMusic
import id.lumentrail.game.ui.GameViewModel
import id.lumentrail.game.ui.Screen
import id.lumentrail.game.ui.kit.ArtImage
import id.lumentrail.game.ui.kit.Arts
import id.lumentrail.game.ui.kit.BeastSprite
import id.lumentrail.game.ui.kit.BodyText
import id.lumentrail.game.ui.kit.HudButton
import id.lumentrail.game.ui.kit.ItemIcon
import id.lumentrail.game.ui.kit.OutlinedPixelText
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.SegmentBar
import id.lumentrail.game.ui.kit.TrainerSprite
import id.lumentrail.game.ui.kit.pixelPanel
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun MapScreen(vm: GameViewModel, s: GameSnapshot) {
    val phase = vm.phase
    PlayMusic(when (phase) { Phase.DAY -> Music.MAP_DAY; Phase.DUSK -> Music.MAP_DUSK; Phase.NIGHT -> Music.MAP_NIGHT })
    val virtual = s.settings.virtualWalk
    var permissionRevision by remember { mutableIntStateOf(0) }
    var online by remember { mutableStateOf(true) }
    var menuOpen by remember { mutableStateOf(false) }
    val mapState = remember { MapState() }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.none { it }) vm.say("Playing in virtual-walk mode. You can switch in Profile.")
        if (result.values.none { it }) vm.updateSettings { it.copy(virtualWalk = true) }
        permissionRevision++
    }
    val hasPermission = remember(permissionRevision) { vm.tracker.hasPermission() }

    LaunchedEffect(virtual) { vm.enterMap() }
    DisposableEffect(virtual, hasPermission) {
        if (!virtual && hasPermission) vm.tracker.start()
        onDispose { vm.tracker.stop(); vm.persistVirtualPosition() }
    }
    LaunchedEffect(vm.tracker) { vm.tracker.fix.collect { fix -> fix?.let(vm::onFix) } }

    val spawns = vm.visibleSpawns()
    val now = vm.now
    val moving = System.currentTimeMillis() - vm.lastMoveAt < 900

    Box(Modifier.fillMaxSize().background(Px.Ink)) {
        WorldMap(
            state = mapState, phase = phase, player = vm.position, avatar = s.player?.avatar ?: "catgirl",
            headingDeg = vm.heading, moving = moving, spawns = spawns,
            shrines = vm.world.shrines.map { it to s.onCooldown(it.id, now) },
            arenas = vm.world.arenas.map { it to s.onCooldown(it.id, now) },
            rivals = vm.visibleRivals(),
            onTap = { target ->
                when (target) {
                    is MapTarget.Beast -> vm.tapSpawn(target.spawn)
                    is MapTarget.Place -> vm.tapShrine(target.shrine)
                    is MapTarget.Gym -> vm.tapArena(target.arena)
                    is MapTarget.Foe -> vm.tapRival(target.rival)
                }
            },
            onOnline = { online = it },
            modifier = Modifier.fillMaxSize()
        )

        TopHud(vm, s, phase, virtual, online, Modifier.align(Alignment.TopCenter))

        if (vm.position == null) {
            Column(
                Modifier.align(Alignment.Center).padding(28.dp).pixelPanel().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!hasPermission && !virtual) {
                    PixelText("WHERE ARE YOU?", size = 12.sp)
                    BodyText("TerraBeast GO uses your location while the map is open to place beasts around you. Nothing is stored.",
                        align = TextAlign.Center)
                    PixelButton("ALLOW LOCATION", {
                        launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }, Modifier.fillMaxWidth(), color = Px.Green)
                } else {
                    PixelText("SEARCHING GPS…", size = 12.sp)
                    BodyText("Head outside for a better signal, or play indoors.", align = TextAlign.Center)
                }
                PixelButton("PLAY INDOORS", { vm.updateSettings { it.copy(virtualWalk = true) } },
                    Modifier.fillMaxWidth(), color = Px.Yellow)
            }
        }

        // Bottom HUD
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
            if (virtual) Joystick(Modifier.align(Alignment.BottomStart)) { dx, dy, dt ->
                vm.walkVirtually(dx, dy, mapState.bearing, dt)
            }
            MenuOrb(attention = s.eggs.any { it.ready } || s.quests.any { it.complete && !it.claimed },
                modifier = Modifier.align(Alignment.BottomCenter)) { menuOpen = true }
            Nearby(vm, s, spawns, Modifier.align(Alignment.BottomEnd))
        }

        PixelText("© OpenStreetMap · OpenMapTiles · OpenFreeMap", Modifier.align(Alignment.BottomCenter)
            .navigationBarsPadding().padding(bottom = 2.dp).background(Color(0x99F4F4F4)).padding(horizontal = 4.dp, vertical = 1.dp),
            size = 5.sp, color = Px.Ink)

        AnimatedVisibility(menuOpen, enter = fadeIn() + scaleIn(initialScale = .9f), exit = fadeOut() + scaleOut(targetScale = .9f)) {
            MainMenu(s, onClose = { menuOpen = false }) { screen -> menuOpen = false; vm.go(screen) }
        }
    }
}

@Composable
private fun TopHud(vm: GameViewModel, s: GameSnapshot, phase: Phase, virtual: Boolean, online: Boolean, modifier: Modifier) {
    val player = s.player ?: return
    val level = s.level
    val floor = Rules.xpForLevel(level)
    val next = Rules.xpForLevel(level + 1)
    Row(modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.Top) {
        Row(
            Modifier.pixelPanel().clickable { vm.go(Screen.Profile) }.padding(horizontal = 8.dp, vertical = 6.dp)
                .semantics { contentDescription = "Trainer profile" },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(40.dp, 52.dp).background(Px.Sky)) { TrainerSprite(player.avatar, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.width(118.dp)) {
                PixelText(player.name, size = 9.sp, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                PixelText("LV $level", size = 11.sp, color = Px.Blue)
                Spacer(Modifier.height(4.dp))
                SegmentBar(if (level >= Rules.MAX_TRAINER_LEVEL) 1f else (player.xp - floor).toFloat() / (next - floor),
                    Modifier.fillMaxWidth(), color = Px.Sky, segments = 8, height = 9.dp)
            }
        }
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.pixelPanel().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtImage(when (phase) { Phase.DAY -> Arts.sun; Phase.DUSK -> Arts.dusk; Phase.NIGHT -> Arts.moon }, Modifier.size(24.dp))
                Spacer(Modifier.width(6.dp))
                PixelText(phase.label.uppercase(), size = 8.sp)
            }
            val status = when {
                virtual -> "VIRTUAL WALK"
                vm.accuracy != null -> "GPS ±${vm.accuracy!!.roundToInt()}m"
                else -> "GPS…"
            }
            Box(Modifier.background(Px.Ink).padding(horizontal = 6.dp, vertical = 4.dp)) {
                PixelText(status, size = 7.sp, color = if (virtual) Px.Yellow else Px.Lime)
            }
            if (!online) Box(Modifier.background(Px.Red).padding(horizontal = 6.dp, vertical = 4.dp)) {
                PixelText("OFFLINE MAP", size = 7.sp, color = Px.White)
            }
        }
    }
}

@Composable
private fun MenuOrb(attention: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier) {
        HudButton(onClick, size = 76.dp, color = Px.White, description = "Open menu") {
            ItemIcon(Item.ORB, Modifier.size(56.dp))
        }
        if (attention) Box(Modifier.align(Alignment.TopEnd).size(20.dp).background(Px.Ink, CircleShape).padding(2.dp)
            .background(Px.Red, CircleShape), contentAlignment = Alignment.Center) {
            PixelText("!", size = 8.sp, color = Px.White)
        }
    }
}

/** The nearby tracker: closest beasts, silhouetted until you've seen them. */
@Composable
private fun Nearby(vm: GameViewModel, s: GameSnapshot, spawns: List<WildSpawn>, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val nearest = spawns.map { it to vm.distanceTo(it.geo) }.sortedBy { it.second }.take(6)
    Column(modifier, horizontalAlignment = Alignment.End) {
        AnimatedVisibility(open) {
            Column(Modifier.width(184.dp).pixelPanel().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PixelText("NEARBY", size = 9.sp, color = Px.Red)
                if (nearest.isEmpty()) BodyText("Walk around to find beasts.", size = 14.sp)
                nearest.forEach { (spawn, distance) ->
                    val seen = s.dex.containsKey(spawn.speciesId)
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.tapSpawn(spawn) }.padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BeastSprite(spawn.speciesId, Modifier.size(36.dp), silhouette = !seen, shiny = spawn.shiny && seen)
                        Spacer(Modifier.width(6.dp))
                        BodyText(if (seen) Dex[spawn.speciesId].name else "???", Modifier.weight(1f), size = 14.sp, maxLines = 1)
                        PixelText(if (distance <= Rules.CATCH_RANGE_M) "GO!" else "${distance.roundToInt()}m", size = 7.sp,
                            color = if (distance <= Rules.CATCH_RANGE_M) Px.Green else Px.Slate)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.pixelPanel().clickable { open = !open }.padding(6.dp).semantics { contentDescription = "Nearby beasts" },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            nearest.take(3).forEach { (spawn, _) ->
                BeastSprite(spawn.speciesId, Modifier.size(30.dp), silhouette = !s.dex.containsKey(spawn.speciesId))
            }
            if (nearest.isEmpty()) ArtImage(Arts.paw, Modifier.size(24.dp))
        }
    }
}

/** A virtual thumbstick for indoor play. Reports a −1..1 vector and the frame time. */
@Composable
private fun Joystick(modifier: Modifier, onMove: (Float, Float, Float) -> Unit) {
    val radius = 46.dp
    val radiusPx = with(LocalDensity.current) { radius.toPx() }
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    val move by rememberUpdatedState(onMove)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { t ->
                if (last != 0L && (dx != 0f || dy != 0f)) move(dx, dy, ((t - last) / 1e9f).coerceAtMost(.1f))
                last = t
            }
        }
    }
    Box(
        modifier.size(radius * 2 + 20.dp)
            .drawBehind {
                drawCircle(Color(0x661A1C2C), radius = size.minDimension / 2)
                drawCircle(Color(0x99F4F4F4), radius = size.minDimension / 2 - 3.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start ->
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val v = (start - c) / radiusPx
                        val len = hypot(v.x, v.y).coerceAtLeast(1f)
                        dx = v.x / len; dy = v.y / len
                    },
                    onDragEnd = { dx = 0f; dy = 0f },
                    onDragCancel = { dx = 0f; dy = 0f }
                ) { change, _ ->
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val v = (change.position - c) / radiusPx
                    val len = hypot(v.x, v.y).coerceAtLeast(1f)
                    dx = v.x / len; dy = v.y / len
                }
            }
            .semantics { contentDescription = "Walk joystick" },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.offset { IntOffset((dx * radiusPx).roundToInt(), (dy * radiusPx).roundToInt()) }
            .size(44.dp).background(Px.Ink, CircleShape).padding(3.dp).background(Px.Yellow, CircleShape))
        if (dx == 0f && dy == 0f) OutlinedPixelText("WALK", Modifier.offset(y = 40.dp), size = 7.sp)
    }
}

@Composable
private fun MainMenu(s: GameSnapshot, onClose: () -> Unit, open: (Screen) -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC1A1C2C)).clickable(onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val readyEggs = s.eggs.count { it.ready }
            val claimable = s.quests.count { it.complete && !it.claimed }
            Row(
                Modifier.width(314.dp).pixelPanel(fill = Px.Red).clickable { open(Screen.BattleHub) }.padding(10.dp)
                    .semantics { contentDescription = "Battle" },
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtImage(Arts.swords, Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    PixelText("BATTLE", size = 14.sp, color = Px.White)
                    Spacer(Modifier.height(4.dp))
                    BodyText("Training · Rivals · Arenas", size = 13.sp, color = Px.White)
                }
                PixelText("▶", size = 14.sp, color = Px.Yellow)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MenuTile("BEASTS", "${s.monsters.size}", Px.Orange, { open(Screen.Beasts) }) { BeastSprite(s.buddy?.speciesId ?: "agnite", Modifier.fillMaxSize()) }
                MenuTile("DEX", "${s.caughtSpecies}/${Dex.all.size}", Px.Red, { open(Screen.Dex) }) { ArtImage(Arts.dex, Modifier.fillMaxSize()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MenuTile("BAG", if (readyEggs > 0) "EGG READY!" else "${s.items.values.sum()} items", Px.Yellow, { open(Screen.Bag) }) { ArtImage(Arts.bag, Modifier.fillMaxSize()) }
                MenuTile("QUESTS", if (claimable > 0) "$claimable READY!" else "Daily", Px.Lime, { open(Screen.Quests) }) { ArtImage(Arts.research, Modifier.fillMaxSize()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MenuTile("TRAINER", "Lv ${s.level}", Px.Sky, { open(Screen.Profile) }) {
                    s.player?.let { TrainerSprite(it.avatar, Modifier.fillMaxSize()) }
                }
                MenuTile("SETTINGS", "Sound · Walk", Px.Mist, { open(Screen.Settings) }) { ArtImage(Arts.gear, Modifier.fillMaxSize()) }
            }
            HudButton(onClose, size = 64.dp, color = Px.White, description = "Close menu") { PixelText("✕", size = 16.sp) }
        }
    }
}

@Composable
private fun MenuTile(title: String, subtitle: String, color: Color, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val audio = LocalAudio.current
    Column(
        Modifier.width(150.dp).pixelPanel(fill = color).clickable { audio.sfx(Sfx.SELECT); onClick() }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(64.dp)) { icon() }
        Spacer(Modifier.height(8.dp))
        PixelText(title, size = 10.sp)
        Spacer(Modifier.height(4.dp))
        BodyText(subtitle, size = 14.sp, color = Px.Ink)
    }
}
