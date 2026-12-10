package id.lumentrail.game.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PlayerEntity::class, MonsterEntity::class, ItemEntity::class, CandyEntity::class, DexEntity::class,
        EggEntity::class, QuestEntity::class, CooldownEntity::class, SettingsEntity::class],
    version = 1, exportSchema = true
)
abstract class GameDatabase : RoomDatabase() {
    abstract fun dao(): GameDao

    companion object {
        @Volatile private var instance: GameDatabase? = null
        @Volatile private var openSlot: String? = null

        /**
         * The database of the active save. Switching saves recreates the activity, so a stale instance
         * is left open for the old screens to finish with and is never handed out again.
         */
        fun get(context: Context): GameDatabase {
            val slot = SaveSlots.active(context)
            instance?.takeIf { openSlot == slot }?.let { return it }
            return synchronized(this) {
                instance?.takeIf { openSlot == slot } ?: Room.databaseBuilder(
                    context.applicationContext, GameDatabase::class.java, SaveSlots.fileName(slot)
                ).build().also { instance = it; openSlot = slot }
            }
        }
    }
}
