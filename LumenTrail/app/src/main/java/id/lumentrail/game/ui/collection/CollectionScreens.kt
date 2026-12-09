package id.lumentrail.game.ui.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.data.MonsterEntity
import id.lumentrail.game.domain.Dex
import id.lumentrail.game.domain.Element
import id.lumentrail.game.domain.Rules
import id.lumentrail.game.domain.Species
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
import id.lumentrail.game.ui.kit.ElementChip
import id.lumentrail.game.ui.kit.HpBar
import id.lumentrail.game.ui.kit.MenuPage
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.RarityCard
import id.lumentrail.game.ui.kit.color
import id.lumentrail.game.ui.kit.Scenery
import id.lumentrail.game.ui.kit.SegmentBar
import id.lumentrail.game.ui.kit.Stars
import id.lumentrail.game.ui.kit.StatLine
import id.lumentrail.game.ui.kit.body
import id.lumentrail.game.ui.kit.pixelPanel

private enum class Sort(val label: String) { RECENT("NEW"), CP("CP"), RARITY("RARE"), NUMBER("NO."), NAME("A-Z") }

@Composable
fun BeastsScreen(vm: GameViewModel, s: GameSnapshot) {
    PlayMusic(Music.MENU)
    var sort by rememberSaveable { mutableStateOf(Sort.RECENT) }
    var filter by rememberSaveable { mutableStateOf<Element?>(null) }
    val list = s.monsters.filter { filter == null || it.species.element == filter }.let { all ->
        when (sort) {
            Sort.RECENT -> all.sortedByDescending { it.caughtAt }
            Sort.CP -> all.sortedByDescending { it.stats.cp }
            Sort.RARITY -> all.sortedWith(compareByDescending<MonsterEntity> { it.species.rarity }.thenByDescending { it.stats.cp })
            Sort.NUMBER -> all.sortedWith(compareBy({ it.species.dex }, { -it.stats.cp }))
            Sort.NAME -> all.sortedBy { it.displayName }
        }.sortedByDescending { it.favorite }
    }
    MenuPage("Beasts ${s.monsters.size}", vm::back, background = Px.Teal, actions = {
        PixelButton(sort.label, { sort = Sort.entries[(sort.ordinal + 1) % Sort.entries.size] }, color = Px.Yellow, sound = Sfx.TAP, textSize = 8.sp)
    }) {
        LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip("ALL", Px.White, filter == null) { filter = null } }
            items(Element.entries) { e -> FilterChip(e.label.uppercase(), Px.element(e), filter == e) { filter = if (filter == e) null else e } }
        }
        if (list.isEmpty()) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            BodyText("No beasts here yet. Go explore!", color = Px.White, align = TextAlign.Center)
        }
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { m -> BeastCard(m, s.buddy?.id == m.id) { vm.go(Screen.Detail(m.id)) } }
        }
    }
}

@Composable
private fun FilterChip(label: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.background(Px.Ink).padding(2.dp).background(if (selected) color else Px.Night)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp)
    ) { PixelText(label, size = 7.sp, color = if (selected) Px.Ink else color) }
}

@Composable
private fun BeastCard(m: MonsterEntity, buddy: Boolean, onClick: () -> Unit) {
    RarityCard(
        m.species, m.displayName, m.stats.cp, m.shiny,
        Modifier.clickable(onClick = onClick)
            .semantics { contentDescription = "${m.displayName}, ${m.species.rarity.label}, CP ${m.stats.cp}" },
        corner = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (m.favorite) PixelText("♥", size = 8.sp, color = Px.Red)
                if (buddy) ArtImage(Arts.paw, Modifier.size(12.dp))
            }
        }
    )
}

