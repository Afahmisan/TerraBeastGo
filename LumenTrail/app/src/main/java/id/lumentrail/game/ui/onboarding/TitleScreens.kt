package id.lumentrail.game.ui.onboarding

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.domain.Dex
import kotlinx.coroutines.delay
import id.lumentrail.game.domain.Phase
import id.lumentrail.game.domain.Rarity
import id.lumentrail.game.domain.Species
import id.lumentrail.game.platform.LocalAudio
import id.lumentrail.game.platform.Music
import id.lumentrail.game.platform.PlayMusic
import id.lumentrail.game.platform.Sfx
import id.lumentrail.game.ui.GameViewModel
import id.lumentrail.game.ui.kit.BeastSprite
import id.lumentrail.game.ui.kit.BodyText
import id.lumentrail.game.ui.kit.DialogueBox
import id.lumentrail.game.ui.kit.ElementChip
import id.lumentrail.game.ui.kit.Facing
import id.lumentrail.game.ui.kit.OutlinedPixelText
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.Scenery
import id.lumentrail.game.ui.kit.SpriteBank
import id.lumentrail.game.ui.kit.TrainerSprite
import id.lumentrail.game.ui.kit.body
import id.lumentrail.game.ui.kit.checker
import id.lumentrail.game.ui.kit.pixelPanel
import id.lumentrail.game.ui.kit.scanlines
import kotlin.math.sin

/** Attract screen: a bobbing logo over a parade of beasts. Any tap continues. */
@Composable
fun TitleScreen(vm: GameViewModel, s: GameSnapshot) {
    PlayMusic(Music.TITLE)
    val audio = LocalAudio.current
    val parade = remember { Dex.all.shuffled().take(6) }
    val t = rememberInfiniteTransition(label = "title")
    val scroll by t.animateFloat(0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "scroll")
    val bob by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1_400), RepeatMode.Reverse), label = "bob")
    val blink by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "blink")

    Box(
        Modifier.fillMaxSize().checker(Px.Navy, Px.Blue.copy(alpha = .55f), 16.dp)
            .clickable(onClickLabel = "Start") { audio.sfx(Sfx.SELECT); vm.start() }
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))
            Column(Modifier.offset(y = (bob * 8).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                OutlinedPixelText("TERRA", size = 40.sp, color = Px.Yellow)
                Spacer(Modifier.height(6.dp))
                OutlinedPixelText("BEAST", size = 40.sp, color = Px.Orange)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.pixelPanel(fill = Px.Red).padding(horizontal = 14.dp, vertical = 6.dp)) {
                    PixelText("GO!", size = 22.sp, color = Px.White)
                }
            }
            Spacer(Modifier.height(20.dp))
            OutlinedPixelText("${Dex.all.size} BEASTS TO DISCOVER", size = 9.sp, color = Px.Cyan)
            // A featured beast takes the stage, like the legendary on a classic title screen.
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val featured = remember { Dex.all.filter { it.evolvesTo == null && it.rarity >= Rarity.RARE }.shuffled() }
                var index by remember { mutableIntStateOf(0) }
                LaunchedEffect(Unit) { while (true) { delay(3_200); index = (index + 1) % featured.size } }
                Crossfade(featured[index].id, animationSpec = tween(500), label = "featured") { id ->
                    BeastSprite(id, Modifier.size(220.dp).offset(y = (-bob * 6).dp))
                }
            }
            // Parade: beasts march across a grass strip.
            BoxWithConstraints(Modifier.fillMaxWidth().height(110.dp)) {
                val w = maxWidth
                Box(Modifier.fillMaxWidth().height(26.dp).align(Alignment.BottomCenter).checker(Px.Green, Px.Teal, 6.dp))
                parade.forEachIndexed { i, sp ->
                    val p = ((scroll + i / parade.size.toFloat()) % 1f)
                    val hop = (kotlin.math.abs(sin((p * 40 + i) * 1.3f)) * 6).dp
                    BeastSprite(
                        sp.id,
                        Modifier.size(72.dp).align(Alignment.BottomStart)
                            .offset(x = (w + 72.dp) * p - 72.dp, y = -(14.dp) - hop)
                            .graphicsLayer { scaleX = -1f }
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            if (blink < .6f) OutlinedPixelText("TAP TO START", size = 14.sp) else Spacer(Modifier.height(22.dp))
            Spacer(Modifier.height(18.dp))
            val returning = s.player?.name
            PixelText(if (returning != null) "WELCOME BACK, ${returning.uppercase()}" else "A NEW ADVENTURE AWAITS",
                size = 8.sp, color = Px.Mist, align = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            PixelText("SPRITES: TUXEMON · MUSIC: JUHANI JUNKALA", size = 6.sp, color = Px.Slate, align = TextAlign.Center)
        }
        Box(Modifier.fillMaxSize().scanlines())
    }
}

private enum class Step { INTRO, NAME, AVATAR, STARTER, MODE }

/** Professor-led onboarding: name, look, starter and how to explore. */
@Composable
fun OnboardingScreen(vm: GameViewModel) {
    PlayMusic(Music.MENU)
    var step by rememberSaveable { mutableStateOf(Step.INTRO) }
    var name by rememberSaveable { mutableStateOf("") }
    var avatar by rememberSaveable { mutableStateOf(SpriteBank.avatars.first()) }
    var starter by rememberSaveable { mutableStateOf<String?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight
        Scenery(Dex.starters[0].element, Phase.DAY, Modifier.fillMaxSize(), platformY = PLATFORM_Y)
        // The professor stands on the platform; dialogue and choices sit at the bottom like a handheld RPG.
        if (step != Step.STARTER) {
            TrainerSprite("professor", Modifier.align(Alignment.TopCenter).offset(y = h * PLATFORM_Y - 150.dp).size(width = 80.dp, height = 160.dp))
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = h)
                .statusBarsPadding().navigationBarsPadding().imePadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Bottom)
        ) {
            when (step) {
                Step.INTRO -> Intro { step = Step.NAME }
                Step.NAME -> NameStep(name, { name = it.take(14) }) { step = Step.AVATAR }
                Step.AVATAR -> AvatarStep(avatar, { avatar = it }) { step = Step.STARTER }
                Step.STARTER -> StarterStep(name, starter, { starter = it }) { step = Step.MODE }
                Step.MODE -> ModeStep(vm.busy) { virtual ->
                    vm.createTrainer(name.trim().ifBlank { "Ranger" }, avatar, starter ?: Dex.starters[0].id, virtual)
                }
            }
        }
    }
}

