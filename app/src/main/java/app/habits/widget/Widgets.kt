package app.habits.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn as GlanceLazyColumn
import androidx.glance.appwidget.lazy.items as glanceItems
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GColorProvider
import androidx.glance.layout.Alignment as GAlignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row as GRow
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize as gFillMaxSize
import androidx.glance.layout.fillMaxWidth as gFillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding as gPadding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import app.habits.MainActivity
import app.habits.data.Habit
import app.habits.data.HabitColors
import app.habits.data.HabitData
import app.habits.data.HabitStore
import app.habits.data.HabitType
import app.habits.data.Stats
import app.habits.ui.HabitsTheme
import app.habits.ui.LocalNeutrals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text as M3Text

/** Push the latest data to every widget on the home screen. */
object Widgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching { TodayWidget().updateAll(app) }
            runCatching { HabitWidget().updateAll(app) }
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    fun habitFor(ctx: Context, appWidgetId: Int): String? = prefs(ctx).getString("w$appWidgetId", null)
    fun setHabitFor(ctx: Context, appWidgetId: Int, habitId: String) =
        prefs(ctx).edit().putString("w$appWidgetId", habitId).apply()
}

val HabitIdKey = ActionParameters.Key<String>("habitId")

/** Widget tap: yes/no toggles, counts +1. */
class TapHabitAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[HabitIdKey] ?: return
        HabitStore.init(context)
        HabitStore.tap(context, id)
    }
}

// Widget colors (light / dark), Notion-like.
private val wBg = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF202020))
private val wText = ColorProvider(day = Color(0xFF37352F), night = Color(0xFFE6E6E5))
private val wSecondary = ColorProvider(day = Color(0xFF787774), night = Color(0xFF9B9B9B))
private val wTrack = ColorProvider(day = Color(0xFFF1F1EF), night = Color(0xFF2F2F2F))

private fun habitColor(h: Habit) = Color(HabitColors[h.colorIndex.mod(HabitColors.size)])

private fun statusText(data: HabitData, h: Habit, today: LocalDate): String = when (h.type) {
    HabitType.COUNT -> "${data.count(h.id, today)}/${h.target}"
    HabitType.LIMIT -> "${data.count(h.id, today)}/${Stats.dailyLimit(h, today)}"
    HabitType.CHECK -> if (Stats.isDone(data, h, today)) "✓" else "○"
}

private val wRed = ColorProvider(day = Color(0xFFE03E3E), night = Color(0xFFE03E3E))
private val wWhite = ColorProvider(day = Color.White, night = Color.White)

/** Row/tile background: build habits fill with their color when done; reduce habits turn red when over. */
private fun fillFor(data: HabitData, h: Habit, today: LocalDate): GColorProvider? = when {
    h.isLimit -> if (data.count(h.id, today) > Stats.dailyLimit(h, today)) wRed else null
    Stats.isDone(data, h, today) -> ColorProvider(day = habitColor(h), night = habitColor(h))
    else -> null
}

// --- "Today" list widget -------------------------------------------------------

