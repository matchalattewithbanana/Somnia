package app.somnia.sleep

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.somnia.sleep.tracking.SleepSession
import app.somnia.sleep.tracking.SleepStore
import app.somnia.sleep.tracking.SleepTracking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private var revision by mutableIntStateOf(0)
    override fun onResume() { super.onResume(); revision++ }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                val prefs = SleepTracking.prefs(this)
                var sessions by remember { mutableStateOf(emptyList<SleepSession>()) }
                var busy by remember { mutableStateOf(false) }
                var status by remember { mutableStateOf("") }
                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) {
                        busy = true
                        SleepTracking.enable(this) { ok ->
                            busy = false; revision++; status = if (ok) "Tracking registered" else "Registration failed — retry."
                        }
                    } else status = "Activity recognition permission denied."
                }
                LaunchedEffect(revision) {
                    sessions = withContext(Dispatchers.IO) { SleepStore(this@MainActivity).use { it.recent() } }
                }
                val enabled = prefs.getBoolean("enabled", false)
                val registered = prefs.getBoolean("registered", false) && SleepTracking.permitted(this)
                val date = DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
                Scaffold { padding ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Somnia", style = MaterialTheme.typography.headlineLarge)
                            Text("Your automatic sleep journal")
                        }
                        item {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(if (enabled && registered) "Tracking registered" else if (enabled) "Tracking needs attention" else "Tracking off")
                                    Text("Sleep estimates arrive after detection. No sleep stages are measured.")
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (!enabled || !registered) Button(enabled = !busy, onClick = {
                                            if (!SleepTracking.permitted(this@MainActivity)) permission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                            else {
                                                busy = true
                                                SleepTracking.enable(this@MainActivity) { ok ->
                                                    busy = false; revision++; status = if (ok) "Tracking registered" else "Registration failed — retry."
                                                }
                                            }
                                        }) { Text(if (enabled) "Retry" else "Enable tracking") }
                                        if (enabled) OutlinedButton(enabled = !busy, onClick = {
                                            busy = true
                                            SleepTracking.disable(this@MainActivity) { ok ->
                                                busy = false; revision++; status = if (ok) "Tracking disabled" else "Logging disabled locally; subscription removal failed."
                                            }
                                        }) { Text("Disable") }
                                    }
                                    if (status.isNotBlank()) Text(status)
                                    val last = prefs.getLong("last_delivery", 0)
                                    Text(if (last == 0L) "No events received yet" else "Last event: ${date.format(Instant.ofEpochMilli(last))}")
                                    TextButton(onClick = { revision++ }) { Text("Refresh history") }
                                }
                            }
                        }
                        item { Text("Sleep history", style = MaterialTheme.typography.titleLarge) }
                        if (sessions.isEmpty()) item { Text("No recorded sleep yet.") }
                        items(sessions, key = { "${it.start}:${it.end}" }) { session ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    val minutes = session.durationMillis / 60000
                                    Text("${minutes / 60}h ${minutes % 60}m", style = MaterialTheme.typography.headlineSmall)
                                    Text("${date.format(Instant.ofEpochMilli(session.start))} — ${date.format(Instant.ofEpochMilli(session.end))}")
                                    Text(if (session.incomplete) "Estimated · missing data" else "Estimated · device sensors")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
