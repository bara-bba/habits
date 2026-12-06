package app.habits.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** CHECK = yes/no, COUNT = reach N a day, LIMIT = cut down (log each one, stay under a shrinking budget). */
enum class HabitType { CHECK, COUNT, LIMIT }

data class Habit(
    val id: String,
    val name: String,
    /** One emoji shown in lists and widgets (may be empty). */
    val emoji: String,
    val colorIndex: Int,
    val type: HabitType,
    /** How many per day counts as done. Always 1 for CHECK. */
    val dailyTarget: Int,
    /** 7 = every day; fewer = "N days a week". */
    val timesPerWeek: Int,
    /** "HH:mm" or null. */
    val reminder: String?,
    val archived: Boolean,
    val createdAt: LocalDate,
    val order: Int,
    /** LIMIT: where you started, per day (e.g. 20 cigarettes). */
    val baseline: Double = 0.0,
    /** LIMIT: relative cut per week, in percent (1.0 = 1% less each week). */
    val reducePct: Double = 1.0,
    /** LIMIT: Monday of the week the plan started. */
    val planStart: LocalDate = createdAt,
    /** Optional money: [price] buys [priceUnits] units (e.g. €6 for 20 cigarettes). 0 = off. */
    val price: Double = 0.0,
    val priceUnits: Int = 1,
) {
    val hasPrice: Boolean get() = price > 0
    /** Value of one logged unit (one cigarette, one check-off). */
    val unitPrice: Double get() = if (price > 0) price / priceUnits.coerceAtLeast(1) else 0.0
    val isLimit: Boolean get() = type == HabitType.LIMIT
    val isDaily: Boolean get() = timesPerWeek >= 7
    val target: Int get() = if (type == HabitType.CHECK) 1 else dailyTarget.coerceAtLeast(1)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("emoji", emoji).put("color", colorIndex)
        .put("type", type.name).put("target", dailyTarget).put("perWeek", timesPerWeek)
        .put("reminder", reminder ?: JSONObject.NULL).put("archived", archived)
        .put("created", createdAt.toString()).put("order", order)
        .put("baseline", baseline).put("reducePct", reducePct).put("planStart", planStart.toString())
        .put("price", price).put("priceUnits", priceUnits)

    companion object {
        fun fromJson(o: JSONObject) = Habit(
            id = o.getString("id"),
            name = o.getString("name"),
            emoji = o.optString("emoji"),
            colorIndex = o.optInt("color"),
            type = runCatching { HabitType.valueOf(o.getString("type")) }.getOrDefault(HabitType.CHECK),
            dailyTarget = o.optInt("target", 1),
            timesPerWeek = o.optInt("perWeek", 7),
            reminder = if (o.isNull("reminder")) null else o.optString("reminder").ifBlank { null },
            archived = o.optBoolean("archived"),
            createdAt = runCatching { LocalDate.parse(o.getString("created")) }.getOrDefault(LocalDate.now()),
            order = o.optInt("order"),
            baseline = o.optDouble("baseline", 0.0),
            reducePct = o.optDouble("reducePct", 1.0),
            planStart = runCatching { LocalDate.parse(o.getString("planStart")) }
                .getOrElse { runCatching { LocalDate.parse(o.getString("created")) }.getOrDefault(LocalDate.now()) },
            price = o.optDouble("price", 0.0).takeUnless { it.isNaN() } ?: 0.0,
            priceUnits = o.optInt("priceUnits", 1),
        )
    }
}

/** Everything the app stores. log: habitId → (date → count). */
data class HabitData(
    val habits: List<Habit> = emptyList(),
    val log: Map<String, Map<LocalDate, Int>> = emptyMap(),
    /** Currency symbol for money values. */
    val currency: String = "€",
) {
    val active: List<Habit> get() = habits.filterNot { it.archived }.sortedBy { it.order }

    fun count(habitId: String, date: LocalDate): Int = log[habitId]?.get(date) ?: 0

    fun toJson(): JSONObject {
        val logJson = JSONObject()
        log.forEach { (id, days) ->
            val d = JSONObject()
            days.forEach { (date, n) -> if (n > 0) d.put(date.toString(), n) }
            logJson.put(id, d)
        }
        return JSONObject()
            .put("version", 1)
            .put("currency", currency)
            .put("habits", JSONArray(habits.map { it.toJson() }))
            .put("log", logJson)
    }

    companion object {
        fun fromJson(o: JSONObject): HabitData {
            val arr = o.optJSONArray("habits") ?: JSONArray()
            val habits = (0 until arr.length()).map { Habit.fromJson(arr.getJSONObject(it)) }
            val logJson = o.optJSONObject("log") ?: JSONObject()
            val log = logJson.keys().asSequence().associateWith { id ->
                val d = logJson.getJSONObject(id)
                d.keys().asSequence().mapNotNull { k ->
                    runCatching { LocalDate.parse(k) to d.getInt(k) }.getOrNull()
                }.toMap()
            }
            return HabitData(habits, log, o.optString("currency", "€").ifBlank { "€" })
        }
    }
}

/** Notion-style accent colors (ARGB), same palette as Maily. */
val HabitColors = longArrayOf(
    0xFF2383E2, 0xFFE03E3E, 0xFF0F7B6C, 0xFFD9730D,
    0xFF9065B0, 0xFFC14C8A, 0xFF64473A, 0xFFDFAB01,
)
