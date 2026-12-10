package id.lumentrail.game.ui.menus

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.domain.Dex
import id.lumentrail.game.domain.Element
import id.lumentrail.game.domain.Item
import id.lumentrail.game.domain.QuestType
import id.lumentrail.game.domain.Rules
import id.lumentrail.game.platform.Music
import id.lumentrail.game.platform.PlayMusic
import id.lumentrail.game.platform.Sfx
import id.lumentrail.game.ui.GameViewModel
import id.lumentrail.game.ui.Screen
import id.lumentrail.game.ui.kit.ArtImage
import id.lumentrail.game.ui.kit.Arts
import id.lumentrail.game.ui.kit.BeastSprite
import id.lumentrail.game.ui.kit.BodyText
import id.lumentrail.game.ui.kit.ItemIcon
import id.lumentrail.game.ui.kit.MenuPage
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.SegmentBar
import id.lumentrail.game.ui.kit.SpriteBank
import id.lumentrail.game.ui.kit.StatLine
import id.lumentrail.game.ui.kit.TrainerSprite
import id.lumentrail.game.ui.kit.pixelPanel
import id.lumentrail.game.ui.kit.rewardIcon

@Composable
fun BagScreen(vm: GameViewModel, s: GameSnapshot) {
    PlayMusic(Music.MENU)
    MenuPage("Bag", vm::back, background = Px.Orange) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PixelText("EGGS ${s.eggs.size}/${Rules.MAX_EGGS}", size = 10.sp, color = Px.White)
            if (s.eggs.isEmpty()) BodyText("Spin shrines to find eggs. Walk to hatch them!", color = Px.White)
            s.eggs.forEach { egg ->
                Row(Modifier.fillMaxWidth().pixelPanel().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ArtImage(Arts.egg, Modifier.size(44.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PixelText("${egg.km} KM EGG", size = 9.sp)
                        SegmentBar((egg.walked / egg.km).toFloat(), Modifier.fillMaxWidth(), color = Px.Lime, segments = 10, height = 8.dp)
                        BodyText("%.1f / %d km".format(egg.walked, egg.km), size = 13.sp, color = Px.Slate)
                    }
                    if (egg.ready) {
                        Spacer(Modifier.width(8.dp))
                        PixelButton("HATCH", { vm.hatch(egg.id, egg.km) }, color = Px.Yellow, enabled = !vm.busy, sound = Sfx.SELECT, textSize = 8.sp)
                    }
                }
            }
            PixelText("ITEMS", size = 10.sp, color = Px.White)
            Item.entries.forEach { item ->
                Row(Modifier.fillMaxWidth().pixelPanel().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ItemIcon(item, Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        PixelText(item.label.uppercase(), size = 9.sp)
                        BodyText(item.description, size = 14.sp, color = Px.Slate)
                    }
                    PixelText("×${s.count(item)}", size = 12.sp)
                }
            }
        }
    }
}

