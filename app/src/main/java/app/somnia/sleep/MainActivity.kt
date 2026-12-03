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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.somnia.sleep.tracking.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private val store by lazy { SleepStore(applicationContext) }
    override fun onResume() {
        super.onResume()
        SleepTracking.refresh(applicationContext)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (androidx.compose.foundation.isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                val tracking by SleepTracking.state.collectAsStateWithLifecycle()
                val history by store.history.collectAsStateWithLifecycle(ReconciledHistory(emptyList(), 0))
                val delivery by store.delivery.collectAsStateWithLifecycle(null)
                val candidates by store.candidates.collectAsStateWithLifecycle(emptyList())
                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) SleepTracking.setEnabled(applicationContext, true)
                }
                JournalScreen(tracking, history, delivery, candidates, onEnable = {
                    if (SleepTracking.permitted(this)) SleepTracking.setEnabled(applicationContext, true)
                    else permission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                }, onDisable = { SleepTracking.setEnabled(applicationContext, false) })
            }
        }
    }
}

@Composable
private fun JournalScreen(tracking: TrackingState, history: ReconciledHistory, delivery: DeliveryRow?,
    candidates: List<SleepCandidate>, onEnable: () -> Unit, onDisable: () -> Unit) {
    val date = DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Somnia", style = MaterialTheme.typography.headlineLarge)
                Text("Your automatic sleep journal")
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
            if (candidates.isNotEmpty()) {
                item {
                    Text("Possible sleep", style = MaterialTheme.typography.titleLarge)
                    Text("Experimental estimates, not included in your sleep totals.")
                }
                items(candidates.sortedByDescending { it.end }, key = { "candidate:${it.start}:${it.end}" }) { candidate ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            val minutes = candidate.durationMillis / 60000
                            Text(if (candidate.shortEpisode) "Possible short sleep / nap" else "Possible sleep")
                            Text("${minutes / 60}h ${minutes % 60}m")
                            Text("${date.format(Instant.ofEpochMilli(candidate.start))} — ${date.format(Instant.ofEpochMilli(candidate.end))}")
                        }
                    }
                }
            }
            item { Text("Sleep history", style = MaterialTheme.typography.titleLarge) }
            if (history.conflictingEstimates > 0) item {
                Text("${history.conflictingEstimates} overlapping estimates retained; the journal shows only non-overlapping selections.")
            }
            if (history.sessions.isEmpty()) item { Text("No recorded sleep yet.") }
            items(history.sessions, key = { "${it.start}:${it.end}" }) { session ->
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
