package app.habits.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import kotlin.math.pow

/** Progress maths. Weeks run Monday–Sunday. */
object Stats {
    fun today(): LocalDate = LocalDate.now()

    fun weekStart(d: LocalDate): LocalDate = d.with(DayOfWeek.MONDAY)

    /** Build habits: target reached. Reduce habits: stayed within the day's limit. */
    fun isDone(data: HabitData, h: Habit, d: LocalDate): Boolean =
        if (h.isLimit) data.count(h.id, d) <= dailyLimit(h, d) else data.count(h.id, d) >= h.target

    /** 0..1 progress for one day (counts can be partial). Reduce habits: share of the limit used. */
    fun dayRatio(data: HabitData, h: Habit, d: LocalDate): Float =
        if (h.isLimit) (data.count(h.id, d).toFloat() / dailyLimit(h, d).coerceAtLeast(1)).coerceIn(0f, 1f)
        else (data.count(h.id, d).toFloat() / h.target).coerceIn(0f, 1f)

    // --- Reduce plans ------------------------------------------------------------

    /** Weeks since the plan started (0 = first week). */
    fun planWeek(h: Habit, d: LocalDate): Int =
        ChronoUnit.WEEKS.between(weekStart(h.planStart), weekStart(d)).toInt().coerceAtLeast(0)

    /** Allowed per week: baseline × 7, cut by reducePct % every week (rounded down). */
    fun weeklyBudget(h: Habit, d: LocalDate): Int =
        floor(h.baseline * 7 * (1 - h.reducePct / 100.0).pow(planWeek(h, d))).toInt().coerceAtLeast(0)

    /** Allowed per day = this week's budget / 7, rounded down. */
    fun dailyLimit(h: Habit, d: LocalDate): Int = weeklyBudget(h, d) / 7

    fun weekTotal(data: HabitData, h: Habit, d: LocalDate): Int {
        val start = weekStart(d)
        return (0..6).sumOf { data.count(h.id, start.plusDays(it.toLong())) }
    }

    /** Average per day over the last 7 full days (yesterday back). */
    fun recentAverage(data: HabitData, h: Habit, today: LocalDate = today()): Double =
        (1..7).sumOf { data.count(h.id, today.minusDays(it.toLong())) } / 7.0

    /** Change vs the starting baseline, e.g. -0.12 = 12% less. Null until a week of data exists. */
    fun changeVsBaseline(data: HabitData, h: Habit, today: LocalDate = today()): Double? {
        if (h.baseline <= 0 || today.minusDays(7).isBefore(h.planStart)) return null
        return recentAverage(data, h, today) / h.baseline - 1
    }

    /** Days done in the week containing [d] (up to [d] when it's the current week). */
    fun weekDone(data: HabitData, h: Habit, d: LocalDate): Int {
        val start = weekStart(d)
        return (0..6).map { start.plusDays(it.toLong()) }.count { isDone(data, h, it) }
    }

    /** Is this habit still asking for attention today? (Never for reduce habits.) */
    fun isDueToday(data: HabitData, h: Habit, today: LocalDate = today()): Boolean =
        !h.isLimit && !isDone(data, h, today) && (h.isDaily || weekDone(data, h, today) < h.timesPerWeek)

    /** Current streak in days (daily habits) or weeks (weekly habits). Today not done yet doesn't break it. */
    fun currentStreak(data: HabitData, h: Habit, today: LocalDate = today()): Int {
        if (h.isLimit) {
            // Days within the limit, today included while you're still under it; days before the plan don't count.
            var d = today
            var n = 0
            while (!d.isBefore(h.planStart) && isDone(data, h, d)) { n++; d = d.minusDays(1) }
            return n
        }
        if (h.isDaily) {
            var d = if (isDone(data, h, today)) today else today.minusDays(1)
            var n = 0
            while (isDone(data, h, d)) { n++; d = d.minusDays(1) }
            return n
        }
        var w = weekStart(today)
        if (weekDone(data, h, w) < h.timesPerWeek) w = w.minusWeeks(1)
        var n = 0
        while (weekDone(data, h, w) >= h.timesPerWeek) { n++; w = w.minusWeeks(1) }
        return n
    }

    fun bestStreak(data: HabitData, h: Habit, today: LocalDate = today()): Int {
        if (h.isLimit) {
            var best = 0; var run = 0
            var d = h.planStart
            while (!d.isAfter(today)) {
                run = if (isDone(data, h, d)) run + 1 else 0
                best = maxOf(best, run)
                d = d.plusDays(1)
            }
            return best
        }
        val days = data.log[h.id]?.filter { it.value >= h.target }?.keys?.sorted() ?: return 0
        if (days.isEmpty()) return 0
        if (h.isDaily) {
            var best = 1; var run = 1
            for (i in 1 until days.size) {
                run = if (ChronoUnit.DAYS.between(days[i - 1], days[i]) == 1L) run + 1 else 1
                best = maxOf(best, run)
            }
            return best
        }
        var w = weekStart(days.first())
        val end = weekStart(today)
        var best = 0; var run = 0
        while (!w.isAfter(end)) {
            run = if (weekDone(data, h, w) >= h.timesPerWeek) run + 1 else 0
            best = maxOf(best, run)
            w = w.plusWeeks(1)
        }
        return best
    }

