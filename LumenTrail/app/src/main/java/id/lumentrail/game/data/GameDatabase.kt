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
        // A new file name: saves from the previous TerraBeast build are left untouched rather than migrated.
        private const val NAME = "terrabeast_go.db"
        @Volatile private var instance: GameDatabase? = null
        fun get(context: Context): GameDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, GameDatabase::class.java, NAME).build().also { instance = it }
        }
    }
}
