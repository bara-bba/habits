package app.habits.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.habits.data.HabitColors
import app.habits.data.HabitStore
import app.habits.data.HabitType
import app.habits.data.Stats
import java.time.LocalDate
import kotlin.math.roundToInt
import app.habits.reminder.Reminders

private val Suggestions = listOf("💧", "🏃", "📚", "🧘", "💪", "🥗", "😴", "🎧", "✍️", "🚭", "🦷", "🌱")

@Composable
fun EditScreen(id: String?, onDone: () -> Unit, onDeleted: () -> Unit) {
    val ctx = LocalContext.current
    val n = LocalNeutrals.current
    val original = remember(id) { id?.let { HabitStore.habit(it) } ?: HabitStore.newHabit() }
    val isNew = id == null
    var h by remember(id) { mutableStateOf(original) }
    var confirmDelete by remember { mutableStateOf(false) }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun save() {
        if (h.name.isBlank()) return
        if (h.reminder != null && !Reminders.canNotify(ctx) && Build.VERSION.SDK_INT >= 33) {
            askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        HabitStore.upsert(ctx, h.copy(name = h.name.trim(), emoji = h.emoji.trim()))
        onDone()
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) { Icon(Icons.Outlined.Close, "Cancel") }
            Text(if (isNew) "New habit" else "Edit habit", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { save() }, enabled = h.name.isNotBlank()) { Icon(Icons.Outlined.Check, "Save") }
        }
        HorizontalDivider(color = n.divider)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = h.emoji, onValueChange = { v -> h = h.copy(emoji = v.take(4)) },
                    label = { Text("Icon") }, singleLine = true, modifier = Modifier.width(80.dp),
                )
                Spacer(Modifier.width(10.dp))
                OutlinedTextField(
                    value = h.name, onValueChange = { v -> h = h.copy(name = v) },
                    label = { Text("Name") }, placeholder = { Text("e.g. Drink water") },
                    singleLine = true, modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Suggestions.take(8).forEach { e ->
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(if (h.emoji == e) n.hover else Color.Transparent)
                            .clickable { h = h.copy(emoji = e) },
                        contentAlignment = Alignment.Center,
                    ) { Text(e) }
                }
            }

            Section("Color") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HabitColors.indices.forEach { i ->
                        Box(
                            Modifier.size(30.dp).background(habitColorOf(i), CircleShape)
                                .then(if (h.colorIndex == i) Modifier.border(3.dp, n.text, CircleShape) else Modifier)
                                .clickable { h = h.copy(colorIndex = i) },
                        )
                    }
                }
            }

            Section("Type") {
                Segmented(
                    listOf("Yes / no", "Count", "Reduce"),
                    when (h.type) { HabitType.CHECK -> 0; HabitType.COUNT -> 1; HabitType.LIMIT -> 2 },
                ) { i ->
                    h = when (i) {
                        0 -> h.copy(type = HabitType.CHECK, dailyTarget = 1)
                        1 -> h.copy(type = HabitType.COUNT, dailyTarget = maxOf(h.dailyTarget, 2))
                        else -> h.copy(
                            type = HabitType.LIMIT, dailyTarget = 1, timesPerWeek = 7, reminder = null,
                            baseline = if (h.baseline > 0) h.baseline else 10.0,
                            planStart = if (h.isLimit) h.planStart else Stats.weekStart(LocalDate.now()),
                        )
                    }
                }
                when (h.type) {
                    HabitType.COUNT -> Stepper("Times per day", h.dailyTarget, 1..100) { v -> h = h.copy(dailyTarget = v) }
                    HabitType.LIMIT -> ReducePlan(h) { h = it }
                    HabitType.CHECK -> Unit
                }
            }

            Section("Money (optional)") {
                MoneyEditor(h) { h = it }
            }

            if (!h.isLimit) Section("How often") {
                Segmented(listOf("Every day", "Days per week"), if (h.isDaily) 0 else 1) { i ->
                    h = h.copy(timesPerWeek = if (i == 0) 7 else if (h.isDaily) 3 else h.timesPerWeek)
                }
                if (!h.isDaily) {
                    Stepper("Days per week", h.timesPerWeek, 1..6) { v -> h = h.copy(timesPerWeek = v) }
                }
            }

            if (!h.isLimit) Section("Reminder") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        h.reminder?.let { "Every day at $it, only if not done yet" } ?: "Off",
                        style = MaterialTheme.typography.bodyMedium, color = n.secondary, modifier = Modifier.weight(1f),
                    )
                    Switch(checked = h.reminder != null, onCheckedChange = { on -> h = h.copy(reminder = if (on) (h.reminder ?: "20:00") else null) })
                }
                h.reminder?.let { r ->
                    OutlinedButton(onClick = {
                        val (hh, mm) = r.split(":").map { it.toIntOrNull() ?: 0 }
                        TimePickerDialog(ctx, { _, H, M -> h = h.copy(reminder = "%02d:%02d".format(H, M)) }, hh, mm, true).show()
                    }, shape = RoundedCornerShape(8.dp)) { Text("Change time ($r)") }
                }
            }

            if (!isNew) {
                Section("Order") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { HabitStore.move(ctx, h.id, up = true) }, shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Outlined.ArrowUpward, null, modifier = Modifier.size(16.dp)); Text(" Move up")
                        }
                        OutlinedButton(onClick = { HabitStore.move(ctx, h.id, up = false) }, shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Outlined.ArrowDownward, null, modifier = Modifier.size(16.dp)); Text(" Move down")
                        }
                    }
                }
                HorizontalDivider(color = n.divider)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        HabitStore.upsert(ctx, original.copy(archived = !original.archived)); onDeleted()
                    }, shape = RoundedCornerShape(8.dp)) { Text(if (original.archived) "Unarchive" else "Archive") }
                    TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = DangerRed) }
                }
                Text("Archive hides the habit but keeps its history.", style = MaterialTheme.typography.labelMedium, color = n.tertiary)
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${original.name}?") },
            text = { Text("This removes the habit and all its history. Archive keeps the history instead.") },
            confirmButton = { TextButton(onClick = { HabitStore.delete(ctx, original.id); confirmDelete = false; onDeleted() }) { Text("Delete", color = DangerRed) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}


@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val n = LocalNeutrals.current
    Row(
        Modifier.fillMaxWidth().background(n.hover, RoundedCornerShape(10.dp)).padding(3.dp),
    ) {
        options.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f)
                    .background(if (i == selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent, RoundedCornerShape(8.dp))
                    .clickable { onSelect(i) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = if (i == selected) n.text else n.secondary)
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val n = LocalNeutrals.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = n.secondary, modifier = Modifier.weight(1f))
        IconButton(onClick = { if (value > range.first) onChange(value - 1) }) { Icon(Icons.Outlined.Remove, "Less") }
        Text("$value", style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        IconButton(onClick = { if (value < range.last) onChange(value + 1) }) { Icon(Icons.Outlined.Add, "More") }
    }
}