    /** Share of the last 30 days (daily) or 4 weeks (weekly) that met the goal, since the habit was created. */
    fun rate(data: HabitData, h: Habit, today: LocalDate = today()): Float {
        if (h.isDaily || h.isLimit) {
            val from = maxOf(today.minusDays(29), if (h.isLimit) h.planStart else h.createdAt)
            val days = ChronoUnit.DAYS.between(from, today).toInt() + 1
            if (days <= 0) return 0f
            val done = (0 until days).count { isDone(data, h, from.plusDays(it.toLong())) }
            return done.toFloat() / days
        }
        val weeks = (0 until 4).map { weekStart(today).minusWeeks(it.toLong()) }
            .filterNot { it.plusDays(6).isBefore(h.createdAt) }
        if (weeks.isEmpty()) return 0f
        val got = weeks.sumOf { minOf(weekDone(data, h, it), h.timesPerWeek) }
        return got.toFloat() / (weeks.size * h.timesPerWeek)
    }

    // --- Money -----------------------------------------------------------------

    /** Units that carry value on a day: logged count for counts/reduce, 1 per done day for yes/no. */
    private fun units(data: HabitData, h: Habit, d: LocalDate): Int =
        if (h.type == HabitType.CHECK) (if (isDone(data, h, d)) 1 else 0) else data.count(h.id, d)

    /** Money over [from]..[to] inclusive (spent for reduce habits, value for the others). */
    fun money(data: HabitData, h: Habit, from: LocalDate, to: LocalDate): Double {
        if (!h.hasPrice || to.isBefore(from)) return 0.0
        var d = from; var units = 0
        while (!d.isAfter(to)) { units += units(data, h, d); d = d.plusDays(1) }
        return units * h.unitPrice
    }

    fun moneyThisWeek(data: HabitData, h: Habit, today: LocalDate = today()) = money(data, h, weekStart(today), today)
    fun moneyThisMonth(data: HabitData, h: Habit, today: LocalDate = today()) = money(data, h, today.withDayOfMonth(1), today)

    fun moneyTotal(data: HabitData, h: Habit): Double {
        if (!h.hasPrice) return 0.0
        val days = data.log[h.id] ?: return 0.0
        val units = if (h.type == HabitType.CHECK) days.count { it.value >= h.target } else days.values.sum()
        return units * h.unitPrice
    }

    /** Reduce habits: money not spent compared with the starting level, over completed days of the plan. */
    fun moneySaved(data: HabitData, h: Habit, today: LocalDate = today()): Double {
        if (!h.isLimit || !h.hasPrice) return 0.0
        val yesterday = today.minusDays(1)
        if (yesterday.isBefore(h.planStart)) return 0.0
        val days = ChronoUnit.DAYS.between(h.planStart, today).toInt()
        val actual = (0 until days).sumOf { data.count(h.id, h.planStart.plusDays(it.toLong())) }
        return (h.baseline * days - actual) * h.unitPrice
    }

    fun formatMoney(data: HabitData, v: Double): String {
        val nf = java.text.NumberFormat.getNumberInstance().apply {
            minimumFractionDigits = if (kotlin.math.abs(v) >= 100) 0 else 2
            maximumFractionDigits = if (kotlin.math.abs(v) >= 100) 0 else 2
        }
        return (if (v < 0) "−" else "") + data.currency + nf.format(kotlin.math.abs(v))
    }

    fun totalDone(data: HabitData, h: Habit): Int = data.log[h.id]?.count { it.value >= h.target } ?: 0

    fun streakUnit(h: Habit, n: Int) =
        if (h.isDaily || h.isLimit) (if (n == 1) "day" else "days") else (if (n == 1) "week" else "weeks")

    /** Short status line, e.g. "🔥 5 days" or "2 of 3 this week". */
    fun subtitle(data: HabitData, h: Habit, today: LocalDate = today()): String {
        if (h.isLimit) {
            val base = "${weekTotal(data, h, today)} of ${weeklyBudget(h, today)} this week · max ${dailyLimit(h, today)}/day"
            val saved = moneySaved(data, h, today)
            return if (h.hasPrice && saved > 0) "$base · ${formatMoney(data, saved)} saved" else base
        }
        val streak = currentStreak(data, h, today)
        val goal = if (h.isDaily) null else "${weekDone(data, h, today)} of ${h.timesPerWeek} this week"
        val s = if (streak > 0) "🔥 $streak ${streakUnit(h, streak)}" else null
        return listOfNotNull(goal, s).joinToString(" · ").ifBlank { if (h.isDaily) "Every day" else "${h.timesPerWeek}× a week" }
    }
}
