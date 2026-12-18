package com.zolehlin.autocall

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import android.telecom.TelecomManager
import android.widget.Toast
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.text.DateFormat
import java.util.Date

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

fun placeCallNow(context: Context, number: String): Boolean {
    if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) !=
        PackageManager.PERMISSION_GRANTED
    ) return false
    return try {
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        telecom.placeCall(Uri.fromParts("tel", number, null), Bundle())
        true
    } catch (e: Exception) {
        false
    }
}

fun openBatterySettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (e: Exception) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.packageName)
                )
            )
        } catch (e2: Exception) {
            e2.printStackTrace()
        }
    }
}

fun openNotificationSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        context.startActivity(intent)
    } catch (e: Exception) {
        e.printStackTrace()
    }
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
    val activity = context as ComponentActivity
    val schedules = remember {
        mutableStateListOf<CallSchedule>().apply { addAll(ScheduleStore.load(context)) }
    }
    var showDialog by remember { mutableStateOf(false) }
    var dialogFor by remember { mutableStateOf<CallSchedule?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }

    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> tick++ }

    fun persist() {
        ScheduleStore.save(context, schedules.toList())
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(ScheduleStore.toJson(schedules.toList()).toByteArray())
                }
                Toast.makeText(context, "Backup saved", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Backup failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                val list = ScheduleStore.fromJson(text)
                schedules.forEach { Scheduler.cancel(context, it) }
                schedules.clear()
                schedules.addAll(list)
                persist()
                list.forEach { Scheduler.schedule(context, it) }
                Toast.makeText(context, "Restored " + list.size + " calls", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "That file is not an Autocall backup", Toast.LENGTH_LONG).show()
            }
        }
    }

    val refresh = tick
    val callMissing = listOf(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CALL_LOG
    ).filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    val notifOk = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val batteryOk = pm.isIgnoringBatteryOptimizations(context.packageName)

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
        Row {
            TextButton(onClick = { showHistory = true }) { Text("History", color = IceWhite) }
            TextButton(onClick = { exportLauncher.launch("autocall-backup.json") }) {
                Text("Backup", color = IceWhite)
            }
            TextButton(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
            ) { Text("Restore", color = IceWhite) }
        }
        Spacer(Modifier.height(8.dp))

        if (callMissing.isNotEmpty() || !notifOk || !batteryOk) {
            GlassPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("Needs attention", fontWeight = FontWeight.Medium, color = Danger)
                    if (callMissing.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Allow phone and call log access so calls can start and redial.",
                            color = IceWhite
                        )
                        Spacer(Modifier.height(8.dp))
                        GlassButton("Allow") {
                            val ask = callMissing.toMutableList()
                            if (!notifOk) ask.add(Manifest.permission.POST_NOTIFICATIONS)
                            launcher.launch(ask.toTypedArray())
                        }
                    }
                    if (!notifOk) {
                        Spacer(Modifier.height(12.dp))
                        Text("Turn on notifications to see each call result.", color = IceWhite)
                        Spacer(Modifier.height(8.dp))
                        GlassButton("Notification settings") { openNotificationSettings(context) }
                    }
                    if (!batteryOk) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Battery saving can stop calls while you sleep. Find Autocall in the list and set it to Not optimized or Unrestricted.",
                            color = IceWhite
                        )
                        Spacer(Modifier.height(8.dp))
                        GlassButton("Open battery settings") { openBatterySettings(context) }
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
                    onEdit = {
                        dialogFor = s
                        showDialog = true
                    },
                    onCallNow = {
                        if (!placeCallNow(context, s.number)) {
                            Toast.makeText(context, "Allow phone access first", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onPause = { ms ->
                        val until = if (ms == 0L) 0L else System.currentTimeMillis() + ms
                        val index = schedules.indexOfFirst { it.id == s.id }
                        if (index >= 0) schedules[index] = s.copy(pausedUntil = until)
                        persist()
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
        GlassButton("Add call", Modifier.fillMaxWidth()) {
            dialogFor = null
            showDialog = true
        }
    }

    if (showDialog) {
        ScheduleDialog(
            initial = dialogFor,
            onDismiss = { showDialog = false },
            onSave = { s ->
                val index = schedules.indexOfFirst { it.id == s.id }
                if (index >= 0) {
                    Scheduler.cancel(context, schedules[index])
                    schedules[index] = s
                } else {
                    schedules.add(s)
                }
                persist()
                Scheduler.schedule(context, s)
                showDialog = false
            }
        )
    }

    if (showHistory) {
        HistoryDialog(onDismiss = { showHistory = false })
    }
}

@Composable
fun ScheduleCard(
    s: CallSchedule,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onCallNow: () -> Unit,
    onPause: (Long) -> Unit,
    onDelete: () -> Unit
) {
    val tone = if (s.enabled) IceWhite else IceWhite.copy(alpha = 0.45f)
    val paused = s.pausedUntil > System.currentTimeMillis()
    var menuOpen by remember { mutableStateOf(false) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val tight = PaddingValues(horizontal = 8.dp)

    GlassPanel(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                    if (s.backupNumber.isNotBlank()) {
                        Text(
                            "Backup: " + s.backupName.ifBlank { s.backupNumber },
                            color = Muted
                        )
                    }
                    if (paused) {
                        Text("Paused until " + fmt.format(Date(s.pausedUntil)), color = Danger)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(s.name, fontWeight = FontWeight.Medium, color = tone)
                    Text(s.number, color = Muted)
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
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onEdit, contentPadding = tight) {
                    Text("Edit", color = IceWhite)
                }
                TextButton(onClick = onCallNow, contentPadding = tight) {
                    Text("Call now", color = IceWhite)
                }
                Box {
                    TextButton(onClick = { menuOpen = true }, contentPadding = tight) {
                        Text(if (paused) "Paused" else "Pause", color = IceWhite)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Pause 1 day") },
                            onClick = { menuOpen = false; onPause(24L * 3600 * 1000) }
                        )
                        DropdownMenuItem(
                            text = { Text("Pause 3 days") },
                            onClick = { menuOpen = false; onPause(3L * 24 * 3600 * 1000) }
                        )
                        DropdownMenuItem(
                            text = { Text("Pause 1 week") },
                            onClick = { menuOpen = false; onPause(7L * 24 * 3600 * 1000) }
                        )
                        DropdownMenuItem(
                            text = { Text("Resume now") },
                            onClick = { menuOpen = false; onPause(0L) }
                        )
                    }
                }
                TextButton(onClick = onDelete, contentPadding = tight) {
                    Text("Delete", color = Danger)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleDialog(
    initial: CallSchedule?,
    onDismiss: () -> Unit,
    onSave: (CallSchedule) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var number by remember { mutableStateOf(initial?.number ?: "") }
    var days by remember { mutableStateOf(initial?.days?.toSet() ?: emptySet<Int>()) }
    var useStop by remember { mutableStateOf((initial?.stopHour ?: -1) >= 0) }
    var backupName by remember { mutableStateOf(initial?.backupName ?: "") }
    var backupNumber by remember { mutableStateOf(initial?.backupNumber ?: "") }
    val timeState = rememberTimePickerState(
        initialHour = initial?.hour ?: 8,
        initialMinute = initial?.minute ?: 0,
        is24Hour = false
    )
    val stopState = rememberTimePickerState(
        initialHour = initial?.stopHour?.takeIf { it >= 0 } ?: 8,
        initialMinute = initial?.stopMinute?.takeIf { it >= 0 } ?: 5,
        is24Hour = false
    )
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

    var pickTarget by remember { mutableIntStateOf(0) }
    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(Phone.NUMBER, Phone.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val picked = (c.getString(0) ?: "").filter { it.isDigit() || it == '+' }
                        val label = c.getString(1) ?: ""
                        if (pickTarget == 0) {
                            number = picked
                            if (name.isBlank()) name = label
                        } else {
                            backupNumber = picked
                            if (backupName.isBlank()) backupName = label
                        }
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Could not read that contact. Type the number instead.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun pick(target: Int) {
        pickTarget = target
        try {
            pickLauncher.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
        } catch (e: Exception) {
            Toast.makeText(context, "No contacts app found", Toast.LENGTH_SHORT).show()
        }
    }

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
                Text(
                    if (initial == null) "New call" else "Edit call",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Light,
                    color = IceWhite
                )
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
                TextButton(onClick = { pick(0) }) {
                    Text("Pick from contacts", color = Muted)
                }
                Spacer(Modifier.height(6.dp))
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
                    Spacer(Modifier.height(16.dp))
                    Text("Backup person (optional)", color = IceWhite)
                    Text(
                        "Called once if nobody answers by the stop time.",
                        fontSize = 12.sp,
                        color = Muted
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = backupName,
                        onValueChange = { backupName = it },
                        label = { Text("Backup name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = backupNumber,
                        onValueChange = { backupNumber = it },
                        label = { Text("Backup number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { pick(1) }) {
                        Text("Pick from contacts", color = Muted)
                    }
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
                    val id = initial?.id ?: (System.currentTimeMillis() % 1000000000L).toInt()
                    onSave(
                        CallSchedule(
                            id,
                            name.ifBlank { number.trim() },
                            number.trim(),
                            timeState.hour,
                            timeState.minute,
                            days.toList(),
                            initial?.enabled ?: true,
                            if (useStop) stopState.hour else -1,
                            if (useStop) stopState.minute else -1,
                            initial?.pausedUntil ?: 0L,
                            if (useStop) backupName.trim() else "",
                            if (useStop) backupNumber.trim() else ""
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun HistoryDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf(HistoryStore.load(context)) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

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
                    .padding(20.dp)
            ) {
                Text("Call history", fontSize = 26.sp, fontWeight = FontWeight.Light, color = IceWhite)
                Spacer(Modifier.height(12.dp))
                if (items.isEmpty()) {
                    Text("Nothing yet. Results appear here after each call.", color = Muted)
                }
                items.forEach { h ->
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(
                            h.name.ifBlank { h.number },
                            color = IceWhite,
                            fontWeight = FontWeight.Medium
                        )
                        Text(h.result, color = Muted)
                        Text(fmt.format(Date(h.time)), color = Muted, fontSize = 12.sp)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {
                    HistoryStore.clear(context)
                    items = emptyList()
                }) { Text("Clear", color = Danger) }
                Spacer(Modifier.width(8.dp))
                GlassButton("Close") { onDismiss() }
            }
        }
    }
}
