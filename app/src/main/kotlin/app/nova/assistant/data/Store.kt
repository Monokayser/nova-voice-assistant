package app.nova.assistant.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek

data class Note(val id: Long, val text: String)
/** With [days], it comes back on each of them at the same time. */
data class Reminder(val id: Long, val text: String, val at: Long, val days: Set<DayOfWeek> = emptySet())

/** A phrase of the user's own that runs several commands: "good night" → silent, alarm at 7. */
data class Routine(val id: Long, val phrase: String, val steps: List<String>)

/** Notes, reminders and routines, kept on the phone only. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("store", Context.MODE_PRIVATE)

    private inner class Shelf<T>(val name: String, val id: (T) -> Long, val write: (T) -> JSONObject, val read: (JSONObject) -> T) {
        val items = MutableStateFlow(load())

        private fun load(): List<T> = runCatching {
            val array = JSONArray(prefs.getString(name, "[]"))
            List(array.length()) { read(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        @Synchronized
        fun change(edit: (List<T>) -> List<T>) {
            val next = edit(items.value)
            prefs.edit().putString(name, JSONArray(next.map(write)).toString()).apply()
            items.value = next
        }

        fun remove(target: Long) = change { list -> list.filterNot { id(it) == target } }
    }

    private val noteShelf = Shelf("notes", Note::id,
        { JSONObject().put("id", it.id).put("text", it.text) },
        { Note(it.getLong("id"), it.getString("text")) })
    private val reminderShelf = Shelf("reminders", Reminder::id,
        { JSONObject().put("id", it.id).put("text", it.text).put("at", it.at).put("days", JSONArray(it.days.map { day -> day.value })) },
        { o -> Reminder(o.getLong("id"), o.getString("text"), o.getLong("at"), o.optJSONArray("days")?.let { a -> List(a.length()) { DayOfWeek.of(a.getInt(it)) }.toSet() }.orEmpty()) })
    private val routineShelf = Shelf("routines", Routine::id,
        { JSONObject().put("id", it.id).put("phrase", it.phrase).put("steps", JSONArray(it.steps)) },
        { o -> Routine(o.getLong("id"), o.getString("phrase"), o.getJSONArray("steps").let { a -> List(a.length()) { a.getString(it) } }) })

    val notes: StateFlow<List<Note>> = noteShelf.items
    val reminders: StateFlow<List<Reminder>> = reminderShelf.items
    val routines: StateFlow<List<Routine>> = routineShelf.items

    @Synchronized
    private fun nextId(): Long = (prefs.getLong("lastId", 0) + 1).also { prefs.edit().putLong("lastId", it).apply() }

    fun addNote(text: String) = Note(nextId(), text).also { n -> noteShelf.change { listOf(n) + it } }
    fun removeNote(id: Long) = noteShelf.remove(id)
    fun clearNotes() = noteShelf.change { emptyList() }

    fun addReminder(text: String, at: Long, days: Set<DayOfWeek> = emptySet()) =
        Reminder(nextId(), text, at, days).also { r -> reminderShelf.change { list -> (list + r).sortedBy { it.at } } }
    fun moveReminder(id: Long, at: Long) = reminderShelf.change { list -> list.map { if (it.id == id) it.copy(at = at) else it }.sortedBy { it.at } }
    fun removeReminder(id: Long) = reminderShelf.remove(id)

    fun saveRoutine(id: Long?, phrase: String, steps: List<String>) {
        val routine = Routine(id ?: nextId(), phrase, steps)
        routineShelf.change { list -> if (list.any { it.id == routine.id }) list.map { if (it.id == routine.id) routine else it } else list + routine }
    }
    fun removeRoutine(id: Long) = routineShelf.remove(id)
}
