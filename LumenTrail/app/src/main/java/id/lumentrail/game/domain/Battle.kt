package id.lumentrail.game.domain

import kotlin.random.Random

enum class ChallengeKind { RAID, RIVAL, TRAINING }

/**
 * Everything a battle needs to know about its opponent, whichever way it started:
 * an arena raid boss, a rival trainer met on the map, or a training match with the professor.
 */
data class Challenge(
    val id: String,
    val kind: ChallengeKind,
    val title: String,
    val trainer: Trainer?,
    val foes: List<Stats>,
    val tier: Int,
    /** Cooldown end once won; 0 means the challenge can be repeated. */
    val until: Long
) {
    val hpMultiplier: Double get() = when (kind) {
        ChallengeKind.RAID -> when (tier) { 1 -> 3.0; 2 -> 5.0; else -> 7.0 }
        ChallengeKind.RIVAL -> 1.5 + tier * .5
        ChallengeKind.TRAINING -> 1.5
    }
    /** Pause between enemy attacks: bosses are slow and heavy, trainers quick. */
    val tempoMs: LongRange get() = when (kind) {
        ChallengeKind.RAID -> 1_500L..2_500L
        ChallengeKind.RIVAL -> 900L..1_600L
        ChallengeKind.TRAINING -> 1_300L..2_200L
    }
    val durationMs: Long get() = if (kind == ChallengeKind.RAID) 100_000L else 120_000L

    val xp get() = when (kind) { ChallengeKind.RAID -> 1_000 * tier + 500; ChallengeKind.RIVAL -> 400 + 300 * tier; ChallengeKind.TRAINING -> 200 }
    val dust get() = when (kind) { ChallengeKind.RAID -> 500 * tier; ChallengeKind.RIVAL -> 300 + 200 * tier; ChallengeKind.TRAINING -> 100 }
    val items: Map<Item, Int> get() = when (kind) {
        ChallengeKind.RAID -> when (tier) {
            1 -> mapOf(Item.ORB to 8, Item.BERRY to 2, Item.POTION to 2)
            2 -> mapOf(Item.GREAT_ORB to 6, Item.BERRY to 3, Item.GOLDEN_BERRY to 1, Item.POTION to 3)
            else -> mapOf(Item.ULTRA_ORB to 6, Item.GOLDEN_BERRY to 2, Item.BERRY to 3, Item.POTION to 4)
        }
        ChallengeKind.RIVAL -> when (tier) {
            1 -> mapOf(Item.ORB to 5, Item.BERRY to 2, Item.POTION to 1)
            2 -> mapOf(Item.GREAT_ORB to 4, Item.BERRY to 2, Item.POTION to 2)
            else -> mapOf(Item.ULTRA_ORB to 3, Item.GOLDEN_BERRY to 1, Item.POTION to 3)
        }
        ChallengeKind.TRAINING -> emptyMap()
    }

    companion object {
        fun raid(arena: Arena, trainerLevel: Int) = Challenge(arena.id, ChallengeKind.RAID, "Arena Boss", null,
            listOf(arena.bossStats(trainerLevel)), arena.tier, arena.endsAt)

        fun rival(rival: Rival, trainerLevel: Int) = Challenge(rival.id, ChallengeKind.RIVAL, rival.trainer.title, rival.trainer,
            rival.team(trainerLevel), rival.tier, rival.endsAt)

        /** The professor fields beasts close to your own level, any time, for a little XP. */
        fun training(trainerLevel: Int, random: Random): Challenge {
            val pool = Dex.all.filter { it.rarity <= Rarity.UNCOMMON }.shuffled(random).take(3)
            val foes = pool.map { s ->
                val (a, d, h) = Rules.randomIvs(random, 5)
                Stats(s.id, (trainerLevel + random.nextInt(-1, 2)).coerceIn(1, Rules.MAX_LEVEL), a, d, h)
            }
            return Challenge("training:${random.nextLong()}", ChallengeKind.TRAINING, "Training", Trainers.professor, foes, 1, 0L)
        }
    }
}

/** Side effect of a charged move, one per element. */
enum class Effect(val label: String, val hint: String) {
    BURN("BURN", "Burns the foe over time"),
    SOAK("SOAKED", "Soaked foes hit softer"),
    DRAIN("DRAIN", "Heals you for part of the damage"),
    PARALYZE("PARALYZED", "Delays the foe's next attack"),
    SHATTER("ARMOR BREAK", "The foe takes extra damage"),
    FREEZE("FROZEN", "Cancels the foe's attack and freezes it"),
    SWIFT("SWIFT", "Your quick attacks speed up"),
    CURSE("CURSED", "Steals energy and weakens the foe");