@Composable
fun DetailScreen(vm: GameViewModel, s: GameSnapshot, id: String) {
    val m = s.monsters.firstOrNull { it.id == id }
    if (m == null) { androidx.compose.runtime.LaunchedEffect(id) { vm.back() }; return }
    val stats = m.stats
    val species = m.species
    var renaming by remember { mutableStateOf(false) }
    var confirmRelease by remember { mutableStateOf(false) }
    val candy = s.candy(m.speciesId)
    val dust = s.player?.dust ?: 0
    PlayMusic(Music.MENU)
    MenuPage(species.name, vm::back, background = darkFor(species.element), actions = {
        PixelButton(if (m.favorite) "♥" else "♡", { vm.toggleFavorite(m) }, color = if (m.favorite) Px.Red else Px.Paper, sound = Sfx.TAP)
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(250.dp)) {
                Scenery(species.element, vm.phase, Modifier.fillMaxSize(), platformY = .82f)
                BeastSprite(m.speciesId, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).size(200.dp), shiny = m.shiny)
                Box(Modifier.align(Alignment.TopCenter).padding(10.dp).background(Px.Ink).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    PixelText("CP ${stats.cp}", size = 16.sp, color = Px.White)
                }
                if (m.shiny) Badge("SHINY ★", Px.Yellow, Modifier.align(Alignment.TopEnd).padding(10.dp))
            }
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.fillMaxWidth().pixelPanel().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelText(m.displayName, Modifier.weight(1f).clickable { renaming = true }, size = 13.sp)
                        PixelText("✎", Modifier.clickable { renaming = true }.padding(4.dp), size = 10.sp, color = Px.Slate)
                    }
                    HpBar(stats.maxHp, stats.maxHp, Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ElementChip(species.element)
                        Spacer(Modifier.width(8.dp))
                        Badge(species.rarity.label.uppercase(), species.rarity.color)
                        Spacer(Modifier.weight(1f))
                        PixelText("No.%03d".format(species.dex), size = 8.sp, color = Px.Slate)
                    }
                    BodyText(species.description, size = 15.sp, color = Px.Slate)
                }
                Column(Modifier.fillMaxWidth().pixelPanel().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatLine("LEVEL", "${stats.level}")
                    StatLine("HP", "${stats.maxHp}")
                    StatLine("MOVES", "${species.element.fastMove} · ${species.element.chargedMove}")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelText("SKILL", Modifier.weight(1f), size = 9.sp, color = Px.Slate)
                        Badge(species.rarity.trait.label.uppercase(), species.rarity.color)
                    }
                    BodyText(species.rarity.trait.description, size = 13.sp, color = Px.Slate)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelText("APPRAISAL", Modifier.weight(1f), size = 9.sp, color = Px.Slate)
                        if (stats.stars == 4) Badge("PERFECT", Px.Yellow) else Stars(stats.stars)
                    }
                    IvBar("ATTACK", stats.ivAtk); IvBar("DEFENSE", stats.ivDef); IvBar("STAMINA", stats.ivSta)
                }
                Column(Modifier.fillMaxWidth().pixelPanel().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtImage(Arts.dust, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
                        PixelText("$dust", Modifier.weight(1f), size = 10.sp)
                        ArtImage(Arts.candy, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
                        PixelText("$candy ${Dex[Dex.family(m.speciesId)].name.uppercase()}", size = 8.sp)
                    }
                    val maxLevel = Rules.maxBeastLevel(s.level)
                    val upDust = Rules.powerUpDust(stats.level)
                    val upCandy = Rules.powerUpCandy(stats.level)
                    PixelButton(if (stats.level >= maxLevel) "MAX LEVEL FOR NOW" else "POWER UP  ✦$upDust  ◆$upCandy",
                        { vm.powerUp(m) {} }, Modifier.fillMaxWidth(), color = Px.Sky,
                        enabled = stats.level < maxLevel && dust >= upDust && candy >= upCandy && !vm.busy, sound = Sfx.POWER_UP, textSize = 8.sp)
                    species.evolvesTo?.let { next ->
                        val cost = Dex.evolveCost(m.speciesId) ?: 0
                        val seen = s.dex.containsKey(next)
                        PixelButton("EVOLVE → ${if (seen) Dex[next].name.uppercase() else "???"}  ◆$cost",
                            { vm.evolve(m) }, Modifier.fillMaxWidth(), color = Px.Lime, enabled = candy >= cost && !vm.busy, textSize = 8.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val isBuddy = s.buddy?.id == m.id
                    PixelButton(if (isBuddy) "BUDDY ✓" else "MAKE BUDDY", { if (!isBuddy) vm.setBuddy(m) }, Modifier.weight(1f),
                        color = if (isBuddy) Px.Yellow else Px.Paper, textSize = 8.sp)
                    PixelButton("RELEASE", { confirmRelease = true }, Modifier.weight(1f), color = Px.Red, textColor = Px.White,
                        enabled = s.monsters.size > 1 && !m.favorite && !isBuddy, textSize = 8.sp)
                }
                if (m.favorite || s.buddy?.id == m.id) BodyText("Favourites and buddies can't be released.", size = 13.sp, color = Px.White)
            }
        }
    }
    if (renaming) RenameDialog(m.displayName, onDismiss = { renaming = false }) { vm.rename(m, it); renaming = false }
    if (confirmRelease) AlertDialog(
        onDismissRequest = { confirmRelease = false },
        title = { PixelText("RELEASE?", size = 12.sp) },
        text = { BodyText("${m.displayName} will return to the wild. You'll receive 1 candy.") },
        confirmButton = { TextButton({ confirmRelease = false; vm.transfer(m) }) { PixelText("RELEASE", size = 9.sp, color = Px.Red) } },
        dismissButton = { TextButton({ confirmRelease = false }) { PixelText("KEEP", size = 9.sp) } },
        containerColor = Px.Paper
    )
}

