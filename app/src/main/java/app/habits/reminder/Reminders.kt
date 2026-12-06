package app.habits.reminder

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.habits.MainActivity
import app.habits.R
import app.habits.data.Habit
import app.habits.data.HabitColors
import app.habits.data.HabitStore
import app.habits.data.HabitType
import app.habits.data.Stats
import app.habits.widget.Widgets
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Daily reminders via AlarmManager (inexact, battery friendly: may be a few minutes late).
 * A reminder only shows if the habit still needs doing.
 */
object Reminders {
    const val CHANNEL = "reminders"
    const val EXTRA_ID = "habit_id"

    private fun alarmIntent(ctx: Context, id: String): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, id.hashCode(),
            Intent(ctx, ReminderReceiver::class.java).setAction("app.habits.REMIND.$id").putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun nextAt(time: String): Long {
        val t = runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.of(20, 0))
        var at = LocalDateTime.of(LocalDate.now(), t)
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
        return at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun schedule(ctx: Context, h: Habit) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(ctx, h.id)
        am.cancel(pi)
        if (h.reminder == null || h.archived) return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAt(h.reminder), pi)
    }

    fun cancel(ctx: Context, id: String) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(ctx, id))
        NotificationManagerCompat.from(ctx).cancel(id.hashCode())
    }

    fun scheduleAll(ctx: Context) {
        HabitStore.init(ctx)
        HabitStore.data.value.habits.forEach { schedule(ctx, it) }
        scheduleMidnight(ctx)
    }

    /** Refresh widgets just after midnight so "today" rolls over. */
    fun scheduleMidnight(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, MidnightReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val at = LocalDate.now().plusDays(1).atTime(0, 0, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC, at, pi)
    }

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun notify(ctx: Context, h: Habit) {
        if (!canNotify(ctx)) return
        ensureChannel(ctx)
        val data = HabitStore.data.value
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            ctx, h.id.hashCode() + 7,
            Intent(ctx, DoneReceiver::class.java).setAction("app.habits.DONE.${h.id}").putExtra(EXTRA_ID, h.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = when {
            h.type == HabitType.COUNT -> "${data.count(h.id, LocalDate.now())} of ${h.target} today"
            !h.isDaily -> "${Stats.weekDone(data, h, LocalDate.now())} of ${h.timesPerWeek} this week"
            else -> Stats.currentStreak(data, h).let { if (it > 0) "Keep your $it-day streak going" else "Not done yet today" }
        }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_habit)
            .setColor(HabitColors[h.colorIndex.mod(HabitColors.size)].toInt())
            .setContentTitle(listOf(h.emoji, h.name).filter { it.isNotBlank() }.joinToString(" "))
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, if (h.type == HabitType.COUNT) "+1" else "Done", done)
            .build()
        NotificationManagerCompat.from(ctx).notify(h.id.hashCode(), n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getStringExtra(Reminders.EXTRA_ID) ?: return
        HabitStore.init(ctx)
        val h = HabitStore.habit(id) ?: return
        if (Stats.isDueToday(HabitStore.data.value, h)) Reminders.notify(ctx, h)
        Reminders.schedule(ctx, h) // tomorrow
    }
}

class DoneReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getStringExtra(Reminders.EXTRA_ID) ?: return
        HabitStore.init(ctx)
        val h = HabitStore.habit(id) ?: return
        if (h.type == HabitType.COUNT) HabitStore.tap(ctx, id) else HabitStore.complete(ctx, id)
        val data = HabitStore.data.value
        if (Stats.isDone(data, h, LocalDate.now())) NotificationManagerCompat.from(ctx).cancel(id.hashCode())
        else Reminders.notify(ctx, h) // count habit: update "3 of 8"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Reminders.scheduleAll(ctx)
        Widgets.refresh(ctx)
    }
}

class MidnightReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        HabitStore.init(ctx)
        HabitStore.touchDay()
        Widgets.refresh(ctx)
        Reminders.scheduleMidnight(ctx)
    }
}
