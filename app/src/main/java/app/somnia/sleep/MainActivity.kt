package app.somnia.sleep

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.somnia.sleep.tracking.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private var phoneState by mutableStateOf(PhoneTrackingState(false, false, 0))
    private var reportNow by mutableLongStateOf(System.currentTimeMillis())
    private var reportZone by mutableStateOf(ZoneId.systemDefault())
    private val store by lazy { SleepStore(applicationContext) }
    override fun onResume() {
        super.onResume()
        reportNow = System.currentTimeMillis()
        reportZone = ZoneId.systemDefault()
        SleepTracking.refresh(applicationContext)
        phoneState = PhoneTracking.state(applicationContext)
        PhoneTracking.refresh(applicationContext)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                val tracking by SleepTracking.state.collectAsStateWithLifecycle()
                val journal by store.journal.collectAsStateWithLifecycle(JournalSnapshot(emptyList(), emptyList(), 0))
                val delivery by store.delivery.collectAsStateWithLifecycle(null)
                val scope = rememberCoroutineScope()
                val preferences = remember { getSharedPreferences("journal_display", MODE_PRIVATE) }
                var goalMinutes by remember { mutableIntStateOf(preferences.getInt("goal_minutes", 480).coerceIn(240, 720)) }
                var showStatistics by rememberSaveable { mutableStateOf(false) }
                var showData by rememberSaveable { mutableStateOf(false) }
                BackHandler(enabled = showStatistics) { showStatistics = false }
                if (showData) {
                    DataScreen(store, onBack = { showData = false })
                } else if (showStatistics) {
                    LaunchedEffect(journal.entries) {
                        while (true) {
                            reportNow = System.currentTimeMillis()
                            reportZone = ZoneId.systemDefault()
                            delay(60_000)
                        }
                    }
                    StatisticsScreen(journal.entries, goalMinutes, onGoal = { minutes ->
                        preferences.edit().putInt("goal_minutes", minutes).apply()
                        goalMinutes = minutes
                    }, onBack = { showStatistics = false }, now = reportNow, zone = reportZone)
                } else {
                var busy by remember { mutableStateOf(false) }
                var failure by remember { mutableStateOf<String?>(null) }
                var editor by remember { mutableStateOf<SleepInterval?>(null) }
                var editing by remember { mutableStateOf<JournalEntry?>(null) }
                var confirmation by remember { mutableStateOf<JournalCommand?>(null) }
                fun submit(command: JournalCommand) {
                    if (busy) return
                    busy = true
                    scope.launch {
                        try { store.apply(command); editor = null; editing = null }
                        catch (e: CancellationException) { throw e }
                        catch (e: IllegalArgumentException) { failure = e.message ?: "Could not save." }
                        catch (_: Exception) { failure = "Could not save your change." }
                        finally { busy = false }
                    }
                }
                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) SleepTracking.setEnabled(applicationContext, true)
                }
                JournalScreen(tracking, journal, delivery, busy, onEnable = {
                    if (SleepTracking.permitted(this)) SleepTracking.setEnabled(applicationContext, true)
                    else permission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                }, onDisable = { SleepTracking.setEnabled(applicationContext, false) },
                    phoneState = phoneState, onPhoneToggle = { enabled ->
                        scope.launch {
                            try {
                                PhoneTracking.setEnabled(applicationContext, enabled)
                                phoneState = PhoneTracking.state(applicationContext)
                                if (enabled && !phoneState.permitted) startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { failure = "Could not update phone activity tracking." }
                        }
                    }, onPhonePermission = {
                        try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                        catch (_: Exception) { failure = "Usage access settings are unavailable." }
                    },
                    onData = { showData = true }, onStatistics = {
                        reportNow = System.currentTimeMillis()
                        reportZone = ZoneId.systemDefault()
                        showStatistics = true
                    }, onAdd = {
                        editing = null
                        val end = System.currentTimeMillis() / 60000 * 60000
                        editor = SleepInterval(end - 8 * 3600000L, end)
                    }, onEdit = { editing = it; editor = it.interval },
                    onCommand = { command ->
                        when (command) {
                            is JournalCommand.Delete, is JournalCommand.Dismiss -> confirmation = command
                            else -> submit(command)
                        }
                    })
                editor?.let { initial ->
                    JournalEditor(initial, editing != null, onClose = { if (!busy) { editor = null; editing = null } },
                        onSave = { interval ->
                            submit(editing?.let { JournalCommand.Edit(it, interval) } ?: JournalCommand.Add(interval))
                        })
                }
                confirmation?.let { command ->
                    AlertDialog(onDismissRequest = { confirmation = null },
                        title = { Text(if (command is JournalCommand.Delete) "Remove sleep?" else "Dismiss estimate?") },
                        text = { Text("Automatic estimates overlapping this interval will stay hidden, including later provider updates. Raw evidence is retained. You can still add sleep manually.") },
                        confirmButton = { TextButton(onClick = { confirmation = null; submit(command) }) { Text("Confirm") } },
                        dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Cancel") } })
                }
                failure?.let { message ->
                    AlertDialog(onDismissRequest = { failure = null }, title = { Text("Unable to save") },
                        text = { Text(message) }, confirmButton = { TextButton(onClick = { failure = null }) { Text("OK") } })
                }
                }
            }
        }
    }
}