@Composable
fun QuestsScreen(vm: GameViewModel, s: GameSnapshot) {
    PlayMusic(Music.MENU)
    MenuPage("Daily Quests", vm::back, background = Px.Plum) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BodyText("New quests every day. Finish them all for a bonus!", color = Px.White)
            s.quests.forEach { q ->
                val type = QuestType.valueOf(q.type)
                val element = q.element?.let { Element.valueOf(it) }
                Column(Modifier.fillMaxWidth().pixelPanel(fill = if (q.claimed) Px.PaperShade else Px.Paper).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BodyText(type.describe(q.goal, element), Modifier.weight(1f), size = 17.sp)
                        rewardIcon(q.reward, Modifier.size(26.dp))
                        PixelText("×${q.rewardCount}", size = 8.sp)
                    }
                    SegmentBar(q.progress.toFloat() / q.goal, Modifier.fillMaxWidth(), color = if (q.complete) Px.Lime else Px.Sky, segments = 12, height = 10.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val shown = if (type == QuestType.WALK) "%.1f/%d km".format(q.progress / 1000.0, q.goal / 1000) else "${q.progress}/${q.goal}"
                        PixelText(shown, Modifier.weight(1f), size = 8.sp, color = Px.Slate)
                        when {
                            q.claimed -> PixelText("DONE ✓", size = 8.sp, color = Px.Green)
                            q.complete -> PixelButton("CLAIM", { vm.claimQuest(q.id) }, color = Px.Yellow, enabled = !vm.busy, sound = Sfx.COIN, textSize = 8.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(vm: GameViewModel, s: GameSnapshot) {
    val player = s.player ?: return
    PlayMusic(Music.MENU)
    var picking by remember { mutableStateOf(false) }
    MenuPage("Trainer", vm::back, background = Px.Blue) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().pixelPanel().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(90.dp, 130.dp).background(Px.Mist).clickable { picking = true }
                    .semantics { contentDescription = "Change trainer look" }, contentAlignment = Alignment.BottomCenter) {
                    TrainerSprite(player.avatar, Modifier.size(80.dp, 120.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PixelText(player.name.uppercase(), size = 13.sp)
                    PixelText("LEVEL ${s.level}", size = 10.sp, color = Px.Blue)
                    val xpInto = player.xp - Rules.xpForLevel(s.level)
                    val xpNeed = (Rules.xpForLevel(s.level + 1) - Rules.xpForLevel(s.level)).coerceAtLeast(1)
                    SegmentBar(if (s.level >= Rules.MAX_TRAINER_LEVEL) 1f else xpInto.toFloat() / xpNeed, Modifier.fillMaxWidth(), color = Px.Sky, segments = 12, height = 8.dp)
                    BodyText(if (s.level >= Rules.MAX_TRAINER_LEVEL) "Max level!" else "$xpInto / $xpNeed XP", size = 13.sp, color = Px.Slate)
                    PixelText("TAP SPRITE TO CHANGE", size = 6.sp, color = Px.Slate)
                }
            }
            Column(Modifier.fillMaxWidth().pixelPanel().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StatLine("BEASTS CAUGHT", "${player.caught}")
                StatLine("BEASTDEX", "${s.caughtSpecies} / ${Dex.all.size}")
                StatLine("DISTANCE", "%.2f km".format(player.meters / 1000))
                StatLine("SHRINES SPUN", "${player.spins}")
                StatLine("ARENAS WON", "${player.battlesWon}")
                StatLine("EGGS HATCHED", "${player.hatched}")
                StatLine("STARDUST", "${player.dust}")
            }
            s.buddy?.let { buddy ->
                Row(Modifier.fillMaxWidth().pixelPanel().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    BeastSprite(buddy.speciesId, Modifier.size(64.dp), shiny = buddy.shiny)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PixelText("BUDDY: ${buddy.displayName.uppercase()}", size = 9.sp)
                        SegmentBar((player.buddyMeters % 1000 / 1000).toFloat(), Modifier.fillMaxWidth(), color = Px.Yellow, segments = 10, height = 8.dp)
                        BodyText("Walk 1 km together to earn a candy.", size = 13.sp, color = Px.Slate)
                    }
                }
            }
        }
    }
    if (picking) AlertDialog(
        onDismissRequest = { picking = false },
        title = { PixelText("CHOOSE A LOOK", size = 11.sp) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpriteBank.avatars.forEach { a ->
                    Box(Modifier.weight(1f).height(110.dp).background(if (a == player.avatar) Px.Yellow else Px.Mist)
                        .clickable(role = Role.RadioButton) { vm.changeAvatar(a); picking = false }, contentAlignment = Alignment.BottomCenter) {
                        TrainerSprite(a, Modifier.size(64.dp, 100.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton({ picking = false }) { PixelText("CLOSE", size = 9.sp) } },
        containerColor = Px.Paper
    )
}

@Composable
fun SettingsScreen(vm: GameViewModel, s: GameSnapshot) {
    PlayMusic(Music.MENU)
    val context = LocalContext.current
    var confirmReset by remember { mutableStateOf(false) }
    MenuPage("Settings", vm::back, background = Px.Slate) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth().pixelPanel().padding(horizontal = 14.dp, vertical = 6.dp)) {
                Toggle("MUSIC", "Retro chiptune soundtrack", s.settings.music) { v -> vm.updateSettings { it.copy(music = v) } }
                Toggle("SOUND FX", "Cries, throws and hits", s.settings.sound) { v -> vm.updateSettings { it.copy(sound = v) } }
                Toggle("VIBRATION", "Rumble on catches and hits", s.settings.vibration) { v -> vm.updateSettings { it.copy(vibration = v) } }
                Toggle("AR CAMERA", "Show beasts through your camera", s.settings.arMode) { v -> vm.updateSettings { it.copy(arMode = v) } }
                Toggle("VIRTUAL WALK", "Explore with a joystick instead of GPS. Great for indoors.", s.settings.virtualWalk) { v ->
                    vm.updateSettings { it.copy(virtualWalk = v) }
                }
            }
            Column(Modifier.fillMaxWidth().pixelPanel().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelText("PLAY SAFE", size = 10.sp, color = Px.Red)
                BodyText("Stay aware of your surroundings. Don't play while driving, and never enter private or dangerous places to reach a beast.", size = 15.sp, color = Px.Slate)
            }
            Column(Modifier.fillMaxWidth().pixelPanel().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelText("CREDITS", size = 10.sp)
                BodyText("Creature, item and trainer sprites: the Tuxemon project (CC BY-SA). Music & sound: Juhani Junkala (CC0). Fonts: Press Start 2P, Pixelify Sans (OFL). Map: © OpenStreetMap contributors, OpenFreeMap.", size = 14.sp, color = Px.Slate)
                PixelButton("FULL CREDITS", {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Tuxemon/Tuxemon/blob/development/ATTRIBUTIONS.md"))) }
                }, Modifier.fillMaxWidth(), color = Px.Paper, textSize = 8.sp)
            }
            PixelButton("SAVE GAMES", { vm.go(Screen.Saves) }, Modifier.fillMaxWidth(), color = Px.Teal, textSize = 8.sp)
            PixelButton("RESET THIS SAVE", { confirmReset = true }, Modifier.fillMaxWidth(), color = Px.Red, textColor = Px.White, textSize = 8.sp)
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { PixelText("RESET?", size = 12.sp, color = Px.Red) },
        text = { BodyText("This deletes the trainer, every beast and all items in this save. Other saves stay. It can't be undone.") },
        confirmButton = { TextButton({ confirmReset = false; vm.reset() }) { PixelText("DELETE", size = 9.sp, color = Px.Red) } },
        dismissButton = { TextButton({ confirmReset = false }) { PixelText("KEEP", size = 9.sp) } },
        containerColor = Px.Paper
    )
}

@Composable
private fun Toggle(title: String, subtitle: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!value) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            PixelText(title, size = 9.sp)
            BodyText(subtitle, size = 14.sp, color = Px.Slate)
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Px.Green, checkedThumbColor = Px.White,
            uncheckedTrackColor = Px.Mist, uncheckedThumbColor = Px.Slate))
    }
}

