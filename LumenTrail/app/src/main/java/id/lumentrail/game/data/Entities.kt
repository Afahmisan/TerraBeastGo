package id.lumentrail.game.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import id.lumentrail.game.domain.Dex
import id.lumentrail.game.domain.Stats

const val DEFAULT_LAT = -6.90249
const val DEFAULT_LON = 107.61872

@Entity(tableName = "player")
data class PlayerEntity(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val avatar: String,
    val xp: Int = 0,
    val dust: Int = 500,
    val meters: Double = 0.0,
    val caught: Int = 0,
    val battlesWon: Int = 0,
    val spins: Int = 0,
    val hatched: Int = 0,
    val buddyId: String? = null,
    val buddyMeters: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "monsters")
data class MonsterEntity(
    @PrimaryKey val id: String,
    val speciesId: String,
    val nickname: String? = null,
    val level: Int,
    val ivAtk: Int,
    val ivDef: Int,
    val ivSta: Int,
    val shiny: Boolean = false,
    val favorite: Boolean = false,
    val caughtAt: Long = System.currentTimeMillis()
) {
    val stats get() = Stats(speciesId, level, ivAtk, ivDef, ivSta)
    val species get() = Dex[speciesId]
    val displayName get() = nickname?.takeIf { it.isNotBlank() } ?: species.name
}

@Entity(tableName = "items")
data class ItemEntity(@PrimaryKey val item: String, val count: Int)

@Entity(tableName = "candies")
data class CandyEntity(@PrimaryKey val family: String, val count: Int)

@Entity(tableName = "dex")
data class DexEntity(@PrimaryKey val speciesId: String, val caught: Int = 0)

@Entity(tableName = "eggs")
data class EggEntity(@PrimaryKey val id: String, val km: Int, val walked: Double = 0.0, val obtainedAt: Long = System.currentTimeMillis()) {
    val ready get() = walked >= km
}

@Entity(tableName = "quests")
data class QuestEntity(
    @PrimaryKey val id: String,
    val day: String,
    val type: String,
    val element: String?,
    val goal: Int,
    val progress: Int = 0,
    val reward: String,
    val rewardCount: Int,
    val claimed: Boolean = false
) {
    val complete get() = progress >= goal
}

/** Resolved spawns, shrine cooldowns and defeated arenas share one table keyed by world id. */
@Entity(tableName = "cooldowns")
data class CooldownEntity(@PrimaryKey val id: String, val until: Long)

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val music: Boolean = true,
    val sound: Boolean = true,
    val vibration: Boolean = true,
    val virtualWalk: Boolean = false,
    val arMode: Boolean = false,
    val virtualLat: Double = DEFAULT_LAT,
    val virtualLon: Double = DEFAULT_LON
)
