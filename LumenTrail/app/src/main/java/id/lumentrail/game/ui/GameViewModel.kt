package id.lumentrail.game.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.lumentrail.game.data.GameRepository
import id.lumentrail.game.data.GameSnapshot
import id.lumentrail.game.data.MonsterEntity
import id.lumentrail.game.data.Reward
import id.lumentrail.game.data.SettingsEntity
import id.lumentrail.game.domain.Arena
import id.lumentrail.game.domain.Dex
import id.lumentrail.game.domain.Geo
import id.lumentrail.game.domain.Challenge
import id.lumentrail.game.domain.Rival
import id.lumentrail.game.domain.Item
import id.lumentrail.game.domain.Odometer
import id.lumentrail.game.domain.Phase
import id.lumentrail.game.domain.Rules
import id.lumentrail.game.domain.Shrine
import id.lumentrail.game.domain.Stats
import id.lumentrail.game.domain.ThrowQuality
import id.lumentrail.game.domain.WildSpawn
import id.lumentrail.game.domain.World
import id.lumentrail.game.domain.WorldSnapshot
import id.lumentrail.game.platform.Fix
import id.lumentrail.game.platform.LocationTracker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** A wild beast being caught: from the map, an arena bonus round, or nowhere (tests). */
data class Encounter(
    val worldId: String?, val stats: Stats, val shiny: Boolean, val until: Long,
    val throwsLimit: Int? = null, val label: String? = null
)

sealed interface Screen {
    data object Title : Screen
    data object Onboarding : Screen
    data object Map : Screen
    data class Catch(val encounter: Encounter) : Screen
    data class Caught(val reward: Reward) : Screen
    data object Beasts : Screen
    data class Detail(val id: String) : Screen
    data class Evolve(val fromSpecies: String, val reward: Reward) : Screen
    data class Hatch(val eggKm: Int, val reward: Reward) : Screen
    data object Dex : Screen
    data object Bag : Screen
    data object Quests : Screen
    data object Profile : Screen
    data object Settings : Screen
    data object Saves : Screen
    data class Spin(val shrine: Shrine) : Screen
    data object BattleHub : Screen
    data class Lobby(val challenge: Challenge) : Screen
    data class Battle(val challenge: Challenge, val team: List<String>) : Screen
}

data class CatchResult(val hit: Boolean, val wobbles: Int, val caught: Boolean, val fled: Boolean, val reward: Reward?)