class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        HabitStore.init(context)
        provideContent {
            val data by HabitStore.data.collectAsState()
            val today by HabitStore.day.collectAsState()
            TodayContent(data, today)
        }
    }

    @androidx.compose.runtime.Composable
    private fun TodayContent(data: HabitData, today: LocalDate) {
        val habits = data.active
        val build = habits.filterNot { it.isLimit }
        val done = build.count { Stats.isDone(data, it, today) }
        Column(
            GlanceModifier.gFillMaxSize().background(wBg).cornerRadius(20.dp).gPadding(12.dp),
        ) {
            GRow(
                GlanceModifier.gFillMaxWidth().clickable(actionStartActivity<MainActivity>()).gPadding(bottom = 6.dp),
                verticalAlignment = GAlignment.CenterVertically,
            ) {
                Text("Today", style = TextStyle(color = wText, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    modifier = GlanceModifier.defaultWeight())
                Text("$done/${build.size}", style = TextStyle(color = wSecondary, fontSize = 13.sp))
            }
            if (habits.isEmpty()) {
                Text("Add habits in the app", style = TextStyle(color = wSecondary, fontSize = 13.sp))
            } else {
                GlanceLazyColumn {
                    glanceItems(habits, itemId = { it.id.hashCode().toLong() }) { h ->
                        val fill = fillFor(data, h, today)
                        GRow(
                            GlanceModifier.gFillMaxWidth().gPadding(vertical = 3.dp)
                                .clickable(actionRunCallback<TapHabitAction>(actionParametersOf(HabitIdKey to h.id))),
                            verticalAlignment = GAlignment.CenterVertically,
                        ) {
                            GRow(
                                GlanceModifier.gFillMaxWidth().background(fill ?: wTrack)
                                    .cornerRadius(10.dp).gPadding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = GAlignment.CenterVertically,
                            ) {
                                val fg = if (fill != null) wWhite else wText
                                Text(
                                    listOf(h.emoji, h.name).filter { it.isNotBlank() }.joinToString("  "),
                                    style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    modifier = GlanceModifier.defaultWeight(),
                                )
                                Text(statusText(data, h, today),
                                    style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

// --- Single-habit widget ---------------------------------------------------------

class HabitWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        HabitStore.init(context)
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val data by HabitStore.data.collectAsState()
            val today by HabitStore.day.collectAsState()
            val habitId = Widgets.habitFor(context, appWidgetId)
            val h = habitId?.let { hid -> data.habits.firstOrNull { it.id == hid } }
            if (h == null) {
                Box(
                    GlanceModifier.gFillMaxSize().background(wBg).cornerRadius(20.dp)
                        .clickable(actionStartActivity(
                            Intent(context, WidgetConfigActivity::class.java)
                                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )),
                    contentAlignment = GAlignment.Center,
                ) {
                    Text("Tap to pick a habit", style = TextStyle(color = wSecondary, fontSize = 12.sp, textAlign = TextAlign.Center))
                }
            } else {
                SingleContent(data, h, today)
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun SingleContent(data: HabitData, h: Habit, today: LocalDate) {
        val isDone = Stats.isDone(data, h, today)
        val fill = fillFor(data, h, today)
        val fg = if (fill != null) wWhite else wText
        val sub = if (fill != null) ColorProvider(day = Color(0xDDFFFFFF), night = Color(0xDDFFFFFF)) else wSecondary
        val streak = Stats.currentStreak(data, h, today)
        Column(
            GlanceModifier.gFillMaxSize().background(fill ?: wBg).cornerRadius(20.dp).gPadding(8.dp)
                .clickable(actionRunCallback<TapHabitAction>(actionParametersOf(HabitIdKey to h.id))),
            horizontalAlignment = GAlignment.CenterHorizontally,
            verticalAlignment = GAlignment.CenterVertically,
        ) {
            Text(h.emoji.ifBlank { if (h.isLimit) "${data.count(h.id, today)}" else if (isDone) "✓" else "○" }, style = TextStyle(color = fg, fontSize = 26.sp, textAlign = TextAlign.Center))
            Text(h.name, maxLines = 1, style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
            Spacer(GlanceModifier.height(2.dp))
            val line = when {
                h.isLimit -> "${data.count(h.id, today)} · max ${Stats.dailyLimit(h, today)}"
                h.type == HabitType.COUNT -> "${data.count(h.id, today)}/${h.target}"
                !h.isDaily -> "${Stats.weekDone(data, h, today)}/${h.timesPerWeek} wk"
                streak > 0 -> "🔥 $streak"
                else -> if (isDone) "Done" else "Tap"
            }
            Text(line, style = TextStyle(color = sub, fontSize = 11.sp, textAlign = TextAlign.Center))
        }
    }
}

class HabitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitWidget()
}

/** Opens when a single-habit widget is added (or tapped before a habit was chosen). */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appWidgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        HabitStore.init(this)
        setContent {
            HabitsTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                    Picker { habit ->
                        Widgets.setHabitFor(this, appWidgetId, habit.id)
                        Widgets.refresh(this)
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                        finish()
                    }
                }
            }
        }
    }

    @Composable
    private fun Picker(onPick: (Habit) -> Unit) {
        val data by HabitStore.data.collectAsState()
        val n = LocalNeutrals.current
        LazyColumn(Modifier.fillMaxSize().safeDrawingPadding()) {
            item {
                M3Text("Pick a habit for this widget", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(20.dp))
            }
            if (data.active.isEmpty()) {
                item {
                    M3Text("No habits yet. Add one in the app first.", color = n.secondary, modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
            items(data.active, key = { it.id }) { h ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(h) }.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.padding(end = 12.dp).background(habitColor(h), androidx.compose.foundation.shape.CircleShape)
                            .padding(5.dp),
                    )
                    M3Text(listOf(h.emoji, h.name).filter { it.isNotBlank() }.joinToString("  "),
                        style = MaterialTheme.typography.titleMedium)
                }
                HorizontalDivider(color = n.divider, modifier = Modifier.padding(start = 20.dp))
            }
        }
    }
}
