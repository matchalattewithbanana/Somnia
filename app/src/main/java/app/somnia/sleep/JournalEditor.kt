package app.somnia.sleep

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.somnia.sleep.tracking.SleepInterval
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

private val editorFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT)

@Composable
internal fun JournalEditor(initial: SleepInterval, editing: Boolean, onClose: () -> Unit,
    onSave: (SleepInterval) -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    fun display(ms: Long) = editorFormat.format(Instant.ofEpochMilli(ms).atZone(zone))
    var start by remember(initial) { mutableStateOf(display(initial.start)) }
    var end by remember(initial) { mutableStateOf(display(initial.end)) }
    var error by remember { mutableStateOf<String?>(null) }
    fun parse(value: String): Long {
        val local = LocalDateTime.parse(value.trim(), editorFormat)
        val offsets = zone.rules.getValidOffsets(local)
        require(offsets.size == 1) { "This local time is ambiguous or does not exist." }
        return local.toInstant(offsets.single()).toEpochMilli()
    }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(if (editing) "Edit sleep" else "Add sleep") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Use YYYY-MM-DD HH:mm (24-hour time). Time zone: ${zone.id}")
                OutlinedTextField(start, { start = it; error = null }, label = { Text("Sleep start") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(end, { end = it; error = null }, label = { Text("Wake time") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("User-entered sleep takes precedence over overlapping automatic estimates.")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    val interval = SleepInterval(parse(start), parse(end))
                    require(interval.start > 0 && interval.end > interval.start &&
                        interval.end <= System.currentTimeMillis() && interval.end - interval.start <= 48 * 3600000L) {
                        "Choose a past interval of at most 48 hours."
                    }
                    onSave(interval)
                } catch (e: DateTimeException) { error = "Enter a valid date and time." }
                catch (e: IllegalArgumentException) { error = e.message ?: "Invalid interval." }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}
