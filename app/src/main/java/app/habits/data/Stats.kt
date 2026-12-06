package app.habits.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Progress maths. Weeks run Monday–Sunday. */
object Stats {
    fun today(): LocalDate = LocalDate.now()

    fun weekStart(d: LocalDate): LocalDate = d.with(DayOfWeek.MONDAY)

    fun isDone(data: HabitData, h: Habit, d: LocalDate): Boolean = data.count(h.id, d) >= h.target

    /** 0..1 progress for one day (counts can be partial). */
    fun dayRatio(data: HabitData, h: Habit, d: LocalDate): Float =
        (data.count(h.id, d).toFloat() / h.target).coerceIn(0f, 1f)

    /** Days done in the week containing [d] (up to [d] when it's the current week). */
    fun weekDone(data: HabitData, h: Habit, d: LocalDate): Int {
        val start = weekStart(d)
        return (0..6).map { start.plusDays(it.toLong()) }.count { isDone(data, h, it) }
    }

    /** Is this habit still asking for attention today? */
    fun isDueToday(data: HabitData, h: Habit, today: LocalDate = today()): Boolean =
        !isDone(data, h, today) && (h.isDaily || weekDone(data, h, today) < h.timesPerWeek)

    /** Current streak in days (daily habits) or weeks (weekly habits). Today not done yet doesn't break it. */
    fun currentStreak(data: HabitData, h: Habit, today: LocalDate = today()): Int {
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
        if (h.isDaily) {
            val from = maxOf(today.minusDays(29), h.createdAt)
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

    fun totalDone(data: HabitData, h: Habit): Int = data.log[h.id]?.count { it.value >= h.target } ?: 0

    fun streakUnit(h: Habit, n: Int) = if (h.isDaily) (if (n == 1) "day" else "days") else (if (n == 1) "week" else "weeks")

    /** Short status line, e.g. "🔥 5 days" or "2 of 3 this week". */
    fun subtitle(data: HabitData, h: Habit, today: LocalDate = today()): String {
        val streak = currentStreak(data, h, today)
        val goal = if (h.isDaily) null else "${weekDone(data, h, today)} of ${h.timesPerWeek} this week"
        val s = if (streak > 0) "🔥 $streak ${streakUnit(h, streak)}" else null
        return listOfNotNull(goal, s).joinToString(" · ").ifBlank { if (h.isDaily) "Every day" else "${h.timesPerWeek}× a week" }
    }
}
