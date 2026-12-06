package app.habits.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.habits.data.Habit
import app.habits.data.HabitStore
import app.habits.data.HabitType
import app.habits.data.Stats
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private const val WEEKS = 20

@Composable
fun DetailScreen(id: String, onBack: () -> Unit, onEdit: () -> Unit) {
    val data by HabitStore.data.collectAsState()
    val today by HabitStore.day.collectAsState()
    val n = LocalNeutrals.current
    val ctx = LocalContext.current
    val h = data.habits.firstOrNull { it.id == id }
    if (h == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val color = habitColorOf(h.colorIndex)
    var editing by remember { mutableStateOf<LocalDate?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, "Edit", tint = n.secondary) }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (h.emoji.isNotBlank()) Text(h.emoji, fontSize = 32.sp, modifier = Modifier.padding(end = 12.dp))
                Text(h.name, style = MaterialTheme.typography.headlineLarge)
            }
            Text(describe(h), style = MaterialTheme.typography.bodyMedium, color = n.secondary, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(20.dp))

            val cur = Stats.currentStreak(data, h, today)
            val best = Stats.bestStreak(data, h, today)
            if (h.isLimit) {
                val change = Stats.changeVsBaseline(data, h, today)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard("Today", "${data.count(h.id, today)}", "max ${Stats.dailyLimit(h, today)}", Modifier.weight(1f))
                    StatCard("This week", "${Stats.weekTotal(data, h, today)}", "of ${Stats.weeklyBudget(h, today)}", Modifier.weight(1f))
                    StatCard("Under limit", "$cur", Stats.streakUnit(h, cur), Modifier.weight(1f))
                    StatCard("vs start", change?.let { "${if (it > 0) "+" else ""}${(it * 100).roundToInt()}%" } ?: "–",
                        "per day", Modifier.weight(1f))
                }
                Spacer(Modifier.height(24.dp))
                Text("Trend", style = MaterialTheme.typography.titleMedium)
                Text("Weekly total (bars) against the shrinking budget (line).",
                    style = MaterialTheme.typography.labelMedium, color = n.tertiary)
                Spacer(Modifier.height(10.dp))
                TrendChart(h, today, color)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard("Streak", "$cur", Stats.streakUnit(h, cur), Modifier.weight(1f))
                    StatCard("Best", "$best", Stats.streakUnit(h, best), Modifier.weight(1f))
                    StatCard(if (h.isDaily) "30 days" else "4 weeks", "${(Stats.rate(data, h, today) * 100).roundToInt()}%", "on target", Modifier.weight(1f))
                    StatCard("Total", "${Stats.totalDone(data, h)}", "days", Modifier.weight(1f))
                }
            }

            if (h.hasPrice) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (h.isLimit) {
                        StatCard("Saved", Stats.formatMoney(data, Stats.moneySaved(data, h, today)), "since start", Modifier.weight(1f))
                        StatCard("Spent", Stats.formatMoney(data, Stats.moneyThisWeek(data, h, today)), "this week", Modifier.weight(1f))
                        StatCard("Spent", Stats.formatMoney(data, Stats.moneyThisMonth(data, h, today)), "this month", Modifier.weight(1f))
                    } else {
                        StatCard("Value", Stats.formatMoney(data, Stats.moneyThisWeek(data, h, today)), "this week", Modifier.weight(1f))
                        StatCard("Value", Stats.formatMoney(data, Stats.moneyThisMonth(data, h, today)), "this month", Modifier.weight(1f))
                        StatCard("Value", Stats.formatMoney(data, Stats.moneyTotal(data, h)), "all time", Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("History", style = MaterialTheme.typography.titleMedium)
            Text(
                if (h.type == HabitType.CHECK) "Tap a day to mark it done or not done." else "Tap a day to change its count.",
                style = MaterialTheme.typography.labelMedium, color = n.tertiary,
            )
            Spacer(Modifier.height(10.dp))
            Heatmap(h, today, color, onDay = { d ->
                if (h.type == HabitType.CHECK) HabitStore.tap(ctx, h.id, d) else editing = d
            })
            Spacer(Modifier.height(40.dp))
        }
    }

    editing?.let { d ->
        var c by remember(d) { mutableIntStateOf(data.count(h.id, d)) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { if (c > 0) c-- }) { Icon(Icons.Outlined.Remove, "Less") }
                    Text("$c / ${if (h.isLimit) Stats.dailyLimit(h, d) else h.target}", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(horizontal = 16.dp))
                    IconButton(onClick = { c++ }) { Icon(Icons.Outlined.Add, "More") }
                }
            },
            confirmButton = { TextButton(onClick = { HabitStore.setCount(ctx, h.id, d, c); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

fun describe(h: Habit): String {
    if (h.isLimit) {
        val pct = if (h.reducePct % 1.0 == 0.0) "${h.reducePct.toInt()}" else "${h.reducePct}"
        return "Cut down from ${h.baseline.roundToInt()}/day, $pct% less every week"
    }
    val what = if (h.type == HabitType.COUNT) "${h.target}× a day" else "Yes / no"
    val freq = if (h.isDaily) "every day" else "${h.timesPerWeek} days a week"
    val rem = h.reminder?.let { " · reminder $it" } ?: ""
    return "$what, $freq$rem"
}

@Composable
private fun StatCard(label: String, value: String, unit: String, modifier: Modifier) {
    val n = LocalNeutrals.current
    Column(
        modifier.border(1.dp, n.divider, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = n.secondary)
        Text(value, fontSize = if (value.length > 6) 16.sp else 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(unit, style = MaterialTheme.typography.labelMedium, color = n.tertiary)
    }
}

/** GitHub-style grid: columns = weeks (oldest left), rows = Mon..Sun. */
@Composable
private fun Heatmap(h: Habit, today: LocalDate, color: androidx.compose.ui.graphics.Color, onDay: (LocalDate) -> Unit) {
    val data by HabitStore.data.collectAsState()
    val n = LocalNeutrals.current
    val firstWeek = Stats.weekStart(today).minusWeeks((WEEKS - 1).toLong())
    val cell = 16.dp
    val gap = 3.dp
    val scroll = rememberScrollState(Int.MAX_VALUE)
    Row {
        Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.padding(top = 16.dp, end = 4.dp)) {
            (0..6).forEach { i ->
                val dow = java.time.DayOfWeek.of(i + 1)
                Box(Modifier.height(cell), contentAlignment = Alignment.Center) {
                    Text(if (i % 2 == 0) dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()) else "",
                        fontSize = 9.sp, color = n.tertiary)
                }
            }
        }
        Row(Modifier.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(gap)) {
            (0 until WEEKS).forEach { w ->
                val weekStart = firstWeek.plusWeeks(w.toLong())
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    val label = if (weekStart.dayOfMonth <= 7) weekStart.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()) else ""
                    Box(Modifier.height(13.dp).width(cell)) {
                        Text(label, fontSize = 9.sp, color = n.tertiary, maxLines = 1, softWrap = false)
                    }
                    (0..6).forEach { dow ->
                        val d = weekStart.plusDays(dow.toLong())
                        val future = d.isAfter(today)
                        Box(
                            Modifier.size(cell).clip(RoundedCornerShape(3.dp))
                                .background(if (future) androidx.compose.ui.graphics.Color.Transparent else dayColor(data, h, d, color, n.hover))
                                .then(if (d == today) Modifier.border(1.5.dp, n.text, RoundedCornerShape(3.dp)) else Modifier)
                                .then(if (!future) Modifier.clickable { onDay(d) } else Modifier),
                        )
                    }
                }
            }
        }
    }
    HorizontalDivider(color = androidx.compose.ui.graphics.Color.Transparent)
}

