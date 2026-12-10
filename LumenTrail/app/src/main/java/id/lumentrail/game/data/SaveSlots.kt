package id.lumentrail.game.data

import android.content.Context
import androidx.room.Room
import id.lumentrail.game.domain.Rules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One save game: its own database file, named by the player. */
data class SaveSlot(val id: String, val name: String)

/** What a save card shows without loading the game. */
data class SaveSummary(val trainer: String, val level: Int, val beasts: Int, val species: Int)

data class SaveCard(val slot: SaveSlot, val active: Boolean, val summary: SaveSummary?)

/**
 * Save game list (create, read, rename, delete). The list lives in SharedPreferences; the active id
 * decides which database [GameDatabase] opens. The first slot keeps the file of the older single save.
 */
object SaveSlots {
    const val MAIN = "main"
    private const val PREFS = "lumentrail_saves"
    private const val KEY_SLOTS = "slots"
    private const val KEY_ACTIVE = "active"
    const val MAX_NAME = 24

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun fileName(id: String) = if (id == MAIN) "terrabeast_go.db" else "save_$id.db"

    /** Every save, oldest first. There is always at least one. */
    @Synchronized
    fun all(context: Context): List<SaveSlot> {
        val raw = prefs(context).getString(KEY_SLOTS, null)
        if (raw != null) {
            val array = JSONArray(raw)
            if (array.length() > 0) return List(array.length()) { i ->
                array.getJSONObject(i).let { SaveSlot(it.getString("id"), it.getString("name")) }
            }
        }
        return listOf(SaveSlot(MAIN, "Save 1")).also { write(context, it) }
    }

    @Synchronized
    fun active(context: Context): String {
        val slots = all(context)
        val stored = prefs(context).getString(KEY_ACTIVE, null)
        return if (slots.any { it.id == stored }) stored!! else slots.first().id
    }

    @Synchronized
    fun setActive(context: Context, id: String) {
        prefs(context).edit().putString(KEY_ACTIVE, id).apply()
    }

    /** Creates a save and makes it the active one. */
    @Synchronized
    fun create(context: Context, name: String): SaveSlot {
        val slots = all(context)
        val slot = SaveSlot(UUID.randomUUID().toString().take(8), clean(name) ?: "Save ${slots.size + 1}")
        write(context, slots + slot)
        setActive(context, slot.id)
        return slot
    }

    @Synchronized
    fun rename(context: Context, id: String, name: String) {
        write(context, all(context).map { if (it.id == id) it.copy(name = clean(name) ?: it.name) else it })
    }

    /** Deletes a save and its database. Deleting the last one starts a fresh "Save 1". */
    @Synchronized
    fun delete(context: Context, id: String) {
        val wasActive = active(context) == id
        val remaining = all(context).filterNot { it.id == id }
        val next = remaining.ifEmpty { listOf(SaveSlot(UUID.randomUUID().toString().take(8), "Save 1")) }
        write(context, next)
        if (wasActive) setActive(context, next.first().id)
        context.applicationContext.deleteDatabase(fileName(id))
    }

    /** Reads the trainer summary of a save without opening it in the game. Null for an empty save. */
    suspend fun summary(context: Context, id: String): SaveSummary? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (!app.getDatabasePath(fileName(id)).exists()) return@withContext null
        val db = Room.databaseBuilder(app, GameDatabase::class.java, fileName(id)).build()
        try {
            val dao = db.dao()
            val player = dao.player() ?: return@withContext null
            SaveSummary(player.name, Rules.levelForXp(player.xp), dao.monsterCount(), dao.caughtSpecies())
        } finally {
            db.close()
        }
    }

    private fun clean(name: String): String? = name.trim().take(MAX_NAME).ifBlank { null }

    private fun write(context: Context, slots: List<SaveSlot>) {
        val array = JSONArray()
        slots.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name)) }
        prefs(context).edit().putString(KEY_SLOTS, array.toString()).apply()
    }
}
