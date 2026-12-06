package app.habits.widget

import android.appwidget.AppWidgetManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.layout.ContentScale
import androidx.glance.layout.size
import androidx.glance.layout.width
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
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

/**
 * Tap animation for widgets: a few quick frames where the ring sweeps from the old value
 * to the new one and the center shows "+1" / "✓", then it settles.
 */
object WidgetAnim {
    const val FRAMES = 6
    data class Frame(val from: Float, val to: Float, val frame: Int, val label: String)

    val state = MutableStateFlow<Map<String, Frame>>(emptyMap())

    suspend fun play(id: String, from: Float, to: Float, label: String) {
        for (f in 1..FRAMES) {
            state.update { it + (id to Frame(from, to, f, label)) }
            delay(40)
        }
        delay(450)
        state.update { it - id }
    }
}

/** Ring progress 0..1 for today (Reduce: share of the daily limit used). */
private fun ringRatio(data: HabitData, h: Habit, today: LocalDate): Float = when {
    h.isLimit -> {
        val limit = Stats.dailyLimit(h, today)
        if (limit <= 0) (if (data.count(h.id, today) > 0) 1f else 0f)
        else (data.count(h.id, today).toFloat() / limit).coerceIn(0f, 1f)
    }
    h.type == HabitType.CHECK -> if (Stats.isDone(data, h, today)) 1f else 0f
    else -> Stats.dayRatio(data, h, today)
}

/** Widget tap: yes/no toggles, counts and reduce habits +1, with a short animation. */
class TapHabitAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[HabitIdKey] ?: return
        HabitStore.init(context)
        val h = HabitStore.habit(id) ?: return
        val today = LocalDate.now()
        val before = ringRatio(HabitStore.data.value, h, today)
        HabitStore.tap(context, id)
        val data = HabitStore.data.value
        val label = when (h.type) {
            HabitType.CHECK -> if (Stats.isDone(data, h, today)) "✓" else "↺"
            else -> "+1"
        }
        WidgetAnim.play(id, before, ringRatio(data, h, today), label)
    }
}

// Widget colors (light / dark), Notion-like.
private val wBg = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF1B1B1B))
private val wText = ColorProvider(day = Color(0xFF37352F), night = Color(0xFFF2F2F2))
private val wSecondary = ColorProvider(day = Color(0xFF787774), night = Color(0xFF9B9B9B))
private val wTrack = ColorProvider(day = Color(0xFFF1F1EF), night = Color(0xFF2A2A2A))
private val wRed = ColorProvider(day = Color(0xFFE03E3E), night = Color(0xFFE03E3E))
private val wWhite = ColorProvider(day = Color.White, night = Color.White)

private fun habitColor(h: Habit) = Color(HabitColors[h.colorIndex.mod(HabitColors.size)])
private fun fixed(c: Color) = ColorProvider(day = c, night = c)

private fun statusText(data: HabitData, h: Habit, today: LocalDate): String = when (h.type) {
    HabitType.COUNT -> "${data.count(h.id, today)}/${h.target}"
    HabitType.LIMIT -> "${data.count(h.id, today)}/${Stats.dailyLimit(h, today)}"
    HabitType.CHECK -> if (Stats.isDone(data, h, today)) "✓" else ""
}

