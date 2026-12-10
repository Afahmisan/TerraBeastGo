package id.lumentrail.game.ui.menus

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.data.SaveCard
import id.lumentrail.game.data.SaveSlot
import id.lumentrail.game.data.SaveSlots
import id.lumentrail.game.domain.Dex
import id.lumentrail.game.platform.LocalAudio
import id.lumentrail.game.platform.Music
import id.lumentrail.game.platform.PlayMusic
import id.lumentrail.game.platform.Sfx
import id.lumentrail.game.ui.GameViewModel
import id.lumentrail.game.ui.kit.BodyText
import id.lumentrail.game.ui.kit.MenuPage
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.StatLine
import id.lumentrail.game.ui.kit.pixelPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Create, read, rename and delete save games. Switching saves restarts the activity on the chosen file. */
@Composable
fun SaveGamesScreen(vm: GameViewModel, s: GameSnapshot) {
    PlayMusic(Music.MENU)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var cards by remember { mutableStateOf<List<SaveCard>?>(null) }
    var dialog by remember { mutableStateOf<SaveDialog?>(null) }

    LaunchedEffect(reload) {
        val active = SaveSlots.active(context)
        cards = SaveSlots.all(context).map { SaveCard(it, it.id == active, SaveSlots.summary(context, it.id)) }
    }

    fun restart() = context.findActivity()?.recreate()

    MenuPage("Save Games", vm::back, background = Px.Teal) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BodyText("Each save keeps its own trainer, beasts and items. Pick one to play it.", color = Px.White)
            cards?.forEach { card ->
                Column(Modifier.fillMaxWidth().pixelPanel(fill = if (card.active) Px.Yellow else Px.Paper).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelText(card.slot.name.uppercase(), Modifier.weight(1f), size = 11.sp, maxLines = 1)
                        if (card.active) PixelText("PLAYING", size = 7.sp, color = Px.Green)
                    }
                    val summary = card.summary
                    if (summary == null) BodyText("Empty save. Create a trainer to start.", size = 14.sp, color = Px.Slate)
                    else {
                        StatLine("TRAINER", "${summary.trainer} · LV ${summary.level}")
                        StatLine("BEASTS", "${summary.beasts}")
                        StatLine("BEASTDEX", "${summary.species} / ${Dex.all.size}")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!card.active) PixelButton("LOAD", {
                            SaveSlots.setActive(context, card.slot.id)
                            restart()
                        }, Modifier.weight(1f), color = Px.Sky, textSize = 8.sp)
                        PixelButton("RENAME", { dialog = SaveDialog.Rename(card.slot) }, Modifier.weight(1f), color = Px.Paper, textSize = 8.sp)
                        PixelButton("DELETE", { dialog = SaveDialog.Delete(card.slot, card.active) }, Modifier.weight(1f),
                            color = Px.Red, textColor = Px.White, textSize = 8.sp)
                    }
                }
            }
            PixelButton("NEW SAVE", { dialog = SaveDialog.New }, Modifier.fillMaxWidth(), color = Px.Lime, textSize = 9.sp)
        }
    }

    when (val d = dialog) {
        null -> Unit
        SaveDialog.New -> NameDialog("NEW SAVE", "Save ${cards?.size?.plus(1) ?: 1}", "CREATE", Sfx.COIN,
            onDismiss = { dialog = null }) { name ->
            dialog = null
            SaveSlots.create(context, name)
            restart()
        }
        is SaveDialog.Rename -> NameDialog("RENAME SAVE", d.slot.name, "SAVE", Sfx.SELECT,
            onDismiss = { dialog = null }) { name ->
            dialog = null
            scope.launch { withContext(Dispatchers.IO) { SaveSlots.rename(context, d.slot.id, name) }; reload++ }
        }
        is SaveDialog.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { PixelText("DELETE ${d.slot.name.uppercase()}?", size = 11.sp, color = Px.Red) },
            text = { BodyText(if (d.active) "This is the save you're playing. Its trainer, beasts and items are gone for good."
                else "Its trainer, beasts and items are gone for good. It can't be undone.") },
            confirmButton = { TextButton({
                dialog = null
                scope.launch {
                    withContext(Dispatchers.IO) { SaveSlots.delete(context, d.slot.id) }
                    if (d.active) restart() else reload++
                }
            }) { PixelText("DELETE", size = 9.sp, color = Px.Red) } },
            dismissButton = { TextButton({ dialog = null }) { PixelText("KEEP", size = 9.sp) } },
            containerColor = Px.Paper
        )
    }
}

private sealed interface SaveDialog {
    data object New : SaveDialog
    data class Rename(val slot: SaveSlot) : SaveDialog
    data class Delete(val slot: SaveSlot, val active: Boolean) : SaveDialog
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, sound: Sfx, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val audio = LocalAudio.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { PixelText(title, size = 11.sp) },
        text = {
            Box(Modifier.fillMaxWidth().pixelPanel(fill = Px.White).padding(12.dp)) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(SaveSlots.MAX_NAME) },
                    singleLine = true,
                    textStyle = TextStyle(color = Px.Ink, fontSize = 16.sp),
                    cursorBrush = SolidColor(Px.Ink),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton({
                val name = text.trim()
                if (name.isEmpty()) return@TextButton
                audio.sfx(sound)
                onConfirm(name)
            }) { PixelText(confirm, size = 9.sp) }
        },
        dismissButton = { TextButton(onDismiss) { PixelText("CANCEL", size = 9.sp) } },
        containerColor = Px.Paper
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
