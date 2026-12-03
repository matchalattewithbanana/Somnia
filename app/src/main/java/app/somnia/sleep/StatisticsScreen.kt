package app.somnia.sleep

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.somnia.sleep.tracking.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun duration(millis: Long): String {
    val minutes = millis / 60_000
    return "${minutes / 60}h ${minutes % 60}m"
}

@Composable
internal fun StatisticsScreen(entries: List<JournalEntry>, goalMinutes: Int,
    onGoal: (Int) -> Unit, onBack: () -> Unit, now: Long, zone: ZoneId) {
    var dayCount by rememberSaveable { mutableIntStateOf(7) }
    var goalDialog by rememberSaveable { mutableStateOf(false) }
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val stats by produceState<SleepStatistics?>(null, entries, dayCount, goalMinutes, now, zone) {
        value = null
        value = withContext(Dispatchers.Default) {
            calculateSleepStatistics(entries, today, zone, dayCount, goalMinutes, now)
        }
    }
    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TextButton(onClick = onBack) { Text("Back to journal") }
                Text("Sleep statistics", style = MaterialTheme.typography.headlineLarge)
                Text("Recorded sleep only · today is a partial day")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 30, 90).forEach { days ->
                        FilterChip(selected = dayCount == days, onClick = { dayCount = days }, label = { Text("${days}d") })
                    }
                }
                OutlinedButton(onClick = { goalDialog = true }) { Text("Daily goal: ${duration(goalMinutes * 60_000L)}") }
            }
            val report = stats
            if (report == null) item { CircularProgressIndicator() }
            else {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Average per recorded day")
                            Text(report.averageRecordedDayMillis?.let(::duration) ?: "No data", style = MaterialTheme.typography.headlineMedium)
                            Text("Total: ${duration(report.totalMillis)}")
                            Text("Recorded days: ${report.recordedDays} / $dayCount")
                            Text("Goal reached: ${report.goalDays} recorded days")
                            Text("Days without records are excluded from the average.")
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val format = DateTimeFormatter.ofPattern("HH:mm")
                            Text("Your observed schedule", style = MaterialTheme.typography.titleLarge)
                            Text("Typical start: ${report.pattern.typicalBedtime?.format(format) ?: "Not enough consistent data"}")
                            Text("Typical wake: ${report.pattern.typicalWakeTime?.format(format) ?: "Not enough consistent data"}")
                            Text("${report.pattern.nights} qualifying main sleep records. At least five are required. This is descriptive, not a recommended schedule.")
                        }
                    }
                }
                item { Text("Daily history", style = MaterialTheme.typography.titleLarge) }
                items(report.days.asReversed(), key = { it.date.toString() }) { day ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(day.date.format(DateTimeFormatter.ofPattern("EEE, MMM d")))
                            Text(if (day.hasRecords) duration(day.millis) else "No record")
                        }
                        if (day.hasRecords) LinearProgressIndicator(
                            progress = { (day.millis.toDouble() / day.goalMillis).coerceIn(0.0, 1.0).toFloat() },
                            modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
    if (goalDialog) {
        var minutes by remember(goalMinutes) { mutableIntStateOf(goalMinutes) }
        AlertDialog(onDismissRequest = { goalDialog = false }, title = { Text("Personal sleep goal") },
            text = {
                Column {
                    Text(duration(minutes * 60_000L))
                    Slider(value = minutes.toFloat(), onValueChange = { minutes = it.toInt().coerceIn(240, 720) },
                        valueRange = 240f..720f, steps = 15)
                    Text("Your own tracking target, not a medical recommendation.")
                }
            },
            confirmButton = { TextButton(onClick = { onGoal(minutes); goalDialog = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { goalDialog = false }) { Text("Cancel") } })
    }
}