class GameViewModel @JvmOverloads constructor(
    app: Application,
    val repository: GameRepository = GameRepository(app),
    private val random: Random = Random.Default
) : AndroidViewModel(app) {

    val state: StateFlow<GameSnapshot?> = repository.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val snapshot get() = state.value

    // ---- Navigation -----------------------------------------------------------------------------
    val stack = mutableStateListOf<Screen>(Screen.Title)
    val screen: Screen get() = stack.last()

    fun go(screen: Screen) { stack.add(screen) }
    fun replace(screen: Screen) { stack[stack.lastIndex] = screen }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1 && stack.last() != Screen.Map) stack.removeAt(stack.lastIndex) }

    // ---- Feedback -------------------------------------------------------------------------------
    var toast by mutableStateOf<String?>(null); private set
    private var toastId = 0
    var levelUp by mutableStateOf<Reward?>(null); private set
    var busy by mutableStateOf(false); private set

    fun say(message: String) {
        toast = message
        val id = ++toastId
        viewModelScope.launch { delay(2_600); if (toastId == id) toast = null }
    }

    fun dismissLevelUp() { levelUp = null }

    private fun celebrate(reward: Reward) { if (reward.levelUp != null) levelUp = reward }

    /** Runs a game action once at a time; failures become a friendly message. */
    private fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { block() } catch (e: Exception) { say(e.message ?: "Something went wrong") } finally { busy = false }
        }
    }

    // ---- Clock & world --------------------------------------------------------------------------
    var now by mutableLongStateOf(System.currentTimeMillis()); private set
    val phase get() = Phase.at(now)
    var world by mutableStateOf(WorldSnapshot(emptyList(), emptyList(), emptyList())); private set
    private var worldKey: List<Long>? = null

    // ---- Position -------------------------------------------------------------------------------
    val tracker = LocationTracker(app)
    var position by mutableStateOf<Geo?>(null); private set
    var accuracy by mutableStateOf<Float?>(null); private set
    /** Compass heading of the last movement, for the trainer sprite. */
    var heading by mutableStateOf(180.0); private set
    var lastMoveAt by mutableLongStateOf(0L); private set
    // GPS walking rejects vehicle speeds; the indoor joystick runs faster and gets its own limit.
    private val gpsOdometer = Odometer()
    private val virtualOdometer = Odometer(maxSpeed = VIRTUAL_SPEED + 2)
    private val odometer get() = if (virtual) virtualOdometer else gpsOdometer
    private var pendingMeters = 0.0
    private var virtualSavedAt = 0L

    val virtual get() = snapshot?.settings?.virtualWalk ?: false

    init {
        viewModelScope.launch { runCatching { repository.startSession(System.currentTimeMillis()) } }
        viewModelScope.launch {
            while (true) {
                now = System.currentTimeMillis()
                position?.let(::refreshWorld)
                delay(5_000)
            }
        }
    }

    private fun refreshWorld(center: Geo) {
        val key = listOf(floor(center.lat / World.CELL).toLong(), floor(center.lon / World.CELL).toLong(),
            now / World.SPAWN_WINDOW_MS, now / World.ARENA_WINDOW_MS, if (virtual) 1L else 0L)
        if (key == worldKey) return
        worldKey = key
        // Real walking is slow, so a real GPS fix gets the dense neighbourhood of nest spawns.
        world = World.snapshot(center, now, dense = !virtual)
    }

    private fun moveTo(geo: Geo, accuracyMeters: Float, timeMs: Long, walkingHeading: Double? = null) {
        val previous = position
        if (walkingHeading != null) {
            heading = walkingHeading
            lastMoveAt = timeMs
        } else if (previous != null && previous.distanceTo(geo) > .5) {
            heading = previous.bearingTo(geo)
            lastMoveAt = timeMs
        }
        position = geo
        accuracy = accuracyMeters
        refreshWorld(geo)
        pendingMeters += odometer.accept(geo, accuracyMeters, timeMs)
        if (pendingMeters >= 25) {
            val meters = pendingMeters
            pendingMeters = 0.0
            viewModelScope.launch {
                val before = snapshot?.eggs.orEmpty().count { it.ready }
                val candy = runCatching { repository.walk(meters) }.getOrDefault(0)
                if (candy > 0) say("Your buddy found $candy candy!")
                val after = snapshot?.eggs.orEmpty().count { it.ready }
                if (after > before) say("An egg is ready to hatch!")
            }
        }
    }

    fun onFix(fix: Fix) { if (!virtual) moveTo(fix.geo, fix.accuracy, System.currentTimeMillis()) }

    /** In virtual-walk mode the trainer resumes from the last saved spot. */
    fun enterMap() {
        val s = snapshot ?: return
        if (s.settings.virtualWalk && position == null) {
            odometer.reset()
            moveTo(Geo(s.settings.virtualLat, s.settings.virtualLon), 5f, System.currentTimeMillis())
        }
    }

    /** Joystick walking for indoor play: [dx], [dy] in −1..1 screen space, rotated by the map bearing. */
    fun walkVirtually(dx: Float, dy: Float, mapBearing: Double, seconds: Float) {
        val current = position ?: return
        if (!virtual || hypot(dx, dy) < .1f) return
        val speed = VIRTUAL_SPEED * seconds
        val angle = Math.toRadians(mapBearing) + atan2(dx.toDouble(), -dy.toDouble())
        val magnitude = hypot(dx, dy).coerceAtMost(1f) * speed
        val now = System.currentTimeMillis()
        val bearing = (Math.toDegrees(angle) % 360 + 360) % 360
        moveTo(current.offset(cos(angle) * magnitude, sin(angle) * magnitude), 5f, now, walkingHeading = bearing)
        if (now - virtualSavedAt > 8_000) persistVirtualPosition()
    }

    fun persistVirtualPosition() {
        val s = snapshot ?: return
        val p = position ?: return
        if (!s.settings.virtualWalk) return
        virtualSavedAt = System.currentTimeMillis()
        viewModelScope.launch { repository.saveSettings(s.settings.copy(virtualLat = p.lat, virtualLon = p.lon)) }
    }

    fun visibleSpawns(): List<WildSpawn> {
        val s = snapshot ?: return emptyList()
        return world.spawns.filter { it.expiresAt > now && !s.onCooldown(it.id, now) }
    }

    fun distanceTo(geo: Geo) = position?.distanceTo(geo) ?: Double.MAX_VALUE

    // ---- Settings -------------------------------------------------------------------------------
    fun updateSettings(change: (SettingsEntity) -> SettingsEntity) {
        val s = snapshot ?: return
        val next = change(s.settings)
        if (next.virtualWalk != s.settings.virtualWalk) {
            odometer.reset()
            if (next.virtualWalk) {
                // Start the virtual walk where the trainer is standing.
                position?.let { p -> viewModelScope.launch { repository.saveSettings(next.copy(virtualLat = p.lat, virtualLon = p.lon)) }; return }
            } else position = null
        }
        viewModelScope.launch { repository.saveSettings(next) }
    }

    // ---- Onboarding -----------------------------------------------------------------------------
    fun createTrainer(name: String, avatar: String, starter: String, virtualWalk: Boolean) = act {
        repository.createProfile(name, avatar, starter)
        repository.saveSettings(SettingsEntity(virtualWalk = virtualWalk))
        stack.clear(); stack.add(Screen.Map)
    }

    fun start() {
        val s = snapshot ?: return
        stack.clear()
        stack.add(if (s.player == null) Screen.Onboarding else Screen.Map)
    }

    // ---- Catching -------------------------------------------------------------------------------
    fun tapSpawn(spawn: WildSpawn) {
        val s = snapshot ?: return
        if (position == null) { say("Waiting for your location…"); return }
        val distance = distanceTo(spawn.geo)
        if (distance > Rules.CATCH_RANGE_M) { say("Too far away! Walk ${(distance - Rules.CATCH_RANGE_M).toInt() + 1} m closer."); return }
        viewModelScope.launch { repository.markSeen(spawn.speciesId) }
        go(Screen.Catch(Encounter(spawn.id, spawn.stats(s.level), spawn.shiny, spawn.expiresAt)))
    }

    suspend fun useBerry(item: Item): Boolean {
        val ok = repository.useItem(item)
        if (!ok) say("No ${item.label}s left")
        return ok
    }

    /** Spends an orb and resolves the throw. The UI animates the returned wobbles afterwards. */
    suspend fun throwOrb(encounter: Encounter, orb: Item, hit: Boolean, quality: ThrowQuality,
                         berry: Boolean, golden: Boolean, free: Boolean = false, curve: Boolean = false): CatchResult? {
        if (!free && !repository.useItem(orb)) { say("You're out of ${orb.label}s!"); return null }
        if (!hit) return CatchResult(false, 0, false, false, null)
        repository.recordThrow(quality)
        val chance = Rules.catchChance(encounter.stats, orb, berry, quality, curve)
        val (wobbles, caught) = Rules.rollCapture(chance, random)
        if (caught) {
            val reward = repository.recordCatch(encounter.stats, encounter.shiny, quality, golden, encounter.worldId, encounter.until)
            celebrate(reward)
            return CatchResult(true, wobbles, true, false, reward)
        }
        val fled = encounter.throwsLimit == null && random.nextDouble() < encounter.stats.species.rarity.fleeRate
        if (fled) encounter.worldId?.let { repository.resolve(it, encounter.until) }
        return CatchResult(true, wobbles, false, fled, null)
    }

    fun catchChance(encounter: Encounter, orb: Item, berry: Boolean) = Rules.catchChance(encounter.stats, orb, berry, ThrowQuality.NORMAL)

    fun escape(encounter: Encounter, fled: Boolean) {
        if (fled || encounter.throwsLimit != null) encounter.worldId?.let { id ->
            viewModelScope.launch { repository.resolve(id, encounter.until) }
        }
        back()
    }

    // ---- Shrines, arenas, eggs -----------------------------------------------------------------
    fun tapShrine(shrine: Shrine) {
        val distance = distanceTo(shrine.geo)
        if (distance > Rules.SHRINE_RANGE_M) { say("Walk ${(distance - Rules.SHRINE_RANGE_M).toInt() + 1} m closer to spin this shrine."); return }
        go(Screen.Spin(shrine))
    }

    suspend fun spin(shrine: Shrine): Reward? = try {
        repository.spin(shrine.id, System.currentTimeMillis()).also(::celebrate)
    } catch (e: Exception) { say(e.message ?: "Shrine unavailable"); null }

    fun tapArena(arena: Arena) {
        val distance = distanceTo(arena.geo)
        if (distance > Rules.SHRINE_RANGE_M) { say("Walk ${(distance - Rules.SHRINE_RANGE_M).toInt() + 1} m closer to challenge this arena."); return }
        if (snapshot?.onCooldown(arena.id, now) == true) { say("You already cleared this arena. A new boss arrives soon!"); return }
        go(Screen.Lobby(Challenge.raid(arena, snapshot?.level ?: 1)))
    }

    fun tapRival(rival: Rival) {
        val distance = distanceTo(rival.geo)
        if (distance > Rules.SHRINE_RANGE_M) { say("Walk ${(distance - Rules.SHRINE_RANGE_M).toInt() + 1} m closer to challenge ${rival.trainer.title}."); return }
        if (snapshot?.onCooldown(rival.id, now) == true) { say("${rival.trainer.title} is resting after your last battle."); return }
        go(Screen.Lobby(Challenge.rival(rival, snapshot?.level ?: 1)))
    }

    fun startTraining() = go(Screen.Lobby(Challenge.training(snapshot?.level ?: 1, random)))

    fun visibleRivals(): List<Rival> {
        val s = snapshot ?: return emptyList()
        return world.rivals.filter { it.endsAt > now && !s.onCooldown(it.id, now) }
    }

    /** Strongest beasts first, weighted by how well their element hits the lead foe. */
    fun defaultTeam(challenge: Challenge): List<String> {
        val lead = challenge.foes.first().species.element
        return snapshot?.monsters.orEmpty()
            .sortedByDescending { it.stats.cp * it.species.element.against(lead) }
            .take(3).map { it.id }
    }

    fun winBattle(challenge: Challenge, onDone: (Reward) -> Unit) = act {
        val reward = repository.recordBattleWin(challenge, System.currentTimeMillis())
        celebrate(reward)
        onDone(reward)
    }

    /** After an arena win the boss can be caught, with a limited number of throws. */
    fun startBonusCatch(challenge: Challenge) {
        val (a, d, h) = Rules.randomIvs(random, 10)
        val stats = Stats(challenge.foes.first().speciesId, 20, a, d, h)
        replace(Screen.Catch(Encounter("${challenge.id}:bonus", stats, random.nextDouble() < Rules.SHINY_CHANCE * 2,
            challenge.until, throwsLimit = 4 + challenge.tier * 2, label = "BONUS CATCH")))
    }

    fun hatch(eggId: String, km: Int) = act {
        val reward = repository.hatch(eggId)
        celebrate(reward)
        go(Screen.Hatch(km, reward))
    }

    // ---- Collection -----------------------------------------------------------------------------
    fun powerUp(monster: MonsterEntity, onDone: () -> Unit) = act { repository.powerUp(monster.id); onDone() }

    fun evolve(monster: MonsterEntity) = act {
        val reward = repository.evolve(monster.id)
        celebrate(reward)
        replace(Screen.Evolve(monster.speciesId, reward))
    }

    fun transfer(monster: MonsterEntity) = act {
        repository.transfer(monster.id)
        say("${monster.displayName} was released. +1 ${Dex[Dex.family(monster.speciesId)].name} candy")
        back()
    }

    fun rename(monster: MonsterEntity, name: String) = act { repository.rename(monster.id, name) }
    fun toggleFavorite(monster: MonsterEntity) = act { repository.toggleFavorite(monster.id) }
    fun setBuddy(monster: MonsterEntity) = act { repository.setBuddy(monster.id); say("${monster.displayName} is now your buddy!") }

    fun claimQuest(id: String) = act {
        val reward = repository.claimQuest(id)
        celebrate(reward)
        say("Research complete! +${reward.xp} XP")
    }

    fun changeAvatar(avatar: String) = act { repository.updateAvatar(avatar) }

    fun reset() = act {
        repository.reset()
        position = null
        worldKey = null
        stack.clear(); stack.add(Screen.Onboarding)
    }

    override fun onCleared() { tracker.stop() }
}

/** Indoor joystick running speed in m/s: brisk enough to reach beasts a few streets away quickly. */
private const val VIRTUAL_SPEED = 18.0
