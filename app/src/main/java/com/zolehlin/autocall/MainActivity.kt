package com.zolehlin.autocall

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val Obsidian = Color(0xFF050508)
private val IceWhite = Color(0xFFF2F3FA)
private val Muted = Color(0xFFA9ABC2)
private val Danger = Color(0xFFFF8A8A)

private val ObsidianScheme = darkColorScheme(
    primary = Color(0xFFE8EAFF),
    onPrimary = Color(0xFF0A0A0F),
    primaryContainer = Color(0xFF3A3F66),
    onPrimaryContainer = Color(0xFFE8EAFF),
    secondaryContainer = Color(0xFF2A2D4A),
    onSecondaryContainer = Color(0xFFE8EAFF),
    background = Obsidian,
    onBackground = IceWhite,
    surface = Color(0xFF0B0B10),
    onSurface = IceWhite,
    surfaceVariant = Color(0xFF1B1C26),
    onSurfaceVariant = Muted,
    surfaceContainerHighest = Color(0xFF232433),
    outline = Color(0xFF5A5C75),
    error = Danger
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            MaterialTheme(colorScheme = ObsidianScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent,
                    contentColor = IceWhite
                ) {
                    ObsidianBackground {
                        AutocallScreen()
                    }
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

fun timeText(hour: Int, minute: Int): String {
    val h = if (hour % 12 == 0) 12 else hour % 12
    return String.format("%d:%02d %s", h, minute, if (hour < 12) "AM" else "PM")
}

@Composable
fun ObsidianBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B0B12), Obsidian, Color(0xFF020203))
                )
            )
            .drawBehind {
                val r = size.width * 0.9f
                val c1 = Offset(size.width * 0.9f, size.height * 0.08f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0x405A5CFF), Color.Transparent),
                        center = c1,
                        radius = r
                    ),
                    radius = r,
                    center = c1
                )
                val c2 = Offset(size.width * 0.05f, size.height * 0.85f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0x3329B6FF), Color.Transparent),
                        center = c2,
                        radius = r
                    ),
                    radius = r,
                    center = c2
                )
            },
        content = content
    )
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    corner: Dp = 26.dp,
    strong: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(corner)
    val fill = if (strong) {
        listOf(Color(0xFF191A24), Color(0xFF0D0E15))
    } else {
        listOf(Color(0x1FFFFFFF), Color(0x0AFFFFFF))
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(fill))
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(Color(0x59FFFFFF), Color(0x0DFFFFFF), Color(0x26FFFFFF))
                ),
                shape
            ),
        content = content
    )
}

