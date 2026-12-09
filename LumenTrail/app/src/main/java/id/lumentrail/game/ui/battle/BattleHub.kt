package id.lumentrail.game.ui.battle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.domain.Challenge
import id.lumentrail.game.domain.ChallengeKind
import id.lumentrail.game.domain.Rules
import id.lumentrail.game.platform.Music
import id.lumentrail.game.platform.PlayMusic
import id.lumentrail.game.ui.GameViewModel
import id.lumentrail.game.ui.Screen
import id.lumentrail.game.ui.kit.ArtImage
import id.lumentrail.game.ui.kit.Arts
import id.lumentrail.game.ui.kit.Badge
import id.lumentrail.game.ui.kit.BeastSprite
import id.lumentrail.game.ui.kit.BodyText
import id.lumentrail.game.ui.kit.ElementChip
import id.lumentrail.game.ui.kit.MenuPage
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.Stars
import id.lumentrail.game.ui.kit.TrainerSprite
import id.lumentrail.game.ui.kit.pixelPanel

/** One place to start any battle: training any time, plus the rivals and arenas around you. */
@Composable
fun BattleHubScreen(vm: GameViewModel, s: GameSnapshot) {
    PlayMusic(Music.MENU)
    val rivals = vm.visibleRivals().sortedBy { vm.distanceTo(it.geo) }.take(6)
    val arenas = vm.world.arenas.filter { !s.onCooldown(it.id, vm.now) }.sortedBy { vm.distanceTo(it.geo) }.take(4)
    MenuPage("Battle", onBack = vm::back, background = Px.Plum) {
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                HubCard(Px.Yellow, "TRAINING", "Spar with the professor's beasts. Always open, small XP reward.", "FIGHT", onClick = vm::startTraining) {
                    TrainerSprite("professor", Modifier.size(width = 40.dp, height = 80.dp))
                }
            }
            item { PixelText("RIVALS NEARBY", Modifier.padding(top = 6.dp), size = 10.sp, color = Px.White) }
            if (rivals.isEmpty()) item { BodyText("No rivals around. Walk a little to meet new trainers!", color = Px.Mist) }
            items(rivals, key = { it.id }) { r ->
                val distance = vm.distanceTo(r.geo)
                val near = distance <= Rules.SHRINE_RANGE_M
                HubCard(Px.Paper, r.trainer.title.uppercase(),
                    "${r.rank} · ${r.trainer.element?.label ?: "Mixed"} team · ${if (near) "in range" else "${distance.toInt()} m away"}",
                    if (near) "FIGHT" else "FAR", enabled = near, onClick = { vm.tapRival(r) }) {
                    TrainerSprite(r.trainer.avatar, Modifier.size(width = 40.dp, height = 80.dp))
                }
            }
            item { PixelText("ARENAS NEARBY", Modifier.padding(top = 6.dp), size = 10.sp, color = Px.White) }
            if (arenas.isEmpty()) item { BodyText("No open arenas nearby right now.", color = Px.Mist) }
            items(arenas, key = { it.id }) { a ->
                val distance = vm.distanceTo(a.geo)
                val near = distance <= Rules.SHRINE_RANGE_M
                HubCard(Px.Paper, "ARENA BOSS", "Tier ${a.tier} raid · ${if (near) "in range" else "${distance.toInt()} m away"}",
                    if (near) "FIGHT" else "FAR", enabled = near, onClick = { vm.tapArena(a) }) {
                    BeastSprite(a.bossId, Modifier.size(56.dp), silhouette = !s.dex.containsKey(a.bossId))
                }
            }
        }
    }
}

@Composable
private fun HubCard(fill: Color, title: String, subtitle: String, action: String, enabled: Boolean = true,
                    onClick: () -> Unit, icon: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().pixelPanel(fill = fill).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            PixelText(title, size = 9.sp, maxLines = 1)
            BodyText(subtitle, size = 13.sp)
        }
        PixelButton(action, onClick, color = if (enabled) Px.Red else Px.Mist, textColor = Px.White, enabled = enabled, textSize = 8.sp)
    }
}

