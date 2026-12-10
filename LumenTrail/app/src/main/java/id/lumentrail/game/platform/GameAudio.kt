package id.lumentrail.game.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.lumentrail.game.R
import kotlin.math.abs

/**
 * A mood with a playlist: the original track plus every `bgm_<playlist>_<n>` file in res/raw.
 * Tracks play one after another in shuffled order, so long sessions don't hear the same loop.
 */
enum class Music(@RawRes val base: Int, val playlist: String) {
    TITLE(R.raw.music_title, "title"), MAP_DAY(R.raw.music_map_day, "day"), MAP_DUSK(R.raw.music_map_dusk, "dusk"),
    MAP_NIGHT(R.raw.music_map_night, "night"), ENCOUNTER(R.raw.music_encounter, "wild"), RARE(R.raw.music_rare, "rare"),
    BATTLE(R.raw.music_battle, "battle"), BOSS(R.raw.music_rare, "boss"), MENU(R.raw.music_menu, "menu"),
    VICTORY(R.raw.music_victory, "victory")
}

enum class Sfx(@RawRes val res: Int) {
    TAP(R.raw.sfx_tap), SELECT(R.raw.sfx_select), BACK(R.raw.sfx_back), THROW(R.raw.sfx_throw),
    HIT_ORB(R.raw.sfx_hit_orb), WOBBLE(R.raw.sfx_wobble), CAUGHT(R.raw.sfx_caught), BREAKOUT(R.raw.sfx_breakout),
    FLEE(R.raw.sfx_flee), COIN(R.raw.sfx_coin), SPIN(R.raw.sfx_spin), LEVEL_UP(R.raw.sfx_levelup),
    EVOLVE(R.raw.sfx_evolve), HIT(R.raw.sfx_hit), SUPER(R.raw.sfx_super), SPECIAL(R.raw.sfx_special),
    GUARD(R.raw.sfx_guard), FAINT(R.raw.sfx_faint), ERROR(R.raw.sfx_error), APPEAR(R.raw.sfx_appear),
    VICTORY(R.raw.sfx_victory), DEFEAT(R.raw.sfx_defeat), BERRY(R.raw.sfx_berry), CRY_A(R.raw.sfx_cry_a),
    CRY_B(R.raw.sfx_cry_b), CRY_C(R.raw.sfx_cry_c), STEP(R.raw.sfx_step), NICE(R.raw.sfx_nice),
    POWER_UP(R.raw.sfx_powerup), WIPE(R.raw.sfx_wipe)
}