/** Last 12 weeks: bars = weekly total, step line = budget. Over budget bars are red. */
@Composable
private fun TrendChart(h: Habit, today: LocalDate, color: androidx.compose.ui.graphics.Color) {
    val data by HabitStore.data.collectAsState()
    val n = LocalNeutrals.current
    val weeks = (11 downTo 0).map { Stats.weekStart(today).minusWeeks(it.toLong()) }
    val totals = weeks.map { Stats.weekTotal(data, h, it) }
    val budgets = weeks.map { if (it.isBefore(Stats.weekStart(h.planStart))) null else Stats.weeklyBudget(h, it) }
    val max = (totals + budgets.filterNotNull()).maxOrNull()?.coerceAtLeast(1) ?: 1
    val lineColor = n.text
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val slot = size.width / weeks.size
        val barW = slot * 0.6f
        fun y(v: Int) = size.height - (v.toFloat() / max) * size.height * 0.92f
        weeks.indices.forEach { i ->
            val x = i * slot + (slot - barW) / 2
            val over = budgets[i]?.let { totals[i] > it } ?: false
            drawRoundRect(
                color = if (over) DangerRed else color.copy(alpha = if (i == weeks.lastIndex) 1f else 0.55f),
                topLeft = androidx.compose.ui.geometry.Offset(x, y(totals[i])),
                size = androidx.compose.ui.geometry.Size(barW, size.height - y(totals[i])),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
            )
            budgets[i]?.let { b ->
                drawLine(lineColor, androidx.compose.ui.geometry.Offset(i * slot, y(b)),
                    androidx.compose.ui.geometry.Offset((i + 1) * slot, y(b)), strokeWidth = 4f)
            }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Text(weeks.first().format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())),
            fontSize = 10.sp, color = n.tertiary, modifier = Modifier.weight(1f))
        Text("this week", fontSize = 10.sp, color = n.tertiary)
    }
}