@Composable
private fun IvBar(label: String, value: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PixelText(label, Modifier.width(86.dp), size = 7.sp, color = Px.Slate)
        SegmentBar(value / 15f, Modifier.weight(1f), color = if (value == 15) Px.Red else Px.Orange, segments = 15, height = 10.dp)
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { PixelText("NICKNAME", size = 12.sp) },
        text = {
            BasicTextField(text, { text = it.take(14) }, singleLine = true, textStyle = body(20.sp),
                cursorBrush = SolidColor(Px.Ink),
                modifier = Modifier.fillMaxWidth().background(Px.White).padding(12.dp).semantics { contentDescription = "Nickname" })
        },
        confirmButton = { TextButton({ onSave(text) }) { PixelText("SAVE", size = 9.sp, color = Px.Blue) } },
        dismissButton = { TextButton(onDismiss) { PixelText("CANCEL", size = 9.sp) } },
        containerColor = Px.Paper
    )
}

fun darkFor(e: Element) = when (e) {
    Element.FIRE -> Color(0xFF7D3A3A); Element.WATER -> Px.Navy; Element.NATURE -> Px.Teal; Element.ELECTRIC -> Color(0xFF6B5A2A)
    Element.EARTH -> Color(0xFF6B4A2A); Element.FROST -> Px.Slate; Element.SKY -> Px.Blue; Element.SHADOW -> Px.Plum
}


@Composable
fun DexScreen(vm: GameViewModel, s: GameSnapshot) {
    PlayMusic(Music.MENU)
    var selected by remember { mutableStateOf<Species?>(null) }
    MenuPage("BeastDex ${s.caughtSpecies}/${Dex.all.size}", vm::back, background = Px.Red) {
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f), contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Dex.all, key = { it.id }) { sp ->
                val entry = s.dex[sp.id]
                val caught = (entry?.caught ?: 0) > 0
                Column(
                    Modifier.pixelPanel(fill = if (caught) Px.Paper else Px.PaperShade)
                        .clickable(enabled = entry != null) { selected = sp }.padding(4.dp)
                        .semantics { contentDescription = if (entry != null) sp.name else "Unknown beast ${sp.dex}" },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PixelText("%03d".format(sp.dex), size = 6.sp, color = Px.Slate)
                    BeastSprite(sp.id, Modifier.fillMaxWidth().aspectRatio(1f), silhouette = !caught,
                        alpha = if (entry == null) .25f else 1f)
                }
            }
        }
        selected?.let { sp ->
            val caught = (s.dex[sp.id]?.caught ?: 0) > 0
            Column(Modifier.fillMaxWidth().padding(12.dp).pixelPanel().clickable { selected = null }.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BeastSprite(sp.id, Modifier.size(72.dp), silhouette = !caught)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PixelText("No.%03d %s".format(sp.dex, sp.name.uppercase()), size = 10.sp)
                        Row { ElementChip(sp.element); Spacer(Modifier.width(6.dp)); Badge(sp.rarity.label.uppercase(), sp.rarity.color) }
                    }
                }
                BodyText(if (caught) sp.description else "Seen but not caught yet.", size = 15.sp, color = Px.Slate)
                if (caught) PixelText("CAUGHT ×${s.dex[sp.id]?.caught}", size = 8.sp, color = Px.Green)
            }
        }
    }
}
