package id.lumentrail.game.domain

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class Phase(val label: String, val boosted: Set<Element>) {
    DAY("Day", setOf(Element.FIRE, Element.NATURE, Element.EARTH)),
    DUSK("Dusk", setOf(Element.WATER, Element.ELECTRIC, Element.SKY)),
    NIGHT("Night", setOf(Element.SHADOW, Element.FROST, Element.SKY));

    companion object {
        fun at(millis: Long, zone: TimeZone = TimeZone.getDefault()): Phase =
            when (Calendar.getInstance(zone).apply { timeInMillis = millis }.get(Calendar.HOUR_OF_DAY)) {
                in 6..16 -> DAY
                5, 17, 18 -> DUSK
                else -> NIGHT
            }
    }
}

data class Geo(val lat: Double, val lon: Double) {
    fun distanceTo(o: Geo): Double {
        val dLat = Math.toRadians(o.lat - lat)
        val dLon = Math.toRadians(o.lon - lon)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(o.lat)) * sin(dLon / 2).pow(2)
        return 6_371_000.0 * 2 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1 - a).coerceIn(0.0, 1.0)))
    }

    /** Compass bearing in degrees (0 = north, 90 = east). */
    fun bearingTo(o: Geo): Double {
        val dLon = Math.toRadians(o.lon - lon)
        val a = Math.toRadians(lat)
        val b = Math.toRadians(o.lat)
        val deg = Math.toDegrees(atan2(sin(dLon) * cos(b), cos(a) * sin(b) - sin(a) * cos(b) * cos(dLon)))
        return (deg + 360) % 360
    }

    fun offset(northMeters: Double, eastMeters: Double) = Geo(
        lat + northMeters / 111_320.0,
        lon + eastMeters / (111_320.0 * cos(Math.toRadians(lat)).coerceAtLeast(.01))
    )
}

data class WildSpawn(val id: String, val speciesId: String, val geo: Geo, val seed: Long, val shiny: Boolean, val expiresAt: Long) {
    /** Deterministic stats so re-opening the same spawn shows the same beast. */
    fun stats(trainerLevel: Int): Stats {
        val r = Random(seed)
        val (a, d, h) = Rules.randomIvs(r)
        return Stats(speciesId, Rules.wildLevel(trainerLevel, r), a, d, h)
    }
}

data class Shrine(val id: String, val geo: Geo)
data class Arena(val id: String, val geo: Geo, val bossId: String, val tier: Int, val endsAt: Long) {
    fun bossStats(trainerLevel: Int) = Stats(bossId, bossLevel(trainerLevel), 15, 15, 15)
    fun bossLevel(trainerLevel: Int) = (trainerLevel + tier * 3).coerceIn(5, Rules.MAX_LEVEL)
    val recommendedLevel get() = tier * 5
}

/** A battling trainer type: sprite sheet in assets/trainers and a favourite element (null = mixed team). */
data class Trainer(val avatar: String, val title: String, val element: Element?)

object Trainers {
    val professor = Trainer("professor", "Professor Oakley", null)
    val rivals = listOf(
        Trainer("fisher", "Fisher Bram", Element.WATER),
        Trainer("firefighter", "Firefighter Kai", Element.FIRE),
        Trainer("florist", "Florist Lily", Element.NATURE),
        Trainer("scientist", "Scientist Volta", Element.ELECTRIC),
        Trainer("miner", "Miner Rocco", Element.EARTH),
        Trainer("monk", "Monk Yuki", Element.FROST),
        Trainer("ninja", "Ninja Hayate", Element.SKY),
        Trainer("witch", "Witch Morgana", Element.SHADOW),
        Trainer("granny", "Granny Mae", null),
        Trainer("knight", "Knight Galen", null),
        Trainer("cooldude", "Cool Rex", null),
        Trainer("picnicker", "Picnicker Pia", null)
    )
}

/** A rival trainer waiting on the map. Their team is fixed for the window but scales with your level. */
data class Rival(val id: String, val geo: Geo, val trainer: Trainer, val tier: Int, val seed: Long, val endsAt: Long) {
    val rank get() = when (tier) { 1 -> "Rookie"; 2 -> "Ace"; else -> "Veteran" }