@Composable
private fun JournalScreen(tracking: TrackingState, journal: JournalSnapshot, delivery: DeliveryRow?,
    busy: Boolean, onEnable: () -> Unit, onDisable: () -> Unit,
    phoneState: PhoneTrackingState, onPhoneToggle: (Boolean) -> Unit, onPhonePermission: () -> Unit,
    onData: () -> Unit, onStatistics: () -> Unit, onAdd: () -> Unit, onEdit: (JournalEntry) -> Unit, onCommand: (JournalCommand) -> Unit) {
    val candidates = journal.candidates
    val date = DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Somnia", style = MaterialTheme.typography.headlineLarge)
                Text("Your automatic sleep journal")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy, onClick = onAdd) { Text("Add sleep") }
                    OutlinedButton(enabled = !busy, onClick = onStatistics) { Text("Statistics") }
                }
                TextButton(enabled = !busy, onClick = onData) { Text("Data & privacy") }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(when (tracking.phase) {
                            TrackingPhase.OFF -> "Tracking off"
                            TrackingPhase.PENDING -> "Updating tracking"
                            TrackingPhase.REGISTERED -> "Tracking registered"
                            TrackingPhase.NEEDS_PERMISSION -> "Activity permission required"
                            TrackingPhase.ERROR -> "Tracking update failed"
                        })
                        Text("Sleep estimates arrive after detection. No sleep stages are measured.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (tracking.phase != TrackingPhase.REGISTERED)
                                Button(enabled = tracking.phase != TrackingPhase.PENDING, onClick = onEnable) { Text(if (tracking.enabled) "Retry" else "Enable tracking") }
                            if (tracking.enabled)
                                OutlinedButton(onClick = onDisable) { Text("Disable") }
                            else if (tracking.phase == TrackingPhase.ERROR)
                                OutlinedButton(onClick = onDisable) { Text("Retry stopping") }
                        }
                        Text(delivery?.let { "Last event: ${date.format(Instant.ofEpochMilli(it.received))}" } ?: "No events received yet")
                        delivery?.lastNotDetected?.let { Text("Last no-detection report: ${date.format(Instant.ofEpochMilli(it))}") }
                        delivery?.lastInvalid?.let { Text("Last invalid evidence: ${date.format(Instant.ofEpochMilli(it))}") }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Phone-only tracking", style = MaterialTheme.typography.titleMedium)
                        Text("Optional. Uses screen-on/off times from Android usage access, without storing app names. Inactivity is not proof of sleep.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (phoneState.enabled) "Enabled" else "Disabled")
                            Switch(checked = phoneState.enabled, onCheckedChange = onPhoneToggle)
                        }
                        if (phoneState.enabled && !phoneState.permitted) {
                            Text("Usage access required")
                            TextButton(onClick = onPhonePermission) { Text("Open settings") }
                        } else if (phoneState.enabled) {
                            Text("Background scans are approximate. Past suggestions remain when disabled.")
                        }
                    }
                }
            }
            if (candidates.isNotEmpty()) {
                item {
                    Text("Possible sleep", style = MaterialTheme.typography.titleLarge)
                    Text("Experimental estimates, not included in your sleep totals.")
                }
                items(candidates.sortedByDescending { it.end }, key = { "candidate:${it.start}:${it.end}" }) { candidate ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            val minutes = candidate.durationMillis / 60000
                            Text(if (candidate.source == CandidateSource.PHONE_INACTIVITY) "Phone inactivity · possible sleep" else if (candidate.shortEpisode) "Possible short sleep / nap" else "Possible sleep")
                            Text("${minutes / 60}h ${minutes % 60}m")
                            Text("${date.format(Instant.ofEpochMilli(candidate.start))} — ${date.format(Instant.ofEpochMilli(candidate.end))}")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(enabled = !busy, onClick = { onCommand(JournalCommand.Accept(candidate)) }) { Text("Accept") }
                                TextButton(enabled = !busy, onClick = { onCommand(JournalCommand.Dismiss(candidate)) }) { Text("Dismiss") }
                            }
                        }
                    }
                }
            }
            item { Text("Sleep history", style = MaterialTheme.typography.titleLarge) }
            if (journal.conflicts > 0) item {
                Text("${journal.conflicts} overlapping estimates retained; the journal shows only non-overlapping selections.")
            }
            if (journal.entries.isEmpty()) item { Text("No recorded sleep yet.") }
            items(journal.entries, key = { it.id }) { session ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        val minutes = session.durationMillis / 60000
                        Text("${minutes / 60}h ${minutes % 60}m", style = MaterialTheme.typography.headlineSmall)
                        Text("${date.format(Instant.ofEpochMilli(session.interval.start))} — ${date.format(Instant.ofEpochMilli(session.interval.end))}")
                        Text(when (session.source) {
                            ManualSource.MANUAL -> "Manually logged"
                            ManualSource.CORRECTED -> "User corrected"
                            ManualSource.ACCEPTED -> "User accepted estimate"
                            null -> if (session.incomplete) "Estimated · missing data" else "Estimated · device sensors"
                        })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(enabled = !busy, onClick = { onEdit(session) }) { Text("Edit") }
                            TextButton(enabled = !busy, onClick = { onCommand(JournalCommand.Delete(session)) }) { Text("Remove") }
                        }
                    }
                }
            }
        }
    }
}