/** Pick up to three beasts. The opponent's lead and element matchups are shown to guide the choice. */
@Composable
fun LobbyScreen(vm: GameViewModel, s: GameSnapshot, challenge: Challenge) {
    PlayMusic(Music.MENU)
    val byId = s.monsters.associateBy { it.id }
    val team = remember { vm.defaultTeam(challenge).toMutableStateList() }
    var picking by remember { mutableStateOf<Int?>(null) }
    val lead = challenge.foes.first()
    val title = when (challenge.kind) { ChallengeKind.RAID -> "Arena"; ChallengeKind.RIVAL -> "Rival"; ChallengeKind.TRAINING -> "Training" }
    MenuPage(title, onBack = vm::back, background = when (challenge.kind) { ChallengeKind.RAID -> Px.Plum; ChallengeKind.RIVAL -> Px.Navy; else -> Px.Teal }) {
        Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().pixelPanel().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                challenge.trainer?.let { TrainerSprite(it.avatar, Modifier.size(width = 44.dp, height = 88.dp)); Spacer(Modifier.width(8.dp)) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PixelText(if (challenge.kind == ChallengeKind.RAID) lead.species.name.uppercase() else challenge.title.uppercase(), size = 11.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stars(challenge.tier, size = 12.dp)
                        Spacer(Modifier.width(8.dp))
                        PixelText(if (challenge.kind == ChallengeKind.RAID) "CP ${(lead.cp * challenge.hpMultiplier / 2).toInt()}" else "${challenge.foes.size} BEASTS",
                            size = 8.sp, color = Px.Blue)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        challenge.foes.forEachIndexed { i, foe ->
                            // Only the lead is revealed for trainers; the rest stay a surprise.
                            BeastSprite(foe.speciesId, Modifier.size(44.dp), silhouette = i > 0 && challenge.kind != ChallengeKind.RAID)
                        }
                    }
                }
                ElementChip(lead.species.element)
            }
            BodyText(matchupHint(lead.species.element), size = 14.sp, color = Px.White)

            PixelText("YOUR TEAM", size = 10.sp, color = Px.White)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (slot in 0 until 3) {
                    val m = team.getOrNull(slot)?.let(byId::get)
                    Column(
                        Modifier.weight(1f).pixelPanel(fill = if (picking == slot) Px.Yellow else Px.Paper)
                            .clickable { picking = if (picking == slot) null else slot }.padding(8.dp)
                            .semantics { contentDescription = "Team slot ${slot + 1}" },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (m != null) {
                            BeastSprite(m.speciesId, Modifier.size(56.dp), shiny = m.shiny)
                            PixelText("CP${m.stats.cp}", size = 7.sp)
                            Spacer(Modifier.size(2.dp))
                            EffectBadge(m.species.element.against(lead.species.element))
                        } else {
                            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { PixelText("+", size = 18.sp, color = Px.Slate) }
                            PixelText("EMPTY", size = 7.sp, color = Px.Slate)
                        }
                    }
                }
            }

            picking?.let { slot ->
                LazyColumn(Modifier.weight(1f).fillMaxWidth().pixelPanel().padding(6.dp)) {
                    items(s.monsters.sortedByDescending { it.stats.cp * it.species.element.against(lead.species.element) }, key = { it.id }) { m ->
                        val inTeam = m.id in team
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = !inTeam) {
                                if (slot < team.size) team[slot] = m.id else team.add(m.id)
                                picking = null
                            }.padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BeastSprite(m.speciesId, Modifier.size(40.dp), shiny = m.shiny, alpha = if (inTeam) .4f else 1f)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                BodyText(m.displayName, size = 15.sp, maxLines = 1)
                                PixelText("CP ${m.stats.cp}", size = 7.sp, color = Px.Slate)
                            }
                            EffectBadge(m.species.element.against(lead.species.element))
                            Spacer(Modifier.width(6.dp))
                            ElementChip(m.species.element)
                        }
                    }
                }
            } ?: Spacer(Modifier.weight(1f))

            PixelButton("BATTLE!", { vm.replace(Screen.Battle(challenge, team.toList())) }, Modifier.fillMaxWidth(),
                color = Px.Red, textColor = Px.White, enabled = team.isNotEmpty(), textSize = 14.sp,
                leading = { ArtImage(Arts.swords, Modifier.size(20.dp)) })
        }
    }
}

@Composable
internal fun EffectBadge(effectiveness: Double) = when {
    effectiveness > 1.0 -> Badge("STRONG", Px.Green, textColor = Px.White)
    effectiveness < 1.0 -> Badge("WEAK", Px.Slate, textColor = Px.White)
    else -> Badge("EVEN", Px.Mist)
}

private fun matchupHint(e: id.lumentrail.game.domain.Element): String {
    val counters = id.lumentrail.game.domain.Element.entries.filter { it.against(e) > 1.0 }
    return if (counters.isEmpty()) "Any type works — bring your strongest!"
    else "Tip: ${counters.joinToString(" or ") { it.label }} beasts hit ${e.label} hard."
}