    fun team(trainerLevel: Int): List<Stats> {
        val r = Random(seed)
        val pool = Dex.all.filter { s ->
            s.rarity != Rarity.LEGENDARY && (trainer.element == null || s.element == trainer.element) &&
                (tier >= 2 || s.rarity <= Rarity.UNCOMMON)
        }
        return pool.shuffled(r).take(3).map { s ->
            val (a, d, h) = Rules.randomIvs(r, 4 * tier)
            Stats(s.id, (trainerLevel + tier - 2 + r.nextInt(0, 2)).coerceIn(1, Rules.MAX_LEVEL), a, d, h)
        }
    }
}

data class WorldSnapshot(
    val spawns: List<WildSpawn>, val shrines: List<Shrine>, val arenas: List<Arena>, val rivals: List<Rival> = emptyList()
)

object World {
    const val CELL = .002 // ≈ 220 m
    const val SPAWN_WINDOW_MS = 15 * 60_000L
    const val ARENA_WINDOW_MS = 3 * 60 * 60_000L
    const val SHRINE_COOLDOWN_MS = 5 * 60_000L

    private fun mix(vararg parts: Long): Long {
        var h = 0x9E3779B97F4A7C15uL.toLong()
        for (p in parts) {
            var z = h + p * -0x61c8864680b583ebL
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            h = z xor (z ushr 31)
        }
        return h
    }

    private fun cells(center: Geo, radius: Int): List<Pair<Int, Int>> {
        val row = floor(center.lat / CELL).toInt()
        val col = floor(center.lon / CELL).toInt()
        return (-radius..radius).flatMap { dr -> (-radius..radius).map { dc -> (row + dr) to (col + dc) } }
    }

    private fun pointIn(row: Int, col: Int, r: Random) = Geo((row + r.nextDouble()) * CELL, (col + r.nextDouble()) * CELL)

    private fun <T> weighted(items: List<T>, weight: (T) -> Double, r: Random): T {
        val total = items.sumOf(weight)
        var roll = r.nextDouble() * total
        for (item in items) { roll -= weight(item); if (roll <= 0) return item }
        return items.last()
    }

    fun snapshot(center: Geo, now: Long, radius: Int = 2, dense: Boolean = false): WorldSnapshot {
        val phase = Phase.at(now)
        val window = now / SPAWN_WINDOW_MS
        val arenaWindow = now / ARENA_WINDOW_MS
        val wild = Dex.all.filter { it.rarity != Rarity.LEGENDARY }
        val spawns = mutableListOf<WildSpawn>()
        val shrines = mutableListOf<Shrine>()
        val arenas = mutableListOf<Arena>()
        val rivals = mutableListOf<Rival>()
        for ((row, col) in cells(center, radius)) {
            val r = Random(mix(row.toLong(), col.toLong(), window))
            // About a dozen beasts within view at once: busy enough to be fun, sparse enough to read.
            repeat(1 + r.nextInt(2)) { i ->
                val species = weighted(wild, { s -> s.rarity.spawnWeight * if (s.element in phase.boosted) 2.5 else 1.0 }, r)
                val seed = mix(row.toLong(), col.toLong(), window, i.toLong())
                spawns += WildSpawn("m:$row:$col:$window:$i", species.id, pointIn(row, col, r), seed,
                    r.nextDouble() < Rules.SHINY_CHANCE, (window + 1) * SPAWN_WINDOW_MS)
            }
            val fixed = Random(mix(row.toLong(), col.toLong(), 7))
            if (fixed.nextInt(5) < 3) shrines += Shrine("s:$row:$col:0", pointIn(row, col, fixed))
            if (fixed.nextDouble() < .24) {
                val geo = pointIn(row, col, fixed)
                val br = Random(mix(row.toLong(), col.toLong(), arenaWindow, 99))
                val tier = when (br.nextInt(10)) { in 0..5 -> 1; in 6..8 -> 2; else -> 3 }
                arenas += Arena("a:$row:$col:$arenaWindow", geo, bossFor(tier, br).id, tier, (arenaWindow + 1) * ARENA_WINDOW_MS)
            }
            // Rivals wander between cells each arena window.
            val rr = Random(mix(row.toLong(), col.toLong(), arenaWindow, 55))
            if (rr.nextDouble() < .3) {
                val tier = when (rr.nextInt(10)) { in 0..4 -> 1; in 5..8 -> 2; else -> 3 }
                rivals += Rival("r:$row:$col:$arenaWindow", pointIn(row, col, rr), Trainers.rivals[rr.nextInt(Trainers.rivals.size)],
                    tier, mix(row.toLong(), col.toLong(), arenaWindow, 56), (arenaWindow + 1) * ARENA_WINDOW_MS)
            }
        }
        if (dense) spawns += nestSpawns(center, now, wild, phase)
        return WorldSnapshot(spawns, shrines, arenas, rivals)
    }

