package id.lumentrail.game.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class DexTest {
    @Test fun speciesAreUniqueAndEvolutionsResolve() {
        assertEquals(Dex.all.size, Dex.all.map { it.id }.toSet().size)
        Dex.all.forEach { s -> s.evolvesTo?.let { assertTrue("${s.id} -> $it", Dex.find(it) != null) } }
        assertEquals((1..Dex.all.size).toList(), Dex.all.map { it.dex })
    }

    @Test fun everySpeciesHasASprite() {
        val dir = File("src/main/assets/beasts")
        Dex.all.forEach { assertTrue("missing sprite for ${it.id}", File(dir, "${it.id}.png").isFile) }
    }

    @Test fun everyTrainerHasASprite() {
        val dir = File("src/main/assets/trainers")
        (Trainers.rivals + Trainers.professor).forEach { assertTrue("missing sprite for ${it.avatar}", File(dir, "${it.avatar}.png").isFile) }
    }

    @Test fun rosterCoversEveryElementWithVariety() {
        Element.entries.forEach { e -> assertTrue("$e has too few beasts", Dex.all.count { it.element == e } >= 5) }
        assertEquals(3, Dex.starters.map { it.element }.toSet().size)
    }

    @Test fun familiesShareCandyAndCostsFollowStage() {
        assertEquals("agnite", Dex.family("agnigon"))
        assertEquals(25, Dex.evolveCost("agnite"))   // first step of a 3-stage family
        assertEquals(75, Dex.evolveCost("agnidon"))
        assertEquals(null, Dex.evolveCost("agnigon"))
    }

    @Test fun matchupsAreConsistent() {
        Element.entries.forEach { a ->
            assertEquals(2, a.beats.size)
            a.beats.forEach { b -> assertEquals(1.6, a.against(b), 0.0); assertEquals(.625, b.against(a), 0.0) }
            assertEquals(1.0, a.against(a), 0.0)
        }
    }
}

class RulesTest {
    private val wild = Stats("dandylion", 10, 7, 7, 7)

    @Test fun cpGrowsWithLevelAndIvs() {
        assertTrue(Stats("agnite", 20, 0, 0, 0).cp > Stats("agnite", 10, 0, 0, 0).cp)
        assertTrue(Stats("agnite", 10, 15, 15, 15).cp > Stats("agnite", 10, 0, 0, 0).cp)
        assertEquals(4, Stats("agnite", 1, 15, 15, 15).stars)
    }

    @Test fun betterOrbsBerriesAndThrowsImproveOdds() {
        val base = Rules.catchChance(wild, Item.ORB, false, ThrowQuality.NORMAL)
        assertTrue(Rules.catchChance(wild, Item.GREAT_ORB, false, ThrowQuality.NORMAL) > base)
        assertTrue(Rules.catchChance(wild, Item.ULTRA_ORB, false, ThrowQuality.NORMAL) >
            Rules.catchChance(wild, Item.GREAT_ORB, false, ThrowQuality.NORMAL))
        assertTrue(Rules.catchChance(wild, Item.ORB, true, ThrowQuality.NORMAL) > base)
        assertTrue(Rules.catchChance(wild, Item.ORB, false, ThrowQuality.EXCELLENT) > base)
        Dex.all.forEach { s -> assertTrue(Rules.catchChance(Stats(s.id, 30, 0, 0, 0), Item.ORB, false, ThrowQuality.NORMAL) in 0.0..1.0) }
    }

    @Test fun captureRollHonoursCertainties() {
        val r = Random(1)
        repeat(50) { assertEquals(3 to true, Rules.rollCapture(1.0, r)) }
        repeat(50) { assertFalse(Rules.rollCapture(0.0, r).second) }
    }

    @Test fun captureRateMatchesChance() {
        val r = Random(7)
        val caught = (1..20_000).count { Rules.rollCapture(.4, r).second }
        assertEquals(.4, caught / 20_000.0, .02)
    }

    @Test fun trainerLevelBoundaries() {
        assertEquals(1, Rules.levelForXp(0))
        assertEquals(1, Rules.levelForXp(999))
        assertEquals(2, Rules.levelForXp(1_000))
        assertEquals(3, Rules.levelForXp(3_000))
        assertEquals(Rules.MAX_TRAINER_LEVEL, Rules.levelForXp(Int.MAX_VALUE))
    }

