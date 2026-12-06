package app.habits

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.habits.data.HabitStore
import app.habits.reminder.Reminders
import app.habits.ui.DetailScreen
import app.habits.ui.EditScreen
import app.habits.ui.HabitsTheme
import app.habits.ui.SettingsScreen
import app.habits.ui.TodayScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        HabitStore.init(this)
        Reminders.ensureChannel(this)
        Reminders.scheduleAll(this)
        setContent {
            HabitsTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { App() }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        HabitStore.touchDay() // new day since the app was last open
    }
}

private fun NavHostController.popIf(prefix: String) {
    if (currentBackStackEntry?.destination?.route?.startsWith(prefix) == true) popBackStack()
}

@androidx.compose.runtime.Composable
private fun App() {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "today") {
        composable("today") {
            TodayScreen(
                onOpen = { nav.navigate("habit/${it.id}") },
                onNew = { nav.navigate("edit/new") },
                onSettings = { nav.navigate("settings") },
            )
        }
        composable("habit/{id}") { e ->
            val id = e.arguments?.getString("id").orEmpty()
            DetailScreen(id, onBack = { nav.popIf("habit") }, onEdit = { nav.navigate("edit/$id") })
        }
        composable("edit/{id}") { e ->
            val id = e.arguments?.getString("id")?.takeUnless { it == "new" }
            EditScreen(
                id,
                onDone = { nav.popIf("edit") },
                onDeleted = { nav.popBackStack("today", inclusive = false) },
            )
        }
        composable("settings") {
            SettingsScreen(onBack = { nav.popIf("settings") }, onOpen = { nav.navigate("habit/$it") })
        }
    }
}
