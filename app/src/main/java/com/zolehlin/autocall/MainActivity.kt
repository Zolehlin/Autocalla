package com.zolehlin.autocall

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AutocallScreen()
                }
            }
        }
    }
}

val dayOptions = listOf(
    "Mon" to 2, "Tue" to 3, "Wed" to 4, "Thu" to 5,
    "Fri" to 6, "Sat" to 7, "Sun" to 1
)

fun daysText(days: List<Int>): String {
    if (days.isEmpty()) return "Once"
    if (days.size == 7) return "Every day"
    return dayOptions.filter { days.contains(it.second) }.joinToString(", ") { it.first }
}

@Composable
fun AutocallScreen() {
    val context = LocalContext.current
    val schedules = remember {
        mutableStateListOf<CallSchedule>().apply { addAll(ScheduleStore.load(context)) }
    }
    var showDialog by remember { mutableStateOf(false) }
    var hasPermission by remember {
        mutableStateOf(
            context.checkSelfPermission(Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { hasPermission = it }

    fun persist() {
        ScheduleStore.save(context, schedules.toList())
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Text("Autocall", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))

        if (!hasPermission) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Allow the phone permission so calls can start.")
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { launcher.launch(Manifest.permission.CALL_PHONE) }) {
                        Text("Allow")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (schedules.isEmpty()) {
            Text("No calls yet. Tap Add call.")
        }

        LazyColumn(Modifier.weight(1f)) {
            items(schedules, key = { it.id }) { s ->
                ScheduleCard(
                    s,
                    onToggle = { on ->
                        val updated = s.copy(enabled = on)
                        val index = schedules.indexOfFirst { it.id == s.id }
                        if (index >= 0) schedules[index] = updated
                        persist()
                        Scheduler.schedule(context, updated)
                    },
                    onDelete = {
                        Scheduler.cancel(context, s)
                        schedules.removeAll { it.id == s.id }
                        persist()
                    }
                )
            }
        }

        Button(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Add call")
        }
    }

    if (showDialog) {
        AddDialog(
            onDismiss = { showDialog = false },
            onSave = { s ->
                schedules.add(s)
                persist()
                Scheduler.schedule(context, s)
                showDialog = false
            }
        )
    }
}

@Composable
fun ScheduleCard(s: CallSchedule, onToggle: (Boolean) -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    String.format("%02d:%02d", s.hour, s.minute),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(daysText(s.days), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                Text(s.name, style = MaterialTheme.typography.titleMedium)
                Text(s.number, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onDelete) { Text("Delete") }
            }
            Switch(checked = s.enabled, onCheckedChange = onToggle)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDialog(onDismiss: () -> Unit, onSave: (CallSchedule) -> Unit) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(setOf<Int>()) }
    val timeState = rememberTimePickerState(initialHour = 8, initialMinute = 0, is24Hour = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                if (number.isNotBlank()) {
                    val id = (System.currentTimeMillis() % 1000000000L).toInt()
                    onSave(
                        CallSchedule(
                            id,
                            name.ifBlank { number.trim() },
                            number.trim(),
                            timeState.hour,
                            timeState.minute,
                            days.toList(),
                            true
                        )
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text("Phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                TimePicker(state = timeState)
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    dayOptions.forEach { (label, value) ->
                        val selected = days.contains(value)
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { days = if (selected) days - value else days + value }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label.take(1),
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (days.isEmpty()) "No days picked: calls once, then switches off"
                    else "Repeats on the days you picked",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    )
}