    @Test fun superEffectiveHitsHarder() {
        val fire = Stats("agnite", 20, 10, 10, 10)
        val nature = Stats("anoleaf", 20, 10, 10, 10)
        val water = Stats("wrougon", 20, 10, 10, 10)
        assertTrue(Rules.damage(50, fire, nature) > Rules.damage(50, fire, water))
    }
}

class WorldTest {
    private val bandung = Geo(-6.90249, 107.61872)
    private val noon = 1_765_000_000_000L

    @Test fun realGpsGetsADenseEvenlySpreadNeighbourhood() {
        val sparse = World.snapshot(bandung, noon)
        val dense = World.snapshot(bandung, noon, dense = true)
        val near = { s: WorldSnapshot -> s.spawns.count { it.geo.distanceTo(bandung) < 250 } }
        assertTrue("dense ${near(dense)} vs sparse ${near(sparse)}", near(dense) >= near(sparse) + 15)
        // Same inputs, same world.
        assertEquals(dense.spawns, World.snapshot(bandung, noon, dense = true).spawns)
        // Jittered grid: nest spawns never pile on top of each other.
        val nest = dense.spawns.filter { it.id.startsWith("g:") }
        val closest = nest.minOf { a -> nest.filter { it !== a }.minOf { it.geo.distanceTo(a.geo) } }
        assertTrue("closest pair $closest m", closest > 8)
    }

    @Test fun nestsFavourTheirElement() {
        val spawns = (0 until 40).flatMap { k ->
            World.snapshot(bandung, noon + k * World.SPAWN_WINDOW_MS, dense = true).spawns.filter { it.id.startsWith("g:") }
        }
        val matching = spawns.count { Dex[it.speciesId].element == World.nestElement(it.geo.lat, it.geo.lon, noon) }
        assertTrue("nest-themed share ${matching * 100 / spawns.size}%", matching * 100 / spawns.size >= 18)
        assertTrue((0..20).map { World.density(bandung.lat + it * .0005, bandung.lon, noon) }.all { it in 0.0..1.0 })
    }

    @Test fun worldIsDeterministicPerWindow() {
        val a = World.snapshot(bandung, noon)
        val b = World.snapshot(bandung.offset(30.0, 30.0), noon + 1_000)
        assertEquals(a.spawns.map { it.id }.toSet(), b.spawns.map { it.id }.toSet())
        assertEquals(a.spawns.map { it.speciesId }, b.spawns.map { it.speciesId })
        val later = World.snapshot(bandung, noon + World.SPAWN_WINDOW_MS)
        assertNotEquals(a.spawns.map { it.id }, later.spawns.map { it.id })
        assertEquals(a.shrines, later.shrines) // places are permanent
    }

    @Test fun wildSpawnsAreVariedNearbyAndNeverLegendary() {
        val w = World.snapshot(bandung, noon)
        assertTrue(w.spawns.size in 25..50)
        assertTrue("spawns should vary", w.spawns.map { it.speciesId }.toSet().size >= 12)
        assertTrue(w.shrines.size < 25)
        assertTrue(w.spawns.none { Dex[it.speciesId].rarity == Rarity.LEGENDARY })
        assertTrue(w.spawns.all { it.geo.distanceTo(bandung) < 1_000 })
        assertTrue(w.shrines.isNotEmpty())
        val stats = w.spawns.first().stats(10)
        assertEquals(stats, w.spawns.first().stats(10))
    }

    @Test fun eggPoolsAreBasicForms() {
        World.eggKinds.forEach { km ->
            val pool = World.eggPool(km)
            assertTrue("$km km pool empty", pool.isNotEmpty())
            assertTrue(pool.all { Dex.isBasic(it.id) })
        }
    }

    @Test fun dailyQuestsAreStablePerDay() {
        assertEquals(World.dailyQuests("2026-12-09"), World.dailyQuests("2026-12-09"))
        assertEquals(3, World.dailyQuests("2026-12-09").size)
        assertEquals(QuestType.CATCH, World.dailyQuests("2026-12-10").first().type)
    }

    @Test fun geoMathIsSane() {
        val north = bandung.offset(100.0, 0.0)
        assertEquals(100.0, bandung.distanceTo(north), .5)
        assertEquals(0.0, bandung.bearingTo(north), .5)
        assertEquals(90.0, bandung.bearingTo(bandung.offset(0.0, 100.0)), .5)
    }
}