    // ---- Dense GPS spawns -------------------------------------------------------------------
    // Walking for real is slow, so the neighbourhood around a real GPS fix is packed with beasts.
    //  1. Nests: a coarse lattice (NEST ≈ 440 m) whose nodes each get a density and a themed element
    //     for the day, like Pokémon GO nests.
    //  2. Density: smooth value noise, bilinear between the four surrounding nest nodes with a
    //     smoothstep fade, so busy and quiet streets blend into each other.
    //  3. Placement: a jittered grid of MICRO ≈ 55 m cells. Each cell spawns at most one beast,
    //     jittered inside its middle 80%, so beasts are spread evenly (≥ 11 m apart) and never pile up.
    // Everything is hashed from coordinates and the time window, so every player sees the same world.
    const val NEST = CELL * 2
    const val MICRO = CELL / 4
    const val DAY_MS = 24 * 60 * 60_000L

    private fun unit(seed: Long) = (seed ushr 11).toDouble() / (1L shl 53).toDouble()

    private fun nestDensity(r: Long, c: Long, day: Long) = unit(mix(r, c, day, 401))

    fun nestElement(lat: Double, lon: Double, now: Long): Element {
        val day = now / DAY_MS
        val r = Math.round(lat / NEST); val c = Math.round(lon / NEST)
        return Element.entries[Math.floorMod(mix(r, c, day, 402), Element.entries.size.toLong()).toInt()]
    }

    /** 0..1: how busy this spot is today. */
    fun density(lat: Double, lon: Double, now: Long): Double {
        val day = now / DAY_MS
        val y = lat / NEST; val x = lon / NEST
        val r0 = floor(y).toLong(); val c0 = floor(x).toLong()
        fun fade(t: Double) = t * t * (3 - 2 * t)
        val fy = fade(y - r0); val fx = fade(x - c0)
        val top = nestDensity(r0, c0, day) * (1 - fx) + nestDensity(r0, c0 + 1, day) * fx
        val bottom = nestDensity(r0 + 1, c0, day) * (1 - fx) + nestDensity(r0 + 1, c0 + 1, day) * fx
        return top * (1 - fy) + bottom * fy
    }

    private fun nestSpawns(center: Geo, now: Long, wild: List<Species>, phase: Phase): List<WildSpawn> {
        val window = now / SPAWN_WINDOW_MS
        // Cover the 3×3 big cells around the trainer, aligned to them so the set only changes when they do.
        val row = floor(center.lat / CELL).toLong(); val col = floor(center.lon / CELL).toLong()
        val perCell = (CELL / MICRO).roundToInt()
        val out = mutableListOf<WildSpawn>()
        for (mr in (row - 1) * perCell until (row + 2) * perCell) for (mc in (col - 1) * perCell until (col + 2) * perCell) {
            val r = Random(mix(mr, mc, window, 400))
            val lat = (mr + .1 + r.nextDouble() * .8) * MICRO
            val lon = (mc + .1 + r.nextDouble() * .8) * MICRO
            if (r.nextDouble() >= .12 + .5 * density(lat, lon, now)) continue
            val nest = nestElement(lat, lon, now)
            val species = weighted(wild, { sp ->
                sp.rarity.spawnWeight * (if (sp.element == nest) 3.0 else 1.0) * (if (sp.element in phase.boosted) 2.0 else 1.0)
            }, r)
            out += WildSpawn("g:$mr:$mc:$window", species.id, Geo(lat, lon), mix(mr, mc, window, 403),
                r.nextDouble() < Rules.SHINY_CHANCE, (window + 1) * SPAWN_WINDOW_MS)
        }
        return out
    }

