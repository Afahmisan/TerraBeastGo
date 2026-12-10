package id.lumentrail.game.domain

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

enum class Item(val id: String, val label: String, val description: String) {
    ORB("orb", "Orb", "A standard capture orb."),
    GREAT_ORB("great_orb", "Great Orb", "Better odds than a standard orb."),
    ULTRA_ORB("ultra_orb", "Ultra Orb", "The best odds for tough beasts."),
    BERRY("berry", "Calm Berry", "Feed a wild beast to make it easier to catch."),
    GOLDEN_BERRY("golden_berry", "Golden Berry", "Doubles the candy from the next catch."),
    POTION("potion", "Potion", "Restores half HP in battle. 12 second cooldown.");

    companion object {
        val orbs = listOf(ORB, GREAT_ORB, ULTRA_ORB)
        fun of(id: String) = entries.first { it.id == id }
    }
}

enum class ThrowQuality(val label: String, val multiplier: Double, val xp: Int) {
    NORMAL("", 1.0, 0), NICE("Nice!", 1.15, 10), GREAT("Great!", 1.5, 50), EXCELLENT("Excellent!", 1.85, 100)
}

/** A beast instance, wild or owned. IVs are 0..15 like a classic appraisal. */
data class Stats(val speciesId: String, val level: Int, val ivAtk: Int, val ivDef: Int, val ivSta: Int) {
    val species get() = Dex[speciesId]
    val cpm get() = Rules.cpm(level)
    val attack get() = (species.attack + ivAtk) * cpm
    val defense get() = (species.defense + ivDef) * cpm
    val maxHp get() = max(10, floor((species.stamina + ivSta) * cpm).toInt())
    val cp get() = Rules.cp(species, level, ivAtk, ivDef, ivSta)
    /** 0..3 stars, like an appraisal. */
    val stars get() = when (ivAtk + ivDef + ivSta) { in 0..22 -> 0; in 23..29 -> 1; in 30..36 -> 2; 45 -> 4; else -> 3 }
    val ivPercent get() = (ivAtk + ivDef + ivSta) * 100 / 45
}

object Rules {
    const val MAX_LEVEL = 40
    const val MAX_TRAINER_LEVEL = 40
    const val CATCH_RANGE_M = 70.0
    const val MAX_EGGS = 3
    const val SHRINE_RANGE_M = 80.0
    const val SHINY_CHANCE = 1.0 / 48

    fun cpm(level: Int): Double = .7903 * sqrt(level.coerceIn(1, MAX_LEVEL) / 40.0)

    fun cp(s: Species, level: Int, a: Int, d: Int, h: Int): Int {
        val m = cpm(level)
        return max(10, floor((s.attack + a) * sqrt((s.defense + d).toDouble()) * sqrt((s.stamina + h).toDouble()) * m * m / 10).toInt())
    }

    // Trainer progression: reaching level L needs 500·L·(L−1) total XP.
    fun xpForLevel(level: Int): Int = 500 * level * (level - 1)
    fun levelForXp(xp: Int): Int {
        var level = 1
        while (level < MAX_TRAINER_LEVEL && xp >= xpForLevel(level + 1)) level++
        return level
    }

    fun levelUpRewards(level: Int): Map<Item, Int> = buildMap {
        put(Item.ORB, 10 + level)
        put(Item.BERRY, 3)
        put(Item.POTION, 2)
        if (level >= 5) put(Item.GREAT_ORB, 5)
        if (level >= 10) put(Item.ULTRA_ORB, 5)
        if (level >= 8) put(Item.GOLDEN_BERRY, 2)
    }

    fun maxBeastLevel(trainerLevel: Int) = (trainerLevel + 10).coerceAtMost(MAX_LEVEL)
    fun powerUpDust(level: Int) = 200 + (level / 2) * 100
    fun powerUpCandy(level: Int) = 1 + level / 10

    fun wildLevel(trainerLevel: Int, random: Random): Int =
        random.nextInt(max(1, trainerLevel - 3), trainerLevel + 3).coerceIn(1, 30)

    fun randomIvs(random: Random, floor: Int = 0) = Triple(random.nextInt(floor, 16), random.nextInt(floor, 16), random.nextInt(floor, 16))

    fun orbMultiplier(item: Item) = when (item) { Item.GREAT_ORB -> 1.5; Item.ULTRA_ORB -> 2.0; else -> 1.0 }

    /** Probability that a throw which hits captures the beast. */
    fun catchChance(stats: Stats, orb: Item, berry: Boolean, quality: ThrowQuality, curve: Boolean = false): Double {
        val base = (stats.species.rarity.catchRate * (1.25 - stats.level / 60.0)).coerceIn(.01, .95)
        val multiplier = orbMultiplier(orb) * (if (berry) 1.5 else 1.0) * quality.multiplier * (if (curve) CURVEBALL_BONUS else 1.0)
        return (1 - (1 - base).pow(multiplier)).coerceIn(0.0, 1.0)
    }

    /** Three wobble checks; all three must pass. Returns wobbles shown (0..3) and the result. */
    fun rollCapture(chance: Double, random: Random): Pair<Int, Boolean> {
        val perWobble = chance.pow(1.0 / 3)
        var wobbles = 0
        while (wobbles < 3 && random.nextDouble() < perWobble) wobbles++
        return wobbles to (wobbles == 3)
    }

    const val CURVEBALL_BONUS = 1.3

    /**
     * How a wild beast behaves in an encounter, by rarity: rarer beasts shrink the ring faster,
     * hop more often, sidestep, and (Epic+) raise a guard that knocks orbs away while it glows.
     */
    data class CatchBehavior(
        val ringPeriodMs: Long, val hopEveryMs: LongRange, val strafe: Float, val guardEveryMs: LongRange?, val guardMs: Long
    )

    fun catchBehavior(rarity: Rarity): CatchBehavior = when (rarity) {
        Rarity.COMMON -> CatchBehavior(1_800, 3_000L..5_500L, 0f, null, 0)
        Rarity.UNCOMMON -> CatchBehavior(1_500, 2_400L..4_400L, .08f, null, 0)
        Rarity.RARE -> CatchBehavior(1_250, 1_800L..3_400L, .18f, null, 0)
        Rarity.EPIC -> CatchBehavior(1_050, 1_500L..2_800L, .26f, 4_000L..6_500L, 1_300)
        Rarity.LEGENDARY -> CatchBehavior(900, 1_200L..2_400L, .32f, 3_000L..5_000L, 1_600)
    }

    fun ringColor(chance: Double): Long = when {
        chance >= .5 -> 0xFF38B764
        chance >= .3 -> 0xFFFFCD75
        chance >= .15 -> 0xFFEF7D57
        else -> 0xFFB13E53
    }

    /** Classic move damage: power × attack/defense × same-element bonus × matchup. */
    fun damage(power: Int, attacker: Stats, defender: Stats, defenderMultiplier: Double = 1.0): Int {
        val ratio = attacker.attack / (defender.defense * defenderMultiplier)
        val effectiveness = attacker.species.element.against(defender.species.element)
        return floor(.5 * power * ratio * 1.2 * effectiveness).toInt() + 1
    }

    fun catchXp(newSpecies: Boolean, quality: ThrowQuality) = 100 + quality.xp + if (newSpecies) 500 else 0
}