/** Looping chiptune music with crossfades, pooled sound effects and haptics. Main thread only. */
class GameAudio(context: Context) {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val pool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val sounds = Sfx.entries.associateWith { pool.load(app, it.res, 1) }
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31)
        app.getSystemService(VibratorManager::class.java)?.defaultVibrator
    else @Suppress("DEPRECATION") app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    private class Channel(val player: MediaPlayer, val track: Music) { var volume = 0f }
    private val playlists = HashMap<Music, List<Int>>()
    private val lastPlayed = HashMap<Music, Int>()

    @android.annotation.SuppressLint("DiscouragedApi") // playlists are discovered by file name
    private fun tracks(mood: Music): List<Int> = playlists.getOrPut(mood) {
        val extra = generateSequence(1) { it + 1 }
            .map { app.resources.getIdentifier("bgm_${mood.playlist}_$it", "raw", app.packageName) }
            .takeWhile { it != 0 }.toList()
        // BOSS has no original track of its own; it borrows RARE's only if its playlist is empty.
        if (mood == Music.BOSS && extra.isNotEmpty()) extra else listOf(mood.base) + extra
    }

    private fun pick(mood: Music): Int {
        val all = tracks(mood)
        val choice = all.filter { it != lastPlayed[mood] || all.size == 1 }.random()
        lastPlayed[mood] = choice
        return choice
    }
    private var channel: Channel? = null
    private var wanted: Music? = null
    private var foreground = true

    var musicOn = true
        set(value) { if (field == value) return; field = value; if (value) wanted?.let(::start) else fadeOut() }
    var soundOn = true
    var vibrationOn = true

    fun music(track: Music) {
        wanted = track
        if (channel?.track == track) return
        if (musicOn && foreground) start(track)
    }

    private fun start(track: Music) {
        fadeOut()
        val player = runCatching { MediaPlayer.create(app, pick(track)) }.getOrNull() ?: return
        val next = Channel(player, track)
        val single = tracks(track).size == 1
        player.isLooping = single
        if (!single) player.setOnCompletionListener {
            // Move on to another song of the same mood when this one ends.
            if (channel === next && musicOn && foreground) start(track)
        }
        player.setVolume(0f, 0f)
        player.start()
        channel = next
        ramp(next, MUSIC_VOLUME, release = false)
    }

    private fun fadeOut() {
        val old = channel ?: return
        channel = null
        ramp(old, 0f, release = true)
    }

    private fun ramp(target: Channel, to: Float, release: Boolean) {
        val from = target.volume
        val steps = 12
        for (i in 1..steps) handler.postDelayed({
            if (!release && channel !== target) return@postDelayed
            target.volume = from + (to - from) * i / steps
            runCatching { target.player.setVolume(target.volume, target.volume) }
            if (release && i == steps) runCatching { target.player.release() }
        }, i * 30L)
    }

    fun sfx(effect: Sfx, rate: Float = 1f, volume: Float = .9f) {
        if (!soundOn) return
        val id = sounds[effect] ?: return
        pool.play(id, volume, volume, 1, 0, rate.coerceIn(.5f, 2f))
    }

    /** Each species gets its own cry by pitching one of three base cries. */
    fun cry(speciesId: String) {
        val h = abs(speciesId.hashCode())
        sfx(listOf(Sfx.CRY_A, Sfx.CRY_B, Sfx.CRY_C)[h % 3], .75f + (h / 3 % 70) / 100f, .65f)
    }

    /**
     * A one-shot rumble. Very short pulses at the default amplitude are not felt on many phones, so
     * every pulse lasts at least [MIN_BUZZ_MS] and runs at full strength.
     */
    fun buzz(ms: Long = 30) = vibrate(longArrayOf(0, ms.coerceAtLeast(MIN_BUZZ_MS)), intArrayOf(0, 255))

    /** Rumble for taking a hit in battle: a strong double thump for charged attacks, a firm pulse otherwise. */
    fun hurt(heavy: Boolean, dodged: Boolean = false) = when {
        dodged -> vibrate(longArrayOf(0, MIN_BUZZ_MS), intArrayOf(0, 140))
        heavy -> vibrate(longArrayOf(0, 140, 70, 160), intArrayOf(0, 255, 0, 255))
        else -> vibrate(longArrayOf(0, 90), intArrayOf(0, 255))
    }

    /**
     * Game haptics are tagged as media/game usage. Untagged vibrations follow the "touch feedback"
     * setting on many devices (Android 13+, Samsung, Xiaomi) and are often silently dropped.
     */
    private fun vibrate(timings: LongArray, amplitudes: IntArray) {
        if (!vibrationOn) return
        val v = vibrator?.takeIf { it.hasVibrator() } ?: return
        runCatching {
            when {
                Build.VERSION.SDK_INT >= 33 -> {
                    val effect = if (v.hasAmplitudeControl()) VibrationEffect.createWaveform(timings, amplitudes, -1)
                    else VibrationEffect.createWaveform(timings, -1)
                    v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
                }
                Build.VERSION.SDK_INT >= 26 -> {
                    val effect = if (v.hasAmplitudeControl()) VibrationEffect.createWaveform(timings, amplitudes, -1)
                    else VibrationEffect.createWaveform(timings, -1)
                    @Suppress("DEPRECATION") v.vibrate(effect, GAME_ATTRIBUTES)
                }
                else -> @Suppress("DEPRECATION") v.vibrate(timings, -1)
            }
        }
    }

    fun onForeground(visible: Boolean) {
        foreground = visible
        val current = channel
        if (!visible) current?.player?.let { runCatching { it.pause() } }
        else if (musicOn) {
            val track = wanted
            if (current != null && current.track == track) runCatching { current.player.start() }
            else if (track != null) start(track)
        }
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        channel?.let { runCatching { it.player.release() } }
        channel = null
        pool.release()
    }

    private companion object {
        const val MUSIC_VOLUME = .55f
        const val MIN_BUZZ_MS = 50L
        val GAME_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    }
}

val LocalAudio = staticCompositionLocalOf<GameAudio> { error("GameAudio not provided") }

@Composable
fun rememberGameAudio(music: Boolean, sound: Boolean, vibration: Boolean): GameAudio {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val audio = remember { GameAudio(context) }
    SideEffect { audio.musicOn = music; audio.soundOn = sound; audio.vibrationOn = vibration }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> audio.onForeground(true)
                Lifecycle.Event.ON_PAUSE -> audio.onForeground(false)
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) { onDispose { audio.release() } }
    return audio
}

/** Declares the soundtrack for the calling screen. */
@Composable
fun PlayMusic(track: Music) {
    val audio = LocalAudio.current
    LaunchedEffect(track) { audio.music(track) }
}