    companion object {
        fun of(element: Element) = when (element) {
            Element.FIRE -> BURN; Element.WATER -> SOAK; Element.NATURE -> DRAIN; Element.ELECTRIC -> PARALYZE
            Element.EARTH -> SHATTER; Element.FROST -> FREEZE; Element.SKY -> SWIFT; Element.SHADOW -> CURSE
        }
    }
}

/**
 * Real-time battle: your team of up to three against one or more foes. The UI calls [tick] every
 * frame and [fast]/[charged]/[dodge]/[switchTo]/[usePotion] on input, then drains [events] to animate.
 * All timing uses the caller's clock, so tests can drive it.
 *
 * Depth on top of tap-to-attack: combos reward unbroken offence, a perfectly timed dodge counters,
 * charged moves apply an element status, rival trainers shield charged moves and raid bosses enrage.
 */
/**
 * Skill cards break up the tap-and-dodge rhythm. A battle deals a hand of [BattleEngine.HAND_SIZE];
 * playing one spends card power (earned over time, by landing hits and by perfect dodges) and
 * draws a replacement. Rarer cards cost more and swing harder, and a team of rarer beasts draws
 * rarer cards more often.
 */
enum class SkillCard(val label: String, val rarity: Rarity, val cost: Int, val description: String) {
    GUARD("Guard Up", Rarity.COMMON, 25, "Halves the next hit you take"),
    DOUBLE_JAB("Double Jab", Rarity.COMMON, 30, "Two instant quick hits"),
    FOCUS("Focus", Rarity.UNCOMMON, 35, "+40 energy for your special"),
    MEND("Mend", Rarity.UNCOMMON, 40, "Heals 30% HP"),
    TIME_WARP("Time Warp", Rarity.RARE, 50, "Cancels the foe's attack and stalls it"),
    MIRROR("Mirror", Rarity.RARE, 55, "Reflects the next hit back at the foe"),
    METEOR("Meteor", Rarity.EPIC, 70, "A huge hit that ignores shields"),
    RALLY("Rally", Rarity.EPIC, 65, "Heals the whole team 25% and fills energy"),
    ULTIMA("Ultima", Rarity.LEGENDARY, 90, "Massive hit, burns and breaks armor");

    companion object {
        private val drawWeight = mapOf(Rarity.COMMON to 50.0, Rarity.UNCOMMON to 28.0, Rarity.RARE to 14.0,
            Rarity.EPIC to 6.0, Rarity.LEGENDARY to 2.0)

        /** Cards more than one tier above your rarest beast are much harder to draw. */
        fun draw(best: Rarity, random: Random): SkillCard {
            val weights = entries.map { c -> drawWeight.getValue(c.rarity) * (if (c.rarity.ordinal <= best.ordinal + 1) 1.0 else .3) }
            var roll = random.nextDouble() * weights.sum()
            entries.forEachIndexed { i, c -> roll -= weights[i]; if (roll <= 0) return c }
            return entries.first()
        }
    }
}

class BattleEngine(team: List<Stats>, val challenge: Challenge, private val random: Random, start: Long) {
    class Fighter(val stats: Stats, val maxHp: Int) {
        var hp = maxHp
        var energy = 0
        var gritUsed = false
        val alive get() = hp > 0
        val trait get() = stats.species.rarity.trait
    }

    sealed interface Event {
        data class PlayerHit(val damage: Int, val charged: Boolean, val effectiveness: Double,
                             val critical: Boolean = false, val combo: Int = 0, val counter: Boolean = false,
                             val skill: SkillCard? = null) : Event
        data class CardPlayed(val card: SkillCard) : Event
        /** A Mirror card bounced the foe's attack back. */
        data class Reflected(val damage: Int) : Event
        data class EnemyHit(val damage: Int, val charged: Boolean, val dodged: Boolean, val effectiveness: Double,
                            val perfect: Boolean = false) : Event
        data class Telegraph(val charged: Boolean) : Event
        /** The foe sidestepped a quick attack. */
        data object PlayerMissed : Event
        data class Fainted(val fighter: Int) : Event
        data class SwitchIn(val fighter: Int, val forced: Boolean) : Event
        data class FoeFainted(val foe: Int) : Event
        data class FoeSwitchIn(val foe: Int) : Event
        data class StatusApplied(val effect: Effect) : Event
        data class StatusTick(val damage: Int) : Event
        data class Healed(val amount: Int, val passive: Boolean = false) : Event
        /** A rarity skill visibly kicked in (Grit saves, Overdrive specials, Keen Eye crits). */
        data class TraitTriggered(val trait: Trait) : Event
        data object Shielded : Event
        data object Enraged : Event
        data class Finished(val won: Boolean) : Event
    }

