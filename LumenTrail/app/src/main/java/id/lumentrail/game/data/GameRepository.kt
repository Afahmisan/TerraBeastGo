package id.lumentrail.game.data

import android.content.Context
import androidx.room.withTransaction
import id.lumentrail.game.domain.Challenge
import id.lumentrail.game.domain.Dex
import id.lumentrail.game.domain.Element
import id.lumentrail.game.domain.Item
import id.lumentrail.game.domain.QuestType
import id.lumentrail.game.domain.Rules
import id.lumentrail.game.domain.Stats
import id.lumentrail.game.domain.ThrowQuality
import id.lumentrail.game.domain.World
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

data class GameSnapshot(
    val player: PlayerEntity?,
    val monsters: List<MonsterEntity>,
    val items: Map<String, Int>,
    val candies: Map<String, Int>,
    val dex: Map<String, DexEntity>,
    val eggs: List<EggEntity>,
    val quests: List<QuestEntity>,
    val cooldowns: Map<String, Long>,
    val settings: SettingsEntity
) {
    val level get() = player?.let { Rules.levelForXp(it.xp) } ?: 1
    val buddy get() = player?.buddyId?.let { id -> monsters.firstOrNull { it.id == id } }
    val caughtSpecies get() = dex.values.count { it.caught > 0 }
    fun count(item: Item) = items[item.id] ?: 0
    fun candy(speciesId: String) = candies[Dex.family(speciesId)] ?: 0
    fun onCooldown(id: String, now: Long) = (cooldowns[id] ?: 0L) > now
}

/** Everything a game action hands back to the UI to celebrate. */
data class Reward(
    val xp: Int = 0,
    val dust: Int = 0,
    val candy: Int = 0,
    val items: Map<Item, Int> = emptyMap(),
    val levelUp: Int? = null,
    val levelItems: Map<Item, Int> = emptyMap(),
    val newSpecies: Boolean = false,
    val eggKm: Int? = null,
    val monster: MonsterEntity? = null
)

/** The database transaction is the authority for inventory, progression and reward idempotency. */
class GameRepository(private val db: GameDatabase, private val random: Random = Random.Default) {
    constructor(context: Context) : this(GameDatabase.get(context))

    private val dao = db.dao()

    private data class Core(val player: PlayerEntity?, val monsters: List<MonsterEntity>, val items: List<ItemEntity>,
                            val candies: List<CandyEntity>, val dex: List<DexEntity>)

    val state: Flow<GameSnapshot> = combine(
        combine(dao.observePlayer(), dao.observeMonsters(), dao.observeItems(), dao.observeCandies(), dao.observeDex(), ::Core),
        dao.observeEggs(), dao.observeQuests(), dao.observeCooldowns(), dao.observeSettings()
    ) { core, eggs, quests, cooldowns, settings ->
        GameSnapshot(core.player, core.monsters, core.items.associate { it.item to it.count },
            core.candies.associate { it.family to it.count }, core.dex.associateBy { it.speciesId },
            eggs, quests, cooldowns.associate { it.id to it.until }, settings ?: SettingsEntity())
    }

    private suspend fun <T> tx(block: suspend () -> T): T = db.withTransaction { block() }
    private suspend fun requirePlayer() = dao.player() ?: error("Create a trainer first")

    private suspend fun addItem(item: Item, amount: Int) {
        val current = dao.itemCount(item.id) ?: 0
        dao.upsert(ItemEntity(item.id, (current + amount).coerceAtLeast(0)))
    }

    private suspend fun addCandy(speciesId: String, amount: Int) {
        val family = Dex.family(speciesId)
        dao.upsert(CandyEntity(family, ((dao.candy(family) ?: 0) + amount).coerceAtLeast(0)))
    }

    private suspend fun progress(type: QuestType, amount: Int = 1, element: Element? = null) {
        if (amount <= 0) return
        dao.quests(World.today()).filter {
            it.type == type.name && !it.claimed && (it.element == null || it.element == element?.name)
        }.forEach { dao.upsert(it.copy(progress = (it.progress + amount).coerceAtMost(it.goal))) }
    }