    private fun bossFor(tier: Int, r: Random): Species {
        val pool = when (tier) {
            1 -> Dex.all.filter { it.rarity == Rarity.UNCOMMON }
            2 -> Dex.all.filter { it.rarity == Rarity.RARE || it.rarity == Rarity.EPIC }
            else -> Dex.all.filter { it.rarity == Rarity.LEGENDARY || it.rarity == Rarity.EPIC }
        }
        return pool[r.nextInt(pool.size)]
    }

    // ---- Eggs -------------------------------------------------------------------------------
    val eggKinds = listOf(2, 5, 10)

    fun rollEggKind(r: Random) = when (r.nextInt(20)) { in 0..9 -> 2; in 10..16 -> 5; else -> 10 }

    fun eggPool(km: Int): List<Species> = Dex.all.filter { s ->
        Dex.isBasic(s.id) && when (km) {
            2 -> s.rarity == Rarity.COMMON
            5 -> s.rarity == Rarity.UNCOMMON
            else -> s.rarity == Rarity.RARE || s.rarity == Rarity.EPIC
        }
    }

    // ---- Daily research ---------------------------------------------------------------------
    fun today(now: Long = System.currentTimeMillis()): String = Calendar.getInstance().apply { timeInMillis = now }.let {
        String.format(java.util.Locale.US, "%04d-%02d-%02d", it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH))
    }

    data class QuestPlan(val type: QuestType, val element: Element?, val goal: Int, val reward: String, val rewardCount: Int)

    fun dailyQuests(day: String): List<QuestPlan> {
        val r = Random(mix(day.hashCode().toLong(), 31))
        val catchGoal = 5 + r.nextInt(4)
        val first = QuestPlan(QuestType.CATCH, null, catchGoal, Item.GREAT_ORB.id, 5)
        val others = QuestType.entries.filter { it != QuestType.CATCH }.shuffled(r).take(2).map { type ->
            when (type) {
                QuestType.CATCH_ELEMENT -> QuestPlan(type, Element.entries[r.nextInt(Element.entries.size)], 3, Item.BERRY.id, 5)
                QuestType.SPIN -> QuestPlan(type, null, 3 + r.nextInt(3), Item.ORB.id, 15)
                QuestType.GREAT_THROW -> QuestPlan(type, null, 2 + r.nextInt(2), "dust", 1000)
                QuestType.WIN_BATTLE -> QuestPlan(type, null, 1, Item.ULTRA_ORB.id, 5)
                QuestType.WALK -> QuestPlan(type, null, 1000, Item.GOLDEN_BERRY.id, 3)
                QuestType.EVOLVE -> QuestPlan(type, null, 1, "dust", 1500)
                QuestType.POWER_UP -> QuestPlan(type, null, 3, Item.GREAT_ORB.id, 5)
                QuestType.CATCH -> error("unreachable")
            }
        }
        return listOf(first) + others
    }
}

enum class QuestType {
    CATCH, CATCH_ELEMENT, SPIN, GREAT_THROW, WIN_BATTLE, WALK, EVOLVE, POWER_UP;

    fun describe(goal: Int, element: Element?): String = when (this) {
        CATCH -> "Catch $goal beasts"
        CATCH_ELEMENT -> "Catch $goal ${element?.label ?: ""} beasts"
        SPIN -> "Spin $goal shrines"
        GREAT_THROW -> "Make $goal Great throws"
        WIN_BATTLE -> "Win an arena battle"
        WALK -> "Walk ${goal / 1000} km"
        EVOLVE -> "Evolve a beast"
        POWER_UP -> "Power up beasts $goal times"
    }
}