    val fighters = team.map { Fighter(it, it.maxHp) }
    val foes = challenge.foes.map { Fighter(it, (it.maxHp * challenge.hpMultiplier).toInt()) }
    var active = 0; private set
    var foeActive = 0; private set
    val endsAt = start + challenge.durationMs
    var won: Boolean? = null; private set
    val events = ArrayDeque<Event>()

    private var lastFast = 0L
    private var nextRegenAt = start + 1_000L
    private var enemyAttacks = 0
    private var nextAttackAt = start + 2_000L
    var switchReadyAt = start; private set
    /** When non-null, an enemy attack is wound up and lands at this time. */
    var incomingAt: Long? = null; private set
    var incomingCharged = false; private set
    private var dodgedAt: Long? = null
    var dodgeReadyAt = start; private set
    var dodges = 0; private set
    var perfectDodges = 0; private set
    var damageTaken = 0; private set

    /** Consecutive hits since you last took real damage. */
    var combo = 0; private set
    /** Charged moves the rival can still block. */
    var shields = if (challenge.kind == ChallengeKind.RIVAL) (challenge.tier + 1) / 2 else 0; private set
    var potionReadyAt = start; private set
    var enraged = false; private set

    private val bestRarity = team.maxOf { it.species.rarity }
    val hand = MutableList(HAND_SIZE) { SkillCard.draw(bestRarity, random) }
    var cardPower = 20; private set
    private var nextPowerAt = start + 1_000L
    private var guarded = false
    var mirrored = false; private set

    // Status timers, all on the caller's clock.
    var burnUntil = 0L; private set
    private var nextBurnAt = 0L
    var soakUntil = 0L; private set
    var shatterUntil = 0L; private set
    var swiftUntil = 0L; private set
    var frozenUntil = 0L; private set

    val finished get() = won != null
    val activeFighter get() = fighters[active]
    val activeFoe get() = foes[foeActive]
    val energy get() = activeFighter.energy
    val foesLeft get() = foes.count { it.alive }
    val comboMultiplier get() = 1.0 + combo.coerceAtMost(MAX_COMBO) * .025

    fun fastCooldown(now: Long) = if (now < swiftUntil) FAST_COOLDOWN_MS / 2 else FAST_COOLDOWN_MS

    /** Active foe statuses, for the HUD. */
    fun foeStatuses(now: Long): List<Effect> = buildList {
        if (now < burnUntil) add(Effect.BURN)
        if (now < soakUntil) add(Effect.SOAK)
        if (now < shatterUntil) add(Effect.SHATTER)
        if (now < frozenUntil) add(Effect.FREEZE)
    }

    fun fast(now: Long): Boolean {
        if (finished || now - lastFast < fastCooldown(now)) return false
        lastFast = now
        val gain = if (activeFighter.trait == Trait.QUICK_CHARGE) FAST_ENERGY * 3 / 2 else FAST_ENERGY
        activeFighter.energy = (activeFighter.energy + gain).coerceAtMost(100)
        if (activeFighter.trait != Trait.KEEN_EYE && random.nextDouble() < evadeChance(now)) { events += Event.PlayerMissed; return true }
        hitFoe(FAST_POWER, charged = false, now)
        return true
    }

    /**
     * How likely the foe is to sidestep a quick attack. A foe that is winding up or frozen is
     * committed and can't dodge, so attacking into a telegraph always lands.
     */
    fun evadeChance(now: Long): Double {
        if (incomingAt != null || now < frozenUntil) return 0.0
        val base = when (challenge.kind) {
            ChallengeKind.TRAINING -> .06
            ChallengeKind.RIVAL -> .08 + challenge.tier * .02
            ChallengeKind.RAID -> .05
        }
        return base + if (enraged) .05 else 0.0
    }

