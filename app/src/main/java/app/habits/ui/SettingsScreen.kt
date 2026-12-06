package app.habits.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.net.Uri
import android.widget.Toast
import app.habits.data.HabitStore
import java.time.LocalDate

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val n = LocalNeutrals.current
    val data by HabitStore.data.collectAsState()
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(HabitStore.exportJson().toByteArray()) }
        }.onSuccess { Toast.makeText(ctx, "Backup saved", Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(ctx, "Backup failed: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> pendingImport = uri }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }
        HorizontalDivider(color = n.divider)
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Item("Export backup", "Save all habits and history as a JSON file (Drive, Nextcloud, …).") {
                exporter.launch("habits-backup-${LocalDate.now()}.json")
            }
            Item("Import backup", "Replace everything on this phone with a backup file.") {
                importer.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
            HorizontalDivider(color = n.divider)
            Column(Modifier.padding(20.dp)) {
                Text("Currency", style = MaterialTheme.typography.titleMedium)
                Text("Used for habits with a price.", style = MaterialTheme.typography.bodyMedium, color = n.secondary)
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp)) {
                    listOf("€", "$", "£", "CHF ", "kr ").forEach { c ->
                        val sel = data.currency == c
                        androidx.compose.foundation.layout.Box(
                            Modifier.background(
                                if (sel) MaterialTheme.colorScheme.primary else n.hover,
                                androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                            ).clickable { HabitStore.setCurrency(ctx, c) }.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(c.trim(), color = if (sel) MaterialTheme.colorScheme.onPrimary else n.text)
                        }
                    }
                }
            }
            HorizontalDivider(color = n.divider)
            Column(Modifier.padding(20.dp)) {
                Text("Widgets", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Long-press your home screen → Widgets → Habits.\n" +
                        "• Today: all habits, tap one to check it off (counts +1).\n" +
                        "• Habit: one habit as a big button with its streak.",
                    style = MaterialTheme.typography.bodyMedium, color = n.secondary,
                )
            }
            val archived = data.habits.filter { it.archived }
            if (archived.isNotEmpty()) {
                HorizontalDivider(color = n.divider)
                Text("Archived", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 16.dp))
                archived.forEach { h ->
                    Item(listOf(h.emoji, h.name).filter { it.isNotBlank() }.joinToString("  "), "Tap to view or unarchive") { onOpen(h.id) }
                }
            }
            HorizontalDivider(color = n.divider)
            val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()
            Text("Habits ${version ?: ""}", style = MaterialTheme.typography.labelMedium, color = n.tertiary, modifier = Modifier.padding(20.dp))
        }
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace all data?") },
            text = { Text("Your current ${data.habits.size} habits and their history will be replaced by the backup.") },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val json = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Can't read file")
                        HabitStore.importJson(ctx, json)
                    }.onSuccess { Toast.makeText(ctx, "Backup restored", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(ctx, "Not a valid backup: ${it.message}", Toast.LENGTH_LONG).show() }
                    pendingImport = null
                }) { Text("Replace", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Item(title: String, subtitle: String, onClick: () -> Unit) {
    val n = LocalNeutrals.current
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = n.secondary)
    }
}