private fun isNight(ctx: Context) =
    (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/**
 * The round button: background disc, track, progress arc, drawn as one bitmap so it's a
 * perfect circle on every launcher (Glance can't draw arcs).
 */
private fun ringBitmap(sizePx: Int, ratio: Float, accent: Int, filled: Boolean, over: Boolean, night: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val r = sizePx / 2f
    // Disc
    p.style = Paint.Style.FILL
    p.color = when {
        over -> 0xFFE03E3E.toInt()
        filled -> accent
        night -> 0xFF1B1B1B.toInt()
        else -> 0xFFFFFFFF.toInt()
    }
    c.drawCircle(r, r, r, p)
    // Track + arc
    val stroke = sizePx * 0.075f
    val inset = stroke / 2 + sizePx * 0.06f
    val oval = RectF(inset, inset, sizePx - inset, sizePx - inset)
    p.style = Paint.Style.STROKE
    p.strokeWidth = stroke
    p.strokeCap = Paint.Cap.ROUND
    p.color = if (filled || over) 0x40FFFFFF else if (night) 0xFF333333.toInt() else 0xFFEDEDEB.toInt()
    c.drawArc(oval, 0f, 360f, false, p)
    if (ratio > 0f) {
        p.color = if (filled || over) 0xFFFFFFFF.toInt() else accent
        c.drawArc(oval, -90f, 360f * ratio.coerceIn(0f, 1f), false, p)
    }
    return bmp
}

// --- "Today" list widget -------------------------------------------------------

class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        HabitStore.init(context)
        provideContent {
            val data by HabitStore.data.collectAsState()
            val today by HabitStore.day.collectAsState()
            val anim by WidgetAnim.state.collectAsState()
            TodayContent(data, today, anim)
        }
    }

    @androidx.compose.runtime.Composable
    private fun TodayContent(data: HabitData, today: LocalDate, anim: Map<String, WidgetAnim.Frame>) {
        val habits = data.active
        val build = habits.filterNot { it.isLimit }
        val done = build.count { Stats.isDone(data, it, today) }
        Column(
            GlanceModifier.gFillMaxSize().background(wBg).cornerRadius(28.dp).gPadding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            GRow(
                GlanceModifier.gFillMaxWidth().clickable(actionStartActivity<MainActivity>())
                    .gPadding(start = 6.dp, end = 6.dp, bottom = 8.dp),
                verticalAlignment = GAlignment.CenterVertically,
            ) {
                Text("Today", style = TextStyle(color = wText, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                    modifier = GlanceModifier.defaultWeight())
                Text(if (build.isEmpty()) "" else "$done/${build.size}", style = TextStyle(color = wSecondary, fontSize = 13.sp))
            }
            if (habits.isEmpty()) {
                Text("Add habits in the app", style = TextStyle(color = wSecondary, fontSize = 13.sp),
                    modifier = GlanceModifier.gPadding(horizontal = 6.dp))
            } else {
                GlanceLazyColumn {
                    glanceItems(habits, itemId = { it.id.hashCode().toLong() }) { h ->
                        val flash = anim[h.id]
                        val over = h.isLimit && data.count(h.id, today) > Stats.dailyLimit(h, today)
                        val filled = !h.isLimit && Stats.isDone(data, h, today)
                        val accent = habitColor(h)
                        val bg = when {
                            over -> wRed
                            flash != null -> fixed(accent.copy(alpha = 0.85f))
                            filled -> fixed(accent)
                            else -> wTrack
                        }
                        val fg = if (over || filled || flash != null) wWhite else wText
                        Box(GlanceModifier.gFillMaxWidth().gPadding(vertical = 3.dp)) {
                            GRow(
                                GlanceModifier.gFillMaxWidth().height(44.dp).background(bg).cornerRadius(22.dp)
                                    .gPadding(horizontal = 14.dp)
                                    .clickable(actionRunCallback<TapHabitAction>(actionParametersOf(HabitIdKey to h.id))),
                                verticalAlignment = GAlignment.CenterVertically,
                            ) {
                                Text(
                                    listOf(h.emoji, h.name).filter { it.isNotBlank() }.joinToString("  "),
                                    style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    modifier = GlanceModifier.defaultWeight(),
                                )
                                Text(flash?.label ?: statusText(data, h, today),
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

// --- Single-habit widget (round) -------------------------------------------------

class HabitWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        HabitStore.init(context)
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val data by HabitStore.data.collectAsState()
            val today by HabitStore.day.collectAsState()
            val anim by WidgetAnim.state.collectAsState()
            val habitId = Widgets.habitFor(context, appWidgetId)
            val h = habitId?.let { hid -> data.habits.firstOrNull { it.id == hid } }
            if (h == null) {
                Box(
                    GlanceModifier.gFillMaxSize().background(wBg).cornerRadius(100.dp)
                        .clickable(actionStartActivity(
                            Intent(context, WidgetConfigActivity::class.java)
                                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )),
                    contentAlignment = GAlignment.Center,
                ) {
                    Text("Pick a\nhabit", style = TextStyle(color = wSecondary, fontSize = 12.sp, textAlign = TextAlign.Center))
                }
            } else {
                RoundContent(context, data, h, today, anim[h.id])
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun RoundContent(context: Context, data: HabitData, h: Habit, today: LocalDate, flash: WidgetAnim.Frame?) {
        val size = LocalSize.current
        val side = minOf(size.width, size.height)
        val px = (side.value * context.resources.displayMetrics.density).toInt().coerceIn(96, 420)
        val count = data.count(h.id, today)
        val over = h.isLimit && count > Stats.dailyLimit(h, today)
        val filled = !h.isLimit && Stats.isDone(data, h, today)
        val ratio = flash?.let { it.from + (it.to - it.from) * it.frame / WidgetAnim.FRAMES } ?: ringRatio(data, h, today)
        val bmp = ringBitmap(px, ratio, habitColor(h).toArgb(), filled, over, isNight(context))
        val onDisc = if (filled || over) wWhite else wText
        val subtle = if (filled || over) fixed(Color(0xCCFFFFFF)) else wSecondary

        val big = when {
            flash != null -> flash.label
            h.type == HabitType.CHECK -> h.emoji.ifBlank { if (filled) "✓" else "○" }
            else -> "$count"
        }
        val small = when (h.type) {
            HabitType.CHECK -> h.name
            HabitType.COUNT -> listOf(h.emoji, "/${h.target}").filter { it.isNotBlank() }.joinToString(" ")
            HabitType.LIMIT -> listOf(h.emoji, "max ${Stats.dailyLimit(h, today)}").filter { it.isNotBlank() }.joinToString(" ")
        }
        Box(
            GlanceModifier.gFillMaxSize()
                .clickable(actionRunCallback<TapHabitAction>(actionParametersOf(HabitIdKey to h.id))),
            contentAlignment = GAlignment.Center,
        ) {
            Image(
                provider = ImageProvider(bmp),
                contentDescription = h.name,
                modifier = GlanceModifier.size(side),
                contentScale = ContentScale.Fit,
            )
            Column(horizontalAlignment = GAlignment.CenterHorizontally, verticalAlignment = GAlignment.CenterVertically) {
                Text(big, maxLines = 1, style = TextStyle(color = onDisc, fontSize = (side.value * 0.30f).sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
                Text(small, maxLines = 1, style = TextStyle(color = subtle, fontSize = (side.value * 0.12f).coerceAtLeast(9f).sp,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                    modifier = GlanceModifier.width(side * 0.7f))
            }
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