    fun charged(now: Long): Boolean {
        if (finished || activeFighter.energy < 100) return false
        activeFighter.energy = 0
        lastFast = now
        if (shields > 0) {
            // Rivals guard against the first charged moves; the shield still costs them a beat.
            shields--
            events += Event.Shielded
            nextAttackAt = maxOf(nextAttackAt, now + 600L)
            return true
        }
        hitFoe(CHARGED_POWER, charged = true, now)
        if (!finished && activeFoe.alive) applyStatus(Effect.of(activeFighter.stats.species.element), now)
        return true
    }

    /** Dodging only helps while an attack is winding up; the last [PERFECT_WINDOW_MS] counts as perfect. */
    fun dodge(now: Long): Boolean {
        val landing = incomingAt ?: return false
        if (finished || now > landing || dodgedAt != null || now < dodgeReadyAt) return false
        dodgedAt = now
        dodgeReadyAt = now + DODGE_COOLDOWN_MS
        dodges++
        return true
    }

    fun canUsePotion(now: Long) = !finished && activeFighter.alive && activeFighter.hp < activeFighter.maxHp && now >= potionReadyAt

    /** The caller spends a saved Potion before applying its heal. */
    fun usePotion(now: Long): Boolean {
        if (!canUsePotion(now)) return false
        val f = activeFighter
        val amount = (f.maxHp / 2).coerceAtMost(f.maxHp - f.hp)
        f.hp += amount
        potionReadyAt = now + POTION_COOLDOWN_MS
        events += Event.Healed(amount)
        return true
    }

    private fun gainCardPower(amount: Int) { cardPower = (cardPower + amount).coerceAtMost(100) }

    fun canPlay(index: Int) = !finished && hand.getOrNull(index)?.let { cardPower >= it.cost } == true

    fun playCard(index: Int, now: Long): Boolean {
        if (!canPlay(index)) return false
        val card = hand[index]
        cardPower -= card.cost
        hand[index] = SkillCard.draw(bestRarity, random)
        events += Event.CardPlayed(card)
        val me = activeFighter
        when (card) {
            SkillCard.GUARD -> guarded = true
            SkillCard.DOUBLE_JAB -> { hitFoe(FAST_POWER, false, now, skill = card); if (!finished) hitFoe(FAST_POWER, false, now, skill = card) }
            SkillCard.FOCUS -> me.energy = (me.energy + 40).coerceAtMost(100)
            SkillCard.MEND -> heal(me, me.maxHp * 3 / 10)
            SkillCard.TIME_WARP -> { incomingAt = null; dodgedAt = null; nextAttackAt = now + 3_000L }
            SkillCard.MIRROR -> mirrored = true
            SkillCard.METEOR -> hitFoe(METEOR_POWER, true, now, skill = card)
            SkillCard.RALLY -> {
                fighters.filter { it.alive }.forEach { heal(it, it.maxHp / 4) }
                me.energy = 100
            }
            SkillCard.ULTIMA -> {
                hitFoe(ULTIMA_POWER, true, now, skill = card)
                if (!finished && activeFoe.alive) { applyStatus(Effect.BURN, now); applyStatus(Effect.SHATTER, now) }
            }
        }
        return true
    }

    private fun heal(f: Fighter, amount: Int) {
        val gained = amount.coerceAtMost(f.maxHp - f.hp)
        if (gained <= 0) return
        f.hp += gained
        if (f === activeFighter) events += Event.Healed(gained)
    }

    fun canSwitch(index: Int, now: Long) =
        !finished && index != active && fighters.getOrNull(index)?.alive == true && now >= switchReadyAt

    /** Swap in another team member to play type matchups; a cooldown stops endless swapping. */
    fun switchTo(index: Int, now: Long): Boolean {
        if (!canSwitch(index, now)) return false
        active = index
        switchReadyAt = now + SWITCH_COOLDOWN_MS
        events += Event.SwitchIn(index, forced = false)
        return true
    }

    fun tick(now: Long) {
        if (finished) return
        if (now >= endsAt) { finish(false); return }
        tickBurn(now)
        tickAura(now)
        if (now >= nextPowerAt) { nextPowerAt = now + 1_000L; gainCardPower(CARD_POWER_PER_SEC) }
        if (finished) return
        val landing = incomingAt
        if (landing == null && now >= nextAttackAt && now >= frozenUntil) {
            enemyAttacks++
            incomingCharged = enemyAttacks % (if (enraged) 3 else 4) == 0
            incomingAt = now + if (incomingCharged) 1_100L else 750L
            dodgedAt = null
            events += Event.Telegraph(incomingCharged)
        } else if (landing != null && now >= landing) {
            landEnemyAttack(now)
        }
    }