private const val PLATFORM_Y = .42f


@Composable
private fun Intro(onNext: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val lines = listOf(
        "Hello there! Welcome to the world of TERRABEASTS!",
        "Wild beasts roam the streets and parks around you. Walk outside, find them on your map and catch them with Orbs!",
        "Spin Shrines for supplies, hatch Eggs by walking, and battle Arena bosses with your team. First, tell me about yourself!"
    )
    DialogueBox(lines[page]) { if (page < lines.lastIndex) page++ else onNext() }
}

@Composable
private fun NameStep(name: String, onName: (String) -> Unit, onNext: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    DialogueBox("What is your name, trainer?")
    Box(Modifier.fillMaxWidth().pixelPanel(fill = Px.White).padding(16.dp)) {
        if (name.isEmpty()) BodyText("Type your name…", size = 22.sp, color = Px.Mist)
        BasicTextField(
            name, onName, Modifier.fillMaxWidth().semantics { contentDescription = "Trainer name" },
            textStyle = body(22.sp), singleLine = true, cursorBrush = SolidColor(Px.Red),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); if (name.isNotBlank()) onNext() })
        )
    }
    PixelButton("NEXT ▶", { keyboard?.hide(); onNext() }, Modifier.fillMaxWidth(), color = Px.Yellow, enabled = name.isNotBlank())
}

@Composable
private fun AvatarStep(avatar: String, onAvatar: (String) -> Unit, onNext: () -> Unit) {
    DialogueBox("Now, what do you look like?")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SpriteBank.avatars.forEachIndexed { i, a ->
            val selected = a == avatar
            Box(
                Modifier.weight(1f).height(150.dp)
                    .pixelPanel(fill = if (selected) Px.Yellow else Px.Paper)
                    .clickable(role = Role.RadioButton, onClickLabel = "Choose look ${i + 1}") { onAvatar(a) }
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                TrainerSprite(a, Modifier.fillMaxSize(), if (selected) Facing.DOWN else Facing.DOWN, frame = if (selected) 0 else 1)
            }
        }
    }
    PixelButton("THIS IS ME! ▶", onNext, Modifier.fillMaxWidth(), color = Px.Yellow)
}

@Composable
private fun StarterStep(name: String, starter: String?, onStarter: (String) -> Unit, onNext: () -> Unit) {
    val audio = LocalAudio.current
    DialogueBox("${name.trim().ifBlank { "Ranger" }}, choose your first partner! Each one grows into a powerful evolution.")
    Dex.starters.forEach { sp ->
        StarterCard(sp, sp.id == starter) { audio.cry(sp.id); onStarter(sp.id) }
    }
    PixelButton("I CHOOSE YOU! ▶", onNext, Modifier.fillMaxWidth(), color = Px.Red, textColor = Px.White, enabled = starter != null)
}

@Composable
private fun StarterCard(species: Species, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .pixelPanel(fill = if (selected) Px.Yellow else Px.Paper)
            .clickable(role = Role.RadioButton, onClickLabel = "Choose ${species.name}", onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(84.dp).background(Px.element(species.element).copy(alpha = .25f)), contentAlignment = Alignment.Center) {
            BeastSprite(species.id, Modifier.size(80.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelText(species.name.uppercase(), size = 11.sp)
                Spacer(Modifier.width(8.dp))
                ElementChip(species.element)
            }
            BodyText(species.description, size = 14.sp)
        }
    }
}

@Composable
private fun ModeStep(busy: Boolean, onPick: (virtual: Boolean) -> Unit) {
    DialogueBox("Last question! How will you explore? You can change this later in Settings.")
    ModeCard("WALK OUTSIDE", "Use GPS. Real steps hatch eggs and find new beasts around you.", Px.Green, busy) { onPick(false) }
    ModeCard("PLAY INDOORS", "Walk your trainer with an on-screen joystick around a virtual spot.", Px.Sky, busy) { onPick(true) }
}

@Composable
private fun ModeCard(title: String, body: String, color: androidx.compose.ui.graphics.Color, busy: Boolean, onClick: () -> Unit) {
    val audio = LocalAudio.current
    Column(
        Modifier.fillMaxWidth().pixelPanel(fill = color)
            .clickable(enabled = !busy, role = Role.Button) { audio.sfx(Sfx.SELECT); onClick() }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PixelText(title, size = 12.sp)
        BodyText(body, size = 16.sp)
    }
}