    /** Applies XP, dust and items, then grants level-up rewards for every level crossed. */
    private suspend fun award(player: PlayerEntity, reward: Reward, change: (PlayerEntity) -> PlayerEntity = { it }): Reward {
        val before = Rules.levelForXp(player.xp)
        val after = Rules.levelForXp(player.xp + reward.xp)
        val levelItems = mutableMapOf<Item, Int>()
        for (level in before + 1..after) Rules.levelUpRewards(level).forEach { (item, n) -> levelItems.merge(item, n, Int::plus) }
        dao.upsert(change(player).copy(xp = player.xp + reward.xp, dust = player.dust + reward.dust))
        (reward.items.entries + levelItems.entries).forEach { (item, n) -> addItem(item, n) }
        return reward.copy(levelUp = after.takeIf { it > before }, levelItems = levelItems)
    }

    private suspend fun newMonster(stats: Stats, shiny: Boolean): Pair<MonsterEntity, Boolean> {
        val monster = MonsterEntity(UUID.randomUUID().toString(), stats.speciesId, level = stats.level,
            ivAtk = stats.ivAtk, ivDef = stats.ivDef, ivSta = stats.ivSta, shiny = shiny)
        dao.upsert(monster)
        val caught = dao.dex(stats.speciesId)?.caught ?: 0
        dao.upsert(DexEntity(stats.speciesId, caught + 1))
        return monster to (caught == 0)
    }

    suspend fun createProfile(name: String, avatar: String, starterId: String) = tx {
        check(dao.player() == null) { "A trainer already exists" }
        require(Dex.starters.any { it.id == starterId }) { "Choose one of the starters" }
        val (a, d, h) = Rules.randomIvs(random, 10)
        val (starter, _) = newMonster(Stats(starterId, 5, a, d, h), shiny = false)
        dao.upsert(PlayerEntity(name = name.trim().take(14).ifBlank { "Trainer" }, avatar = avatar, buddyId = starter.id))
        addCandy(starterId, 3)
        addItem(Item.ORB, 30)
        addItem(Item.BERRY, 5)
        if (dao.settings() == null) dao.upsert(SettingsEntity())
        ensureDailyQuests()
    }

    private suspend fun ensureDailyQuests() {
        val day = World.today()
        if (dao.quests(day).isNotEmpty()) return
        dao.deleteQuestsExcept(day)
        World.dailyQuests(day).forEach { plan ->
            dao.upsert(QuestEntity("$day:${plan.type}", day, plan.type.name, plan.element?.name, plan.goal,
                reward = plan.reward, rewardCount = plan.rewardCount))
        }
    }

    suspend fun startSession(now: Long) = tx {
        dao.deleteExpiredCooldowns(now)
        if (dao.player() != null) ensureDailyQuests()
    }

    suspend fun markSeen(speciesId: String) = dao.insertIfMissing(DexEntity(speciesId, 0))

    suspend fun useItem(item: Item): Boolean = tx {
        val count = dao.itemCount(item.id) ?: 0
        if (count <= 0) false else { dao.upsert(ItemEntity(item.id, count - 1)); true }
    }

    suspend fun recordThrow(quality: ThrowQuality) {
        if (quality == ThrowQuality.GREAT || quality == ThrowQuality.EXCELLENT) tx { progress(QuestType.GREAT_THROW) }
    }

    suspend fun recordCatch(stats: Stats, shiny: Boolean, quality: ThrowQuality, golden: Boolean,
                            worldId: String?, until: Long): Reward = tx {
        val player = requirePlayer()
        if (worldId != null) {
            check((dao.cooldown(worldId) ?: 0L) < until) { "This beast was already caught" }
            dao.upsert(CooldownEntity(worldId, until))
        }
        val (monster, isNew) = newMonster(stats, shiny)
        val candy = if (golden) 6 else 3
        addCandy(stats.speciesId, candy)
        progress(QuestType.CATCH)
        progress(QuestType.CATCH_ELEMENT, element = stats.species.element)
        award(player, Reward(xp = Rules.catchXp(isNew, quality), dust = stats.species.rarity.dust, candy = candy,
            newSpecies = isNew, monster = monster)) { it.copy(caught = it.caught + 1) }
    }