    private fun landEnemyAttack(now: Long) {
        val fighter = activeFighter
        val foe = activeFoe.stats
        val power = (if (incomingCharged) ENEMY_CHARGED_POWER else ENEMY_FAST_POWER) * (if (enraged) 1.3 else 1.0)
        var damage = Rules.damage(power.toInt(), foe, fighter.stats)
        if (now < soakUntil) damage = (damage * .7).toInt().coerceAtLeast(1)
        if (fighter.trait == Trait.MYTHIC_AURA) damage = (damage * .8).toInt().coerceAtLeast(1)
        if (mirrored) {
            // The whole hit bounces back; the beast takes nothing.
            mirrored = false
            val back = damage
            damage = 0
            val foeFighter = activeFoe
            foeFighter.hp = (foeFighter.hp - back).coerceAtLeast(1)
            events += Event.Reflected(back)
        } else if (guarded && dodgedAt == null) {
            guarded = false
            damage = (damage / 2).coerceAtLeast(1)
        }
        val dodge = dodgedAt
        val perfect = dodge != null && (incomingAt ?: now) - dodge <= PERFECT_WINDOW_MS
        when {
            perfect -> damage = 0
            dodge != null -> damage = (damage / 5).coerceAtLeast(1)
        }
        if (damage >= fighter.hp && fighter.hp > 1 && fighter.trait == Trait.GRIT && !fighter.gritUsed) {
            fighter.gritUsed = true
            damage = fighter.hp - 1
            events += Event.TraitTriggered(Trait.GRIT)
        }
        fighter.hp = (fighter.hp - damage).coerceAtLeast(0)
        damageTaken += damage
        if (perfect) perfectDodges++
        events += Event.EnemyHit(damage, incomingCharged, dodge != null, foe.species.element.against(fighter.stats.species.element), perfect)
        if (dodge == null) combo = 0
        incomingAt = null
        dodgedAt = null
        val tempo = challenge.tempoMs.first + random.nextLong(challenge.tempoMs.last - challenge.tempoMs.first + 1)
        nextAttackAt = now + if (enraged) (tempo * .6).toLong() else tempo
        if (perfect) {
            // A perfect dodge opens the foe up for a free counter.
            fighter.energy = (fighter.energy + PERFECT_ENERGY).coerceAtMost(100)
            gainCardPower(CARD_POWER_PERFECT)
            hitFoe(FAST_POWER * 2, charged = false, now, counter = true)
            return
        }
        if (!fighter.alive) {
            events += Event.Fainted(active)
            combo = 0
            val next = fighters.indexOfFirst { it.alive }
            if (next < 0) finish(false) else { active = next; events += Event.SwitchIn(next, forced = true) }
        }
    }

    private fun tickAura(now: Long) {
        if (now < nextRegenAt) return
        nextRegenAt = now + 1_000L
        val f = activeFighter
        if (f.trait != Trait.MYTHIC_AURA || !f.alive || f.hp >= f.maxHp) return
        val heal = (f.maxHp * AURA_REGEN).toInt().coerceAtLeast(1).coerceAtMost(f.maxHp - f.hp)
        f.hp += heal
        events += Event.Healed(heal, passive = true)
    }

    private fun tickBurn(now: Long) {
        if (now >= burnUntil || now < nextBurnAt) return
        nextBurnAt = now + 1_000L
        val foe = activeFoe
        val damage = (foe.maxHp * .03).toInt().coerceAtLeast(1)
        foe.hp = (foe.hp - damage).coerceAtLeast(1) // burns never knock out on their own
        events += Event.StatusTick(damage)
    }

    private fun applyStatus(effect: Effect, now: Long) {
        when (effect) {
            Effect.BURN -> { burnUntil = now + 5_000L; nextBurnAt = now + 1_000L }
            Effect.SOAK -> soakUntil = now + 6_000L
            Effect.DRAIN -> Unit // applied as part of the hit
            Effect.PARALYZE -> nextAttackAt = maxOf(nextAttackAt, now) + 1_500L
            Effect.SHATTER -> shatterUntil = now + 6_000L
            Effect.FREEZE -> { incomingAt = null; dodgedAt = null; frozenUntil = now + 2_000L }
            Effect.SWIFT -> swiftUntil = now + 5_000L
            Effect.CURSE -> { activeFighter.energy = (activeFighter.energy + 30).coerceAtMost(100); soakUntil = now + 4_000L }
        }
        events += Event.StatusApplied(effect)
    }