class CatchDifficultyTest {
    private fun chanceFor(rarity: Rarity, curve: Boolean = false): Double {
        val species = Dex.all.first { it.rarity == rarity }
        return Rules.catchChance(Stats(species.id, 10, 10, 10, 10), Item.ORB, false, ThrowQuality.NORMAL, curve)
    }

    @Test fun rarerBeastsAreHarderToCatch() {
        val chances = Rarity.entries.map { chanceFor(it) }
        chances.zipWithNext().forEach { (a, b) -> assertTrue("$chances", a > b) }
        assertTrue(chances.last() < .06)
    }

    @Test fun curveballImprovesOdds() = assertTrue(chanceFor(Rarity.RARE, curve = true) > chanceFor(Rarity.RARE))

    @Test fun rarerBeastsBehaveMoreEvasively() {
        val b = Rarity.entries.map { Rules.catchBehavior(it) }
        b.zipWithNext().forEach { (x, y) ->
            assertTrue(y.ringPeriodMs < x.ringPeriodMs)
            assertTrue(y.strafe >= x.strafe)
        }
        assertEquals(null, Rules.catchBehavior(Rarity.RARE).guardEveryMs)
        assertTrue(Rules.catchBehavior(Rarity.LEGENDARY).guardEveryMs != null)
    }
}
class BattleEngineTest {
    private fun raid(boss: String, tier: Int) =
        Challenge("a:test", ChallengeKind.RAID, "Arena Boss", null, listOf(Stats(boss, 10, 15, 15, 15)), tier, 1L)

    private fun engine(teamLevel: Int = 30, challenge: Challenge = raid("dandylion", 1)) =
        BattleEngine(listOf(Stats("agnigon", teamLevel, 15, 15, 15), Stats("wrougon", teamLevel, 15, 15, 15)), challenge, Random(3), 0L)

    private fun autoplay(e: BattleEngine) {
        var t = 0L
        while (!e.finished && t <= e.endsAt) { e.tick(t); e.charged(t); e.fast(t); e.events.clear(); t += 100 }
    }

    @Test fun fastAttacksRespectCooldownAndBuildEnergy() {
        val e = engine()
        assertTrue(e.fast(1_000))
        assertFalse(e.fast(1_100))
        assertTrue(e.fast(1_000 + BattleEngine.FAST_COOLDOWN_MS))
        assertEquals(2 * BattleEngine.FAST_ENERGY, e.energy)
        assertFalse(e.charged(2_000))
    }

    @Test fun strongTeamBeatsRaidBoss() {
        val e = engine(); autoplay(e)
        assertEquals(true, e.won)
    }

    @Test fun rivalFieldsThreeFoesAndAllMustFaint() {
        val rival = Rival("r:t", Geo(0.0, 0.0), Trainers.rivals.first { it.element == Element.NATURE }, 1, 42L, 1L)
        val challenge = Challenge.rival(rival, 10)
        assertEquals(3, challenge.foes.size)
        assertTrue(challenge.foes.all { it.species.element == Element.NATURE })
        val e = engine(challenge = challenge)
        autoplay(e)
        assertEquals(true, e.won)
        assertEquals(0, e.foesLeft)
    }

    @Test fun timeoutLoses() {
        val e = engine(teamLevel = 1, challenge = raid("zunna", 3))
        e.tick(e.endsAt)
        assertEquals(false, e.won)
    }

    @Test fun switchingHasACooldown() {
        val e = engine()
        assertTrue(e.switchTo(1, 100))
        assertEquals(1, e.active)
        assertFalse(e.switchTo(0, 200))
        assertTrue(e.switchTo(0, 100 + BattleEngine.SWITCH_COOLDOWN_MS))
    }

    @Test fun dodgingCutsDamage() {
        fun firstHit(dodge: Boolean): Int {
            val e = engine(teamLevel = 10, challenge = raid("agnigon", 1))
            var t = 0L
            while (t < 10_000) {
                e.tick(t)
                if (dodge && e.incomingAt != null) e.dodge(t)
                e.events.firstOrNull { it is BattleEngine.Event.EnemyHit }?.let { return (it as BattleEngine.Event.EnemyHit).damage }
                e.events.clear()
                t += 50
            }
            error("no hit")
        }
        assertTrue(firstHit(dodge = true) < firstHit(dodge = false))
    }