@Composable
fun GlassButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    val tone = if (enabled) IceWhite else IceWhite.copy(alpha = 0.35f)
    Box(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0x40FFFFFF), Color(0x14FFFFFF))))
            .border(
                1.dp,
                Brush.linearGradient(listOf(Color(0x80FFFFFF), Color(0x1AFFFFFF))),
                shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = tone, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun AutocallScreen() {
    val context = LocalContext.current
    val schedules = remember {
        mutableStateListOf<CallSchedule>().apply { addAll(ScheduleStore.load(context)) }
    }
    var showDialog by remember { mutableStateOf(false) }

    fun permsGranted(): Boolean =
        context.checkSelfPermission(Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    var hasPermission by remember { mutableStateOf(permsGranted()) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> hasPermission = permsGranted() }

    fun persist() {
        ScheduleStore.save(context, schedules.toList())
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("Autocall", fontSize = 40.sp, fontWeight = FontWeight.Light, color = IceWhite)
        val active = schedules.count { it.enabled }
        Text(
            if (schedules.isEmpty()) "No calls scheduled" else "$active of ${schedules.size} active",
            color = Muted
        )
        Spacer(Modifier.height(20.dp))

        if (!hasPermission) {
            GlassPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        "Allow phone and call log access so calls can start and redial.",
                        color = IceWhite
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassButton("Allow") {
                        launcher.launch(
                            arrayOf(
                                Manifest.permission.CALL_PHONE,
                                Manifest.permission.READ_CALL_LOG
                            )
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (schedules.isEmpty()) {
            GlassPanel(Modifier.fillMaxWidth()) {
                Text(
                    "Tap Add call to schedule your first call.",
                    color = Muted,
                    modifier = Modifier.padding(20.dp)
                )
            }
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

        Spacer(Modifier.height(12.dp))
        GlassButton("Add call", Modifier.fillMaxWidth()) { showDialog = true }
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
    val tone = if (s.enabled) IceWhite else IceWhite.copy(alpha = 0.45f)
    GlassPanel(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    timeText(s.hour, s.minute),
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Light,
                    color = tone
                )
                Text(daysText(s.days), color = Muted)
                if (s.stopHour >= 0) {
                    Text("Redials until " + timeText(s.stopHour, s.stopMinute), color = Muted)
                }
                Spacer(Modifier.height(8.dp))
                Text(s.name, fontWeight = FontWeight.Medium, color = tone)
                Text(s.number, color = Muted)
                TextButton(onClick = onDelete) { Text("Delete", color = Danger) }
            }
            Switch(
                checked = s.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Obsidian,
                    checkedTrackColor = Color(0xFFE8EAFF),
                    checkedBorderColor = Color.Transparent,
                    uncheckedThumbColor = Color(0xFF8E90A8),
                    uncheckedTrackColor = Color(0x1AFFFFFF),
                    uncheckedBorderColor = Color(0x40FFFFFF)
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDialog(onDismiss: () -> Unit, onSave: (CallSchedule) -> Unit) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(setOf<Int>()) }
    var useStop by remember { mutableStateOf(false) }
    val timeState = rememberTimePickerState(initialHour = 8, initialMinute = 0, is24Hour = false)
    val stopState = rememberTimePickerState(initialHour = 8, initialMinute = 5, is24Hour = false)
    val canSave = number.isNotBlank() && days.isNotEmpty()
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = IceWhite,
        unfocusedTextColor = IceWhite,
        focusedBorderColor = Color(0xCCFFFFFF),
        unfocusedBorderColor = Color(0x40FFFFFF),
        focusedLabelColor = IceWhite,
        unfocusedLabelColor = Muted,
        cursorColor = IceWhite
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassPanel(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            strong = true
        ) {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Text("New call", fontSize = 26.sp, fontWeight = FontWeight.Light, color = IceWhite)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text("Phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                Text("Call time", color = Muted)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimeInput(state = timeState)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    dayOptions.forEach { (label, value) ->
                        val selected = days.contains(value)
                        val chipShape = RoundedCornerShape(12.dp)
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(chipShape)
                                .background(
                                    if (selected) {
                                        Brush.linearGradient(
                                            listOf(Color(0xFFF4F5FF), Color(0xFFB9BCFF))
                                        )
                                    } else {
                                        Brush.linearGradient(
                                            listOf(Color(0x24FFFFFF), Color(0x0DFFFFFF))
                                        )
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (selected) Color.Transparent else Color(0x33FFFFFF),
                                    chipShape
                                )
                                .clickable { days = if (selected) days - value else days + value }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label.take(1),
                                color = if (selected) Obsidian else Muted,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (days.isEmpty()) "Pick at least one day to save"
                    else "Repeats on the days you picked",
                    fontSize = 12.sp,
                    color = if (days.isEmpty()) Danger else Muted
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Stop time", Modifier.weight(1f), color = IceWhite)
                    Switch(
                        checked = useStop,
                        onCheckedChange = { useStop = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Obsidian,
                            checkedTrackColor = Color(0xFFE8EAFF),
                            checkedBorderColor = Color.Transparent,
                            uncheckedThumbColor = Color(0xFF8E90A8),
                            uncheckedTrackColor = Color(0x1AFFFFFF),
                            uncheckedBorderColor = Color(0x40FFFFFF)
                        )
                    )
                }
                if (useStop) {
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TimeInput(state = stopState)
                    }
                    Text(
                        "If nobody answers, it redials about every minute until this time.",
                        fontSize = 12.sp,
                        color = Muted
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = Muted) }
                Spacer(Modifier.width(8.dp))
                GlassButton("Save", enabled = canSave) {
                    val id = (System.currentTimeMillis() % 1000000000L).toInt()
                    onSave(
                        CallSchedule(
                            id,
                            name.ifBlank { number.trim() },
                            number.trim(),
                            timeState.hour,
                            timeState.minute,
                            days.toList(),
                            true,
                            if (useStop) stopState.hour else -1,
                            if (useStop) stopState.minute else -1
                        )
                    )
                }
            }
        }
    }
}