    suspend fun resolve(worldId: String, until: Long) = dao.upsert(CooldownEntity(worldId, until))

    suspend fun spin(shrineId: String, now: Long): Reward = tx {
        check((dao.cooldown(shrineId) ?: 0L) <= now) { "This shrine is recharging" }
        val player = requirePlayer()
        val level = Rules.levelForXp(player.xp)
        val pool = buildList {
            add(Item.ORB to 60.0); add(Item.BERRY to 20.0)
            if (level >= 5) add(Item.GREAT_ORB to 15.0)
            if (level >= 8) add(Item.GOLDEN_BERRY to 5.0)
            if (level >= 10) add(Item.ULTRA_ORB to 8.0)
        }
        val items = mutableMapOf<Item, Int>()
        repeat(3 + random.nextInt(3)) {
            var roll = random.nextDouble() * pool.sumOf { it.second }
            val item = (pool.firstOrNull { (_, w) -> roll -= w; roll <= 0 } ?: pool.last()).first
            items.merge(item, 1, Int::plus)
        }
        var egg: Int? = null
        if (dao.eggs().size < Rules.MAX_EGGS && random.nextInt(10) < 3) {
            egg = World.rollEggKind(random)
            dao.upsert(EggEntity(UUID.randomUUID().toString(), egg))
        }
        dao.upsert(CooldownEntity(shrineId, now + World.SHRINE_COOLDOWN_MS))
        progress(QuestType.SPIN)
        award(player, Reward(xp = 50, items = items, eggKm = egg)) { it.copy(spins = it.spins + 1) }
    }

    suspend fun powerUp(id: String): MonsterEntity = tx {
        val monster = dao.monster(id) ?: error("Beast not found")
        val player = requirePlayer()
        check(monster.level < Rules.maxBeastLevel(Rules.levelForXp(player.xp))) { "Raise your trainer level to power up further" }
        val dust = Rules.powerUpDust(monster.level)
        val candy = Rules.powerUpCandy(monster.level)
        check(player.dust >= dust) { "Not enough dust" }
        check((dao.candy(Dex.family(monster.speciesId)) ?: 0) >= candy) { "Not enough candy" }
        dao.upsert(player.copy(dust = player.dust - dust))
        addCandy(monster.speciesId, -candy)
        val updated = monster.copy(level = monster.level + 1)
        dao.upsert(updated)
        progress(QuestType.POWER_UP)
        updated
    }

    suspend fun evolve(id: String): Reward = tx {
        val monster = dao.monster(id) ?: error("Beast not found")
        val next = monster.species.evolvesTo ?: error("${monster.species.name} does not evolve")
        val cost = Dex.evolveCost(monster.speciesId)!!
        check((dao.candy(Dex.family(monster.speciesId)) ?: 0) >= cost) { "Needs $cost candy" }
        addCandy(monster.speciesId, -cost)
        val evolved = monster.copy(speciesId = next, nickname = monster.nickname)
        dao.upsert(evolved)
        val caught = dao.dex(next)?.caught ?: 0
        dao.upsert(DexEntity(next, caught + 1))
        progress(QuestType.EVOLVE)
        award(requirePlayer(), Reward(xp = if (caught == 0) 1000 else 500, newSpecies = caught == 0, monster = evolved))
    }

    suspend fun transfer(id: String) = tx {
        check(dao.monsterCount() > 1) { "You can't release your last beast" }
        val monster = dao.monster(id) ?: return@tx
        check(!monster.favorite) { "Remove the favorite star first" }
        val player = requirePlayer()
        if (player.buddyId == id) dao.upsert(player.copy(buddyId = null, buddyMeters = 0.0))
        dao.deleteMonster(id)
        addCandy(monster.speciesId, 1)
    }

