package app.somnia.sleep

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.somnia.sleep.tracking.*
import kotlinx.coroutines.*

@Composable
internal fun DataScreen(store: SleepStore, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    BackHandler { if (!busy) onBack() }

    fun run(action: suspend () -> String) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try { message = action() }
            catch (e: CancellationException) { throw e }
            catch (e: IllegalArgumentException) { message = e.message ?: "Invalid data." }
            catch (_: Exception) { message = "Operation failed. Check the selected file or try again." }
            finally { busy = false }
        }
    }
    suspend fun write(uri: Uri, json: Boolean): String {
        val entries = store.exportJournal()
        withContext(Dispatchers.IO) {
            val data = if (json) JournalBackupCodec.encode(entries) else journalCsv(entries)
            context.contentResolver.openOutputStream(uri, "wt")?.use {
                it.write(data.toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open output.")
        }
        return "Exported ${entries.size} records."
    }

    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { run { write(it, true) } }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { run { write(it, false) } }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingImport = uri
    }

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(enabled = !busy, onClick = onBack) { Text("Back to journal") }
            Text("Data & privacy", style = MaterialTheme.typography.headlineLarge)
            Text("Your recorded journal stays on this device unless you explicitly export it.")
            Button(enabled = !busy, onClick = { backup.launch("somnia-journal.json") }) { Text("Back up journal (JSON)") }
            OutlinedButton(enabled = !busy, onClick = { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Restore journal (JSON)") }
            OutlinedButton(enabled = !busy, onClick = { csv.launch("somnia-journal.csv") }) { Text("Export spreadsheet CSV") }
            Text("Backups contain recorded intervals and source labels only. Raw sensor evidence, dismissed intervals, preferences and permissions are not included. Files are not encrypted; choose a trusted destination.")
            HorizontalDivider()
            Text("Clear history", style = MaterialTheme.typography.titleLarge)
            Text("Deletes all stored sleep records, raw observations, suggestions, diagnostics and prior dismissal decisions. Tracking preferences stay unchanged; new events may still be recorded.")
            OutlinedButton(enabled = !busy, onClick = { confirmClear = true }) {
                Text("Clear all sleep history", color = MaterialTheme.colorScheme.error)
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let { Text(it) }
        }
    }

    pendingImport?.let { uri ->
        AlertDialog(onDismissRequest = { pendingImport = null },
            title = { Text("Restore journal?") },
            text = { Text("Merge records into this journal. Exact time matches are skipped. If intervals conflict, the entire import is rejected.") },
            confirmButton = { TextButton(onClick = {
                pendingImport = null
                run {
                    val rows = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use(JournalBackupCodec::decode)
                            ?: error("Unable to open backup.")
                    }
                    val plan = store.importJournal(rows)
                    "Imported ${plan.additions.size} records; skipped ${plan.duplicates} duplicates."
                }
            }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } })
    }
    if (confirmClear) {
        AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text("Permanently clear history?") },
            text = { Text("This cannot be undone. Export a backup first if needed. Exported files are not deleted. Tracking remains enabled if it was enabled before.") },
            confirmButton = { TextButton(onClick = {
                confirmClear = false
                run { store.clearHistory(); "Stored sleep history cleared." }
            }) { Text("Clear history", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } })
    }
}
