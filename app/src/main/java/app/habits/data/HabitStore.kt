package app.habits.data

import android.content.Context
import app.habits.reminder.Reminders
import app.habits.widget.Widgets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.UUID

/**
 * Single source of truth for the app, widgets and reminder receivers (same process).
 * Saved as one JSON file; every change refreshes widgets.
 */
object HabitStore {
    private var file: File? = null
    private val _data = MutableStateFlow(HabitData())
    val data: StateFlow<HabitData> = _data.asStateFlow()

    /** Bumped at midnight so widgets recompute "today". */
    private val _day = MutableStateFlow(LocalDate.now())
    val day: StateFlow<LocalDate> = _day.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "habits.json")
        file = f
        _data.value = runCatching { HabitData.fromJson(JSONObject(f.readText())) }.getOrDefault(HabitData())
    }

    fun touchDay() {
        _day.value = LocalDate.now()
    }

    @Synchronized
    private fun update(context: Context, f: (HabitData) -> HabitData) {
        init(context)
        val next = f(_data.value)
        _data.value = next
        save(next)
        Widgets.refresh(context)
    }

    private fun save(d: HabitData) {
        val f = file ?: return
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(d.toJson().toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    fun habit(id: String): Habit? = _data.value.habits.firstOrNull { it.id == id }

    // --- Logging -------------------------------------------------------------

    fun setCount(context: Context, id: String, date: LocalDate, n: Int) = update(context) { d ->
        val days = (d.log[id] ?: emptyMap()).toMutableMap()
        if (n <= 0) days.remove(date) else days[date] = n
        d.copy(log = d.log + (id to days))
    }

    /** The one-tap action: yes/no toggles, counts go up by one. */
    fun tap(context: Context, id: String, date: LocalDate = LocalDate.now()) {
        init(context)
        val h = habit(id) ?: return
        val c = _data.value.count(id, date)
        when (h.type) {
            HabitType.CHECK -> setCount(context, id, date, if (c > 0) 0 else 1)
            HabitType.COUNT, HabitType.LIMIT -> setCount(context, id, date, c + 1)
        }
    }

    fun decrement(context: Context, id: String, date: LocalDate = LocalDate.now()) {
        init(context)
        setCount(context, id, date, (_data.value.count(id, date) - 1).coerceAtLeast(0))
    }

    /** Mark as fully done (notification "Done" button). */
    fun complete(context: Context, id: String, date: LocalDate = LocalDate.now()) {
        init(context)
        val h = habit(id) ?: return
        setCount(context, id, date, maxOf(_data.value.count(id, date), h.target))
    }

    // --- Habits --------------------------------------------------------------

    fun newHabit() = Habit(
        id = UUID.randomUUID().toString(), name = "", emoji = "", colorIndex = _data.value.habits.size % HabitColors.size,
        type = HabitType.CHECK, dailyTarget = 1, timesPerWeek = 7, reminder = null, archived = false,
        createdAt = LocalDate.now(), order = (_data.value.habits.maxOfOrNull { it.order } ?: 0) + 1,
    )

    fun upsert(context: Context, h: Habit) {
        update(context) { d -> d.copy(habits = d.habits.filterNot { it.id == h.id } + h) }
        Reminders.schedule(context, h)
    }

    fun delete(context: Context, id: String) {
        Reminders.cancel(context, id)
        update(context) { d -> d.copy(habits = d.habits.filterNot { it.id == id }, log = d.log - id) }
    }

    fun move(context: Context, id: String, up: Boolean) = update(context) { d ->
        val list = d.active.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in list.indices) return@update d
        val a = list[i]; val b = list[j]
        val swapped = d.habits.map {
            when (it.id) { a.id -> it.copy(order = b.order); b.id -> it.copy(order = a.order); else -> it }
        }
        d.copy(habits = swapped)
    }

    fun setCurrency(context: Context, symbol: String) = update(context) { it.copy(currency = symbol) }

    // --- Backup --------------------------------------------------------------

    fun exportJson(): String = _data.value.toJson().toString(2)

    fun importJson(context: Context, json: String) {
        val imported = HabitData.fromJson(JSONObject(json))
        update(context) { imported }
        Reminders.scheduleAll(context)
    }
}