    suspend fun rename(id: String, name: String) = tx {
        dao.monster(id)?.let { dao.upsert(it.copy(nickname = name.trim().take(14).ifBlank { null })) }
    }

    suspend fun toggleFavorite(id: String) = tx { dao.monster(id)?.let { dao.upsert(it.copy(favorite = !it.favorite)) } }

    suspend fun setBuddy(id: String) = tx {
        val player = requirePlayer()
        if (player.buddyId != id) dao.upsert(player.copy(buddyId = id, buddyMeters = 0.0))
    }

    /** Walking hatches eggs, earns buddy candy (one per km) and counts toward research. Returns buddy candy earned. */
    suspend fun walk(meters: Double): Int = tx {
        if (meters <= 0) return@tx 0
        val player = dao.player() ?: return@tx 0
        val buddy = player.buddyId?.let { dao.monster(it) }
        val total = player.buddyMeters + meters
        val candy = if (buddy != null) floor(total / 1000).toInt() else 0
        if (candy > 0) addCandy(buddy!!.speciesId, candy)
        dao.upsert(player.copy(meters = player.meters + meters, buddyMeters = if (buddy != null) total % 1000 else 0.0))
        dao.eggs().forEach { egg -> dao.upsert(egg.copy(walked = (egg.walked + meters / 1000).coerceAtMost(egg.km.toDouble()))) }
        progress(QuestType.WALK, meters.roundToInt())
        candy
    }

    suspend fun hatch(eggId: String): Reward = tx {
        val egg = dao.egg(eggId) ?: error("Egg not found")
        check(egg.ready) { "This egg needs more walking" }
        val player = requirePlayer()
        val species = World.eggPool(egg.km).let { it[random.nextInt(it.size)] }
        val (a, d, h) = Rules.randomIvs(random, 10)
        val level = Rules.levelForXp(player.xp).coerceIn(1, 20)
        val (monster, isNew) = newMonster(Stats(species.id, level, a, d, h), random.nextDouble() < Rules.SHINY_CHANCE)
        val candy = egg.km * 2 + 2
        addCandy(species.id, candy)
        dao.deleteEgg(egg.id)
        award(player, Reward(xp = 200 * egg.km, dust = 300 * egg.km, candy = candy, newSpecies = isNew, monster = monster)) {
            it.copy(hatched = it.hatched + 1)
        }
    }

    /** Rewards a won battle once: arenas and rivals go on cooldown, training can be repeated. */
    suspend fun recordBattleWin(challenge: Challenge, now: Long): Reward = tx {
        if (challenge.until > 0) {
            check((dao.cooldown(challenge.id) ?: 0L) <= now) { "You already won this battle" }
            dao.upsert(CooldownEntity(challenge.id, challenge.until))
        }
        progress(QuestType.WIN_BATTLE)
        award(requirePlayer(), Reward(xp = challenge.xp, dust = challenge.dust, items = challenge.items)) {
            it.copy(battlesWon = it.battlesWon + 1)
        }
    }

    suspend fun claimQuest(id: String): Reward = tx {
        val quest = dao.quest(id) ?: error("Research not found")
        check(quest.complete && !quest.claimed) { "Research is not ready" }
        dao.upsert(quest.copy(claimed = true))
        val reward = if (quest.reward == "dust") Reward(xp = 300, dust = quest.rewardCount)
        else Reward(xp = 300, items = mapOf(Item.of(quest.reward) to quest.rewardCount))
        award(requirePlayer(), reward)
    }

    suspend fun saveSettings(settings: SettingsEntity) = dao.upsert(settings)

    suspend fun updateAvatar(avatar: String) = tx { dao.player()?.let { dao.upsert(it.copy(avatar = avatar)) } }

    /** Clears the active save. Room forbids blocking calls on the main thread, so this runs on IO. */
    suspend fun reset() = withContext(Dispatchers.IO) {
        val settings = dao.settings()
        db.clearAllTables()
        settings?.let { dao.upsert(it) }
    }
}
