package id.lumentrail.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.lumentrail.game.platform.LocalAudio
import id.lumentrail.game.platform.Sfx
import id.lumentrail.game.platform.rememberGameAudio
import id.lumentrail.game.ui.battle.BattleHubScreen
import id.lumentrail.game.ui.battle.BattleScreen
import id.lumentrail.game.ui.battle.LobbyScreen
import id.lumentrail.game.ui.catching.CatchScreen
import id.lumentrail.game.ui.collection.BeastsScreen
import id.lumentrail.game.ui.collection.DetailScreen
import id.lumentrail.game.ui.collection.DexScreen
import id.lumentrail.game.ui.kit.BodyText
import id.lumentrail.game.ui.kit.PixelButton
import id.lumentrail.game.ui.kit.PixelText
import id.lumentrail.game.ui.kit.Px
import id.lumentrail.game.ui.kit.RetroTheme
import id.lumentrail.game.ui.kit.RewardList
import id.lumentrail.game.ui.kit.pixelPanel
import id.lumentrail.game.ui.map.MapScreen
import id.lumentrail.game.ui.menus.SaveGamesScreen
import id.lumentrail.game.ui.menus.BagScreen
import id.lumentrail.game.ui.menus.ProfileScreen
import id.lumentrail.game.ui.menus.QuestsScreen
import id.lumentrail.game.ui.menus.SettingsScreen
import id.lumentrail.game.ui.moments.CaughtScreen
import id.lumentrail.game.ui.moments.EvolveScreen
import id.lumentrail.game.ui.moments.HatchScreen
import id.lumentrail.game.ui.moments.SpinScreen
import id.lumentrail.game.ui.onboarding.OnboardingScreen
import id.lumentrail.game.ui.onboarding.TitleScreen

@Composable
fun GameApp(vm: GameViewModel = viewModel()) {
    val snapshot by vm.state.collectAsStateWithLifecycle()
    val settings = snapshot?.settings
    val audio = rememberGameAudio(settings?.music ?: true, settings?.sound ?: true, settings?.vibration ?: true)

    RetroTheme {
        CompositionLocalProvider(LocalAudio provides audio) {
            Box(Modifier.fillMaxSize().background(Px.Ink)) {
                val screen = vm.screen
                // Encounters, battles and celebrations must be finished through their own buttons.
                val locked = screen is Screen.Battle || screen is Screen.Evolve || screen is Screen.Hatch
                BackHandler(enabled = vm.stack.size > 1 && !locked) { audio.sfx(Sfx.BACK); vm.back() }

                AnimatedContent(screen, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                    contentKey = { it::class to (it as? Screen.Detail)?.id }, label = "screen") { current ->
                    val s = snapshot
                    if (s == null || (s.player == null && current !is Screen.Title && current !is Screen.Onboarding)) {
                        Box(Modifier.fillMaxSize().background(Px.Ink))
                        return@AnimatedContent
                    }
                    when (current) {
                        Screen.Title -> TitleScreen(vm, s)
                        Screen.Onboarding -> OnboardingScreen(vm)
                        Screen.Map -> MapScreen(vm, s)
                        is Screen.Catch -> CatchScreen(vm, s, current.encounter)
                        is Screen.Caught -> CaughtScreen(vm, current.reward)
                        Screen.Beasts -> BeastsScreen(vm, s)
                        is Screen.Detail -> DetailScreen(vm, s, current.id)
                        is Screen.Evolve -> EvolveScreen(vm, current.fromSpecies, current.reward)
                        is Screen.Hatch -> HatchScreen(vm, current.eggKm, current.reward)
                        Screen.Dex -> DexScreen(vm, s)
                        Screen.Bag -> BagScreen(vm, s)
                        Screen.Quests -> QuestsScreen(vm, s)
                        Screen.Profile -> ProfileScreen(vm, s)
                        Screen.Settings -> SettingsScreen(vm, s)
                        Screen.Saves -> SaveGamesScreen(vm, s)
                        is Screen.Spin -> SpinScreen(vm, s, current.shrine)
                        Screen.BattleHub -> BattleHubScreen(vm, s)
                        is Screen.Lobby -> LobbyScreen(vm, s, current.challenge)
                        is Screen.Battle -> BattleScreen(vm, s, current.challenge, current.team)
                    }
                }

                Toast(vm.toast, Modifier.align(Alignment.TopCenter))
                vm.levelUp?.let { reward ->
                    LaunchedEffect(reward) { audio.sfx(Sfx.LEVEL_UP); audio.buzz(120) }
                    LevelUpOverlay(reward.levelUp ?: 0, { vm.dismissLevelUp() }) { RewardList(reward.copy(xp = 0, dust = 0, candy = 0, items = emptyMap(), eggKm = null)) }
                }
            }
        }
    }
}

@Composable
private fun Toast(message: String?, modifier: Modifier) {
    AnimatedVisibility(message != null, modifier.statusBarsPadding().padding(top = 70.dp, start = 24.dp, end = 24.dp),
        enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
        Box(Modifier.pixelPanel().padding(horizontal = 16.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            BodyText(message.orEmpty(), size = 16.sp, align = TextAlign.Center)
        }
    }
}

@Composable
private fun LevelUpOverlay(level: Int, onDismiss: () -> Unit, rewards: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC1A1C2C)).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(28.dp).pixelPanel(fill = Px.Yellow).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PixelText("LEVEL UP!", size = 20.sp)
            PixelText("TRAINER LV $level", size = 12.sp, color = Px.Plum)
            Box(Modifier.fillMaxWidth().pixelPanel().padding(14.dp)) { rewards() }
            PixelButton("OK!", onDismiss, Modifier.fillMaxWidth(), color = Px.Paper)
        }
    }
}
