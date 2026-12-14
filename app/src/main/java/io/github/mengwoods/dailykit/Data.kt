package io.github.mengwoods.dailykit

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import org.json.*
import java.time.*
import java.time.temporal.TemporalAdjusters
import java.util.UUID

fun monday(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

@Entity
data class Entry(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val kind: String,
    val title: String = "",
    val body: String = "",
    val parent: String = "",
    val flag: Boolean = false, // pinned note/list, checked item or reminder
    val day: String = "",
    val start: String = "",
    val end: String = "",
    val created: Long = System.currentTimeMillis(),
    val updated: Long = created,
    val position: Int = 0,
    @ColumnInfo(defaultValue = "0") val color: Int = 0
)

@Dao
interface Entries {
    @Query("SELECT * FROM Entry WHERE id=:id") suspend fun find(id: String): Entry?
    @Query("SELECT * FROM Entry ORDER BY updated DESC")
    fun observe(): Flow<List<Entry>>
    @Upsert suspend fun put(vararg entries: Entry)
    @Query("DELETE FROM Entry WHERE id=:id OR parent=:id")
    suspend fun remove(id: String)
    @Query("DELETE FROM Entry WHERE parent=:id AND flag=1")
    suspend fun clearDone(id: String)
    @Query("DELETE FROM Entry")
    suspend fun clear()
    @Transaction suspend fun replace(rows: List<Entry>) {
        clear()
        put(*rows.toTypedArray())
    }
}

@Database(entities = [Entry::class], version = 2, exportSchema = false)
abstract class LocalDb : RoomDatabase() { abstract fun entries(): Entries }

val Context.settings by preferencesDataStore("settings")
val colorsMigration = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Entry ADD COLUMN color INTEGER NOT NULL DEFAULT 0")
    }
}

class Kit : Application() {
    val dao by lazy { Room.databaseBuilder(this, LocalDb::class.java, "dailykit.db").addMigrations(colorsMigration).build().entries() }
}

fun backup(rows: List<Entry>): String {
    val data = JSONArray()
    rows.forEach { e ->
        data.put(JSONObject().put("id", e.id).put("kind", e.kind).put("title", e.title)
            .put("body", e.body).put("parent", e.parent).put("flag", e.flag)
            .put("day", e.day).put("start", e.start).put("end", e.end)
            .put("created", e.created).put("updated", e.updated).put("position", e.position).put("color", e.color))
    }
    return JSONObject().put("dailykit", 1).put("entries", data).toString()
}

fun restore(raw: String): List<Entry> {
    val root = JSONObject(raw)
    require(root.getInt("dailykit") == 1)
    val data = root.getJSONArray("entries")
    val rows = List(data.length()) { i ->
        val o = data.getJSONObject(i)
        Entry(o.getString("id"), o.getString("kind"), o.getString("title"), o.getString("body"),
            o.getString("parent"), o.getBoolean("flag"), o.getString("day"), o.getString("start"),
            o.getString("end"), o.getLong("created"), o.getLong("updated"), o.getInt("position"), o.optInt("color", 0))
    }
    val byId = rows.associateBy { it.id }
    require(byId.size == rows.size)
    rows.forEach {
        UUID.fromString(it.id)
        require(it.kind in listOf("note", "event", "list", "item"))
        require(if (it.kind == "item") byId[it.parent]?.kind == "list" else it.parent.isEmpty())
        if (it.kind == "event") {
            LocalDate.parse(it.day)
            require(if (it.start.isEmpty()) it.end.isEmpty() else LocalTime.parse(it.start) < LocalTime.parse(it.end))
        }
    }
    return rows
}