/** Reduce habit setup: starting amount, weekly cut, and what that means over time. */
@Composable
private fun ReducePlan(h: app.habits.data.Habit, onChange: (app.habits.data.Habit) -> Unit) {
    val n = LocalNeutrals.current
    val data by HabitStore.data.collectAsState()
    val today = LocalDate.now()
    Text("Log each one with +1. Every week the budget shrinks a little.",
        style = MaterialTheme.typography.bodyMedium, color = n.secondary)
    Stepper("Now, per day", h.baseline.roundToInt().coerceAtLeast(1), 1..500) { v -> onChange(h.copy(baseline = v.toDouble())) }
    val avg = Stats.recentAverage(data, h, today)
    if (avg > 0) {
        TextButton(onClick = { onChange(h.copy(baseline = (avg * 10).roundToInt() / 10.0)) }) {
            Text("Use my last 7 days (%.1f/day)".format(avg))
        }
    }
    Text("Cut per week", style = MaterialTheme.typography.bodyMedium, color = n.secondary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0.5, 1.0, 2.0, 5.0, 10.0).forEach { p ->
            val sel = h.reducePct == p
            Box(
                Modifier.clip(RoundedCornerShape(8.dp))
                    .background(if (sel) MaterialTheme.colorScheme.primary else n.hover)
                    .clickable { onChange(h.copy(reducePct = p)) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text((if (p % 1.0 == 0.0) "${p.toInt()}" else "$p") + "%",
                    color = if (sel) MaterialTheme.colorScheme.onPrimary else n.text,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    // Preview: weekly budget now and later.
    val preview = listOf(0, 4, 12, 26, 52).joinToString("  →  ") { w ->
        val b = kotlin.math.floor(h.baseline * 7 * Math.pow(1 - h.reducePct / 100.0, w.toDouble())).toInt()
        if (w == 0) "$b now" else "$b in ${if (w < 52) "${w}w" else "1y"}"
    }
    Text("Per week: $preview", style = MaterialTheme.typography.labelMedium, color = n.tertiary)
    if (Stats.planWeek(h, today) > 0) {
        OutlinedButton(
            onClick = { onChange(h.copy(planStart = Stats.weekStart(today), baseline = if (avg > 0) (avg * 10).roundToInt() / 10.0 else h.baseline)) },
            shape = RoundedCornerShape(8.dp),
        ) { Text("Restart plan from this week") }
        Text("Plan week ${Stats.planWeek(h, today) + 1} · this week's budget ${Stats.weeklyBudget(h, today)}",
            style = MaterialTheme.typography.labelMedium, color = n.tertiary)
    }
}

/** Price for [priceUnits] units, e.g. €6.00 for 20 cigarettes. */
@Composable
private fun MoneyEditor(h: app.habits.data.Habit, onChange: (app.habits.data.Habit) -> Unit) {
    val n = LocalNeutrals.current
    val data by HabitStore.data.collectAsState()
    var on by remember(h.id) { mutableStateOf(h.hasPrice) }
    var text by remember(h.id) { mutableStateOf(if (h.hasPrice) "%.2f".format(h.price) else "") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            when (h.type) {
                HabitType.LIMIT -> "Track money spent and saved"
                HabitType.COUNT -> "What each one is worth or saves"
                HabitType.CHECK -> "What each day done is worth or saves"
            },
            style = MaterialTheme.typography.bodyMedium, color = n.secondary, modifier = Modifier.weight(1f),
        )
        Switch(checked = on, onCheckedChange = { v ->
            on = v
            if (!v) { text = ""; onChange(h.copy(price = 0.0)) }
            else if (h.isLimit && h.priceUnits == 1) onChange(h.copy(priceUnits = 20))
        })
    }
    if (on) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { v ->
                    text = v.filter { it.isDigit() || it == '.' || it == ',' }.take(8)
                    onChange(h.copy(price = text.replace(',', '.').toDoubleOrNull() ?: 0.0))
                },
                label = { Text("Price (${data.currency})") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                ),
                modifier = Modifier.width(130.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("for", color = n.secondary)
            IconButton(onClick = { if (h.priceUnits > 1) onChange(h.copy(priceUnits = h.priceUnits - 1)) }) {
                Icon(Icons.Outlined.Remove, "Fewer")
            }
            Text("${h.priceUnits}", style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { if (h.priceUnits < 500) onChange(h.copy(priceUnits = h.priceUnits + 1)) }) {
                Icon(Icons.Outlined.Add, "More")
            }
        }
        if (h.hasPrice) {
            Text(
                "= ${Stats.formatMoney(data, h.unitPrice)} each" + if (h.isLimit) {
                    " · at your start level that's ${Stats.formatMoney(data, h.unitPrice * h.baseline * 30)} a month"
                } else "",
                style = MaterialTheme.typography.labelMedium, color = n.tertiary,
            )
        }
    }
}