    @Test fun dodgeCooldownAndPotionUseAreBounded() {
        val e = engine(teamLevel = 10, challenge = raid("agnigon", 1))
        e.tick(2_000)
        assertTrue(e.dodge(2_050))
        assertFalse(e.dodge(2_100))
        assertEquals(2_050 + BattleEngine.DODGE_COOLDOWN_MS, e.dodgeReadyAt)
        assertFalse(e.canUsePotion(2_050))
        e.tick(2_800)
        assertTrue(e.canUsePotion(2_800))
        assertTrue(e.usePotion(2_800))
        assertFalse(e.usePotion(2_801))
        assertTrue(e.activeFighter.hp <= e.activeFighter.maxHp)
    }

    @Test fun skillCardsSpendPowerAndRedraw() {
        val e = engine()
        assertEquals(BattleEngine.HAND_SIZE, e.hand.size)
        var t = 0L
        while (e.cardPower < 100 && !e.finished) { e.tick(t); e.events.clear(); t += 1_000 }
        val i = e.hand.indices.first { e.canPlay(it) }
        assertTrue(i >= 0)
        val before = e.cardPower
        val cost = e.hand[i].cost
        assertTrue(e.playCard(i, t))
        assertTrue(e.events.any { it is BattleEngine.Event.CardPlayed })
        assertTrue(e.cardPower <= before - cost + 2 * BattleEngine.CARD_POWER_PER_HIT)
        assertEquals(BattleEngine.HAND_SIZE, e.hand.size)
    }

    @Test fun rarerTeamsDrawRarerCards() {
        fun legendaryShare(best: Rarity): Double {
            val r = Random(9)
            return (1..4000).count { SkillCard.draw(best, r).rarity >= Rarity.EPIC } / 4000.0
        }
        assertTrue(legendaryShare(Rarity.LEGENDARY) > legendaryShare(Rarity.COMMON) * 2)
    }

    @Test fun everyRarityHasItsOwnTrait() {
        assertEquals(Rarity.entries.size, Rarity.entries.map { it.trait }.toSet().size)
    }

    @Test fun gritSurvivesOneKnockout() {
        val grit = Dex.all.first { it.rarity == Rarity.COMMON }
        val e = BattleEngine(listOf(Stats(grit.id, 1, 0, 0, 0)), raid("zunna", 3), Random(3), 0L)
        var t = 0L
        var saved = false
        while (!e.finished && t < 120_000) {
            e.tick(t)
            if (e.events.any { it == BattleEngine.Event.TraitTriggered(Trait.GRIT) }) saved = true
            e.events.clear(); t += 50
        }
        assertTrue(saved)
    }

    @Test fun foesSometimesEvadeButNeverWhileWindingUp() {
        val e = engine(teamLevel = 1, challenge = raid("zunna", 3))
        var t = 0L
        var misses = 0
        repeat(200) {
            e.fast(t)
            misses += e.events.count { it == BattleEngine.Event.PlayerMissed }
            e.events.clear()
            t += BattleEngine.FAST_COOLDOWN_MS
        }
        assertTrue("some quick attacks should miss", misses in 1..40)
        val fresh = engine(teamLevel = 1, challenge = raid("zunna", 3))
        t = 0L
        while (fresh.incomingAt == null) { fresh.tick(t); fresh.events.clear(); t += 50 }
        assertEquals(0.0, fresh.evadeChance(t), 0.0)
    }

    @Test fun trainingIsRepeatableAndRewardsLessThanRivals() {
        val training = Challenge.training(10, Random(1))
        assertEquals(0L, training.until)
        assertTrue(training.xp < Challenge("r", ChallengeKind.RIVAL, "", null, training.foes, 1, 1L).xp)
    }
}
class OdometerTest {
    private val start = Geo(-6.9, 107.6)

    @Test fun countsWalkingAndIgnoresJitterAndVehicles() {
        val o = Odometer()
        assertEquals(0.0, o.accept(start, 5f, 0), 0.0)
        assertEquals(0.0, o.accept(start.offset(1.0, 0.0), 5f, 1_000), 0.0)        // jitter
        assertEquals(20.0, o.accept(start.offset(20.0, 0.0), 5f, 15_000), .2)      // ~1.4 m/s walk
        assertEquals(0.0, o.accept(start.offset(140.0, 0.0), 5f, 16_000), 0.0)     // 120 m in 1 s
        assertEquals(0.0, o.accept(start.offset(160.0, 0.0), 80f, 30_000), 0.0)    // inaccurate fix
    }
}
