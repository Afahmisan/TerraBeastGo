package id.lumentrail.game.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM player WHERE id = 1") fun observePlayer(): Flow<PlayerEntity?>
    @Query("SELECT * FROM monsters ORDER BY caughtAt DESC") fun observeMonsters(): Flow<List<MonsterEntity>>
    @Query("SELECT * FROM items") fun observeItems(): Flow<List<ItemEntity>>
    @Query("SELECT * FROM candies") fun observeCandies(): Flow<List<CandyEntity>>
    @Query("SELECT * FROM dex") fun observeDex(): Flow<List<DexEntity>>
    @Query("SELECT * FROM eggs ORDER BY obtainedAt") fun observeEggs(): Flow<List<EggEntity>>
    @Query("SELECT * FROM quests ORDER BY id") fun observeQuests(): Flow<List<QuestEntity>>
    @Query("SELECT * FROM cooldowns") fun observeCooldowns(): Flow<List<CooldownEntity>>
    @Query("SELECT * FROM settings WHERE id = 1") fun observeSettings(): Flow<SettingsEntity?>

    @Query("SELECT * FROM player WHERE id = 1") suspend fun player(): PlayerEntity?
    @Query("SELECT * FROM monsters WHERE id = :id") suspend fun monster(id: String): MonsterEntity?
    @Query("SELECT COUNT(*) FROM monsters") suspend fun monsterCount(): Int
    @Query("SELECT COUNT(*) FROM dex WHERE caught > 0") suspend fun caughtSpecies(): Int
    @Query("SELECT count FROM items WHERE item = :item") suspend fun itemCount(item: String): Int?
    @Query("SELECT count FROM candies WHERE family = :family") suspend fun candy(family: String): Int?
    @Query("SELECT * FROM dex WHERE speciesId = :id") suspend fun dex(id: String): DexEntity?
    @Query("SELECT * FROM eggs ORDER BY obtainedAt") suspend fun eggs(): List<EggEntity>
    @Query("SELECT * FROM eggs WHERE id = :id") suspend fun egg(id: String): EggEntity?
    @Query("SELECT * FROM quests WHERE day = :day") suspend fun quests(day: String): List<QuestEntity>
    @Query("SELECT * FROM quests WHERE id = :id") suspend fun quest(id: String): QuestEntity?
    @Query("SELECT until FROM cooldowns WHERE id = :id") suspend fun cooldown(id: String): Long?
    @Query("SELECT * FROM settings WHERE id = 1") suspend fun settings(): SettingsEntity?

    @Upsert suspend fun upsert(player: PlayerEntity)
    @Upsert suspend fun upsert(monster: MonsterEntity)
    @Upsert suspend fun upsert(item: ItemEntity)
    @Upsert suspend fun upsert(candy: CandyEntity)
    @Upsert suspend fun upsert(dex: DexEntity)
    @Upsert suspend fun upsert(egg: EggEntity)
    @Upsert suspend fun upsert(quest: QuestEntity)
    @Upsert suspend fun upsert(cooldown: CooldownEntity)
    @Upsert suspend fun upsert(settings: SettingsEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIfMissing(dex: DexEntity)

    @Query("DELETE FROM monsters WHERE id = :id") suspend fun deleteMonster(id: String)
    @Query("DELETE FROM eggs WHERE id = :id") suspend fun deleteEgg(id: String)
    @Query("DELETE FROM quests WHERE day != :day") suspend fun deleteQuestsExcept(day: String)
    @Query("DELETE FROM cooldowns WHERE until < :now") suspend fun deleteExpiredCooldowns(now: Long)
}
