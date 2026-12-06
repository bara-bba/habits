package app.habits.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.habits.data.Habit
import app.habits.data.HabitData
import app.habits.data.HabitStore
import app.habits.data.HabitType
import app.habits.data.Stats
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TodayScreen(onOpen: (Habit) -> Unit, onNew: () -> Unit, onSettings: () -> Unit) {
    val data by HabitStore.data.collectAsState()
    val today by HabitStore.day.collectAsState()
    val n = LocalNeutrals.current
    val habits = data.active
    // "Done" counts build habits only; reduce habits are about staying under, not finishing.
    val build = habits.filterNot { it.isLimit }
    val done = build.count { Stats.isDone(data, it, today) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Today", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "Settings", tint = n.secondary) }
            }
            Text(
                today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())) +
                    if (build.isNotEmpty()) " · $done of ${build.size} done" else "",
                style = MaterialTheme.typography.bodyMedium, color = n.secondary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            if (build.isNotEmpty()) {
                LinearProgressIndicator(
                    progress = { done.toFloat() / build.size },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).height(4.dp).clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = n.hover,
                    drawStopIndicator = {},
                )
            } else {
                Spacer(Modifier.height(12.dp))
            }
            HorizontalDivider(color = n.divider)
            if (habits.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("No habits yet", style = MaterialTheme.typography.titleLarge)
                    Text("Start with one small thing you want to do every day.", style = MaterialTheme.typography.bodyMedium,
                        color = n.secondary, modifier = Modifier.padding(top = 6.dp))
                    TextButton(onClick = onNew, modifier = Modifier.padding(top = 12.dp)) { Text("Add a habit") }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
                    items(habits, key = { it.id }) { h ->
                        HabitRow(data, h, today, onOpen = { onOpen(h) })
                        HorizontalDivider(color = n.divider, modifier = Modifier.padding(start = 20.dp))
                    }
                }
            }
        }
        if (habits.isNotEmpty()) {
            ExtendedFloatingActionButton(
                onClick = onNew,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("New habit") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HabitRow(data: HabitData, h: Habit, today: LocalDate, onOpen: () -> Unit) {
    val n = LocalNeutrals.current
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val color = habitColorOf(h.colorIndex)
    val isDone = Stats.isDone(data, h, today)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).background(color.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (h.emoji.isNotBlank()) Text(h.emoji, fontSize = 20.sp)
            else Box(Modifier.size(12.dp).background(color, CircleShape))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(h.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (isDone) n.secondary else n.text)
            Text(Stats.subtitle(data, h, today), style = MaterialTheme.typography.labelMedium, color = n.secondary, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            WeekStrip(data, h, today, color)
        }
        when (h.type) {
            HabitType.CHECK -> {
                val bg by animateColorAsState(if (isDone) color else Color.Transparent, label = "check")
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(bg)
                        .border(2.dp, if (isDone) color else n.divider, CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            HabitStore.tap(ctx, h.id, today)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isDone) Icon(Icons.Outlined.Check, "Done", tint = Color.White)
                }
            }
            HabitType.LIMIT -> {
                val c = data.count(h.id, today)
                val limit = Stats.dailyLimit(h, today)
                val over = c > limit
                Box(
                    Modifier.height(44.dp).width(68.dp).clip(RoundedCornerShape(22.dp))
                        .background(if (over) DangerRed else color.copy(alpha = 0.12f))
                        .combinedClickable(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                HabitStore.tap(ctx, h.id, today)
                            },
                            onLongClick = { HabitStore.decrement(ctx, h.id, today) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$c/$limit", fontWeight = FontWeight.Bold, color = if (over) Color.White else color)
                }
            }
            HabitType.COUNT -> {
                val c = data.count(h.id, today)
                Box(
                    Modifier.height(44.dp).width(68.dp).clip(RoundedCornerShape(22.dp))
                        .background(if (isDone) color else color.copy(alpha = 0.12f))
                        .combinedClickable(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                HabitStore.tap(ctx, h.id, today)
                            },
                            onLongClick = { HabitStore.decrement(ctx, h.id, today) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$c/${h.target}", fontWeight = FontWeight.Bold, color = if (isDone) Color.White else color)
                }
            }
        }
    }
}

/** Last 7 days as small squares (today on the right). */
@Composable
fun WeekStrip(data: HabitData, h: Habit, today: LocalDate, color: Color) {
    val n = LocalNeutrals.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        (6 downTo 0).forEach { back ->
            val d = today.minusDays(back.toLong())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(dayColor(data, h, d, color, n.hover)))
                Text(
                    d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    fontSize = 9.sp, color = if (back == 0) n.text else n.tertiary,
                )
            }
        }
    }
}

/**
 * Cell color for one day. Build habits: stronger = more done.
 * Reduce habits: stronger = fewer than the limit, red = over the limit.
 */
fun dayColor(data: HabitData, h: Habit, d: LocalDate, color: Color, empty: Color): Color {
    if (h.isLimit) {
        if (d.isBefore(h.planStart) && data.count(h.id, d) == 0) return empty
        if (data.count(h.id, d) > Stats.dailyLimit(h, d)) return DangerRed
        return color.copy(alpha = 0.3f + 0.7f * (1f - Stats.dayRatio(data, h, d)))
    }
    val r = Stats.dayRatio(data, h, d)
    return if (r > 0f) color.copy(alpha = 0.25f + 0.75f * r) else empty
}