    private fun hitFoe(power: Int, charged: Boolean, now: Long, counter: Boolean = false, skill: SkillCard? = null) {
        val attacker = activeFighter
        val foe = activeFoe
        val keen = attacker.trait == Trait.KEEN_EYE
        val critical = random.nextDouble() < if (keen) KEEN_CRIT_CHANCE else CRIT_CHANCE
        var damage = Rules.damage(power, attacker.stats, foe.stats) * comboMultiplier
        if (critical) damage *= 1.5
        if (charged && skill == null && attacker.trait == Trait.OVERDRIVE) { damage *= OVERDRIVE_BONUS; events += Event.TraitTriggered(Trait.OVERDRIVE) }
        if (critical && keen) events += Event.TraitTriggered(Trait.KEEN_EYE)
        if (now < shatterUntil) damage *= 1.25
        val dealt = damage.toInt().coerceAtLeast(1)
        foe.hp = (foe.hp - dealt).coerceAtLeast(0)
        combo++
        gainCardPower(CARD_POWER_PER_HIT)
        events += Event.PlayerHit(dealt, charged, attacker.stats.species.element.against(foe.stats.species.element), critical, combo, counter, skill)
        if (charged && skill == null && attacker.stats.species.element == Element.NATURE) {
            val heal = (dealt / 4).coerceAtMost(attacker.maxHp - attacker.hp)
            if (heal > 0) { attacker.hp += heal; events += Event.Healed(heal) }
        }
        if (!enraged && challenge.kind == ChallengeKind.RAID && foe.alive && foe.hp < foe.maxHp * .3) {
            enraged = true
            events += Event.Enraged
        }
        if (foe.alive) return
        events += Event.FoeFainted(foeActive)
        burnUntil = 0; soakUntil = 0; shatterUntil = 0; frozenUntil = 0
        val next = foes.indexOfFirst { it.alive }
        if (next < 0) { finish(true); return }
        // The next foe needs a moment to step in, so a knockout also cancels its wind-up.
        foeActive = next
        incomingAt = null
        dodgedAt = null
        nextAttackAt = now + FOE_SWITCH_PAUSE_MS
        events += Event.FoeSwitchIn(next)
    }

    private fun finish(victory: Boolean) {
        won = victory
        incomingAt = null
        events += Event.Finished(victory)
    }

    companion object {
        const val FAST_COOLDOWN_MS = 450L
        const val SWITCH_COOLDOWN_MS = 8_000L
        const val FOE_SWITCH_PAUSE_MS = 1_800L
        const val PERFECT_WINDOW_MS = 250L
        const val DODGE_COOLDOWN_MS = 900L
        const val POTION_COOLDOWN_MS = 12_000L
        const val FAST_POWER = 10
        const val FAST_ENERGY = 9
        const val PERFECT_ENERGY = 20
        const val CHARGED_POWER = 90
        const val ENEMY_FAST_POWER = 10
        const val ENEMY_CHARGED_POWER = 45
        const val CRIT_CHANCE = .08
        const val KEEN_CRIT_CHANCE = .2
        const val HAND_SIZE = 3
        const val CARD_POWER_PER_SEC = 3
        const val CARD_POWER_PER_HIT = 2
        const val CARD_POWER_PERFECT = 15
        const val METEOR_POWER = 120
        const val ULTIMA_POWER = 170
        const val OVERDRIVE_BONUS = 1.4
        const val AURA_REGEN = .02
        const val MAX_COMBO = 20
    }
}


/** Counts walked distance from location fixes, ignoring GPS jitter and vehicle-speed jumps. */
class Odometer(private val maxSpeed: Double = 12.0, private val maxJump: Double = 150.0) {
    private var last: Geo? = null
    private var lastTime = 0L

    fun accept(geo: Geo, accuracy: Float, timeMs: Long): Double {
        if (accuracy > 40f) return 0.0
        val previous = last
        if (previous == null) { last = geo; lastTime = timeMs; return 0.0 }
        val d = previous.distanceTo(geo)
        if (d < 3.0) return 0.0
        val seconds = ((timeMs - lastTime) / 1000.0).coerceAtLeast(.001)
        last = geo; lastTime = timeMs
        return if (d > maxJump || d / seconds > maxSpeed) 0.0 else d
    }

    fun reset() { last = null }
}
