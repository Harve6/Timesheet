package com.example.timesheet.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import com.example.timesheet.reminders.ReminderReceiver
import com.example.timesheet.reminders.ReminderScheduler
import com.example.timesheet.reminders.ReminderSettings
import com.example.timesheet.reminders.ReminderStore
import com.example.timesheet.ui.ImportResult
import com.example.timesheet.ui.TimesheetViewModel
import com.example.timesheet.ui.WeekSettings
import com.example.timesheet.ui.theme.AppearanceSettings
import com.example.timesheet.ui.theme.TextSize
import com.example.timesheet.ui.theme.ThemeMode
import com.example.timesheet.ui.theme.bar
import com.example.timesheet.ui.theme.onBar
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale

private enum class Which { DAILY, WEEKLY }

/** Decades of hours fit in far less; this just stops a huge wrong file from being loaded. */
private const val MAX_IMPORT_BYTES = 5_000_000

/** The stream as text, or null if it's bigger than [limit] bytes. */
private fun readTextUpTo(input: InputStream, limit: Int): String? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) return out.toString("UTF-8")
        if (out.size() + n > limit) return null
        out.write(buffer, 0, n)
    }
}

private const val PRIVACY_POLICY_URL = "https://harve6.github.io/Timesheet/privacy.html"

private fun importMessage(result: ImportResult?): String {
    if (result == null) return "That's not a TradeHours export file. Nothing was changed."
    fun days(n: Int) = if (n == 1) "1 day" else "$n days"
    return buildString {
        append("Added ").append(days(result.daysAdded)).append('.')
        if (result.daysKept > 0) append(" Left ").append(days(result.daysKept)).append(" you already had.")
        if (result.badRows > 0) append(" Couldn't read ").append(result.badRows).append(if (result.badRows == 1) " line." else " lines.")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: TimesheetViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var weekStartDay by remember { mutableIntStateOf(WeekSettings.startDay) }
    var settings by remember { mutableStateOf(ReminderStore.load(context)) }
    var notificationsOk by remember { mutableStateOf(ReminderReceiver.canNotify(context)) }
    var editingTime by remember { mutableStateOf<Which?>(null) }
    var pendingEnable by remember { mutableStateOf<Which?>(null) }

    fun update(new: ReminderSettings) {
        settings = new
        ReminderStore.save(context, new)
        ReminderScheduler.scheduleAll(context)
    }

    fun enable(which: Which) {
        update(
            when (which) {
                Which.DAILY -> settings.copy(dailyEnabled = true)
                Which.WEEKLY -> settings.copy(weeklyEnabled = true)
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOk = ReminderReceiver.canNotify(context)
        val which = pendingEnable
        pendingEnable = null
        if (granted && which != null) {
            enable(which)
        } else if (!granted) {
            Toast.makeText(context, "Turn on notifications for TradeHours to get reminders.", Toast.LENGTH_LONG).show()
        }
    }

    fun toggle(which: Which, on: Boolean) {
        if (!on) {
            update(
                when (which) {
                    Which.DAILY -> settings.copy(dailyEnabled = false)
                    Which.WEEKLY -> settings.copy(weeklyEnabled = false)
                }
            )
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && !ReminderReceiver.canNotify(context)) {
            pendingEnable = which
            permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            enable(which)
        }
    }

    // Re-check when returning from the system notification settings (and after any change here).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { notificationsOk = ReminderReceiver.canNotify(context) }
    LaunchedEffect(settings) { notificationsOk = ReminderReceiver.canNotify(context) }

    // "Export all hours": you pick where the file goes (Downloads, Google Drive...), no permissions needed.
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = try {
                val csv = viewModel.exportCsv()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) } != null
                }
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
            Toast.makeText(
                context,
                if (ok) "Hours exported." else "Couldn't save the file. Try another spot.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // "Import hours": reads a file made by Export, e.g. after moving to a new phone.
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val message = try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { readTextUpTo(it, MAX_IMPORT_BYTES) }
                }
                importMessage(text?.let { viewModel.importCsv(it) })
            } catch (e: Exception) {
                e.printStackTrace()
                "Couldn't read that file. Nothing was changed."
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (e: Exception) {
            null
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Black) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.bar,
                    titleContentColor = MaterialTheme.colorScheme.onBar
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Look", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Text size", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            TextSize.entries.forEachIndexed { index, size ->
                                SegmentedButton(
                                    selected = AppearanceSettings.textSize == size,
                                    onClick = { AppearanceSettings.setTextSize(context, size) },
                                    shape = SegmentedButtonDefaults.itemShape(index, TextSize.entries.size)
                                ) { Text(size.label, maxLines = 1) }
                            }
                        }
                        Text(
                            "Choose the size that's easiest to read. The whole app changes right away.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text("Light or dark", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ThemeMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = AppearanceSettings.themeMode == mode,
                                    onClick = { AppearanceSettings.setThemeMode(context, mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size)
                                ) { Text(mode.label, maxLines = 1) }
                            }
                        }
                        Text(
                            "Auto follows your phone's setting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text("Pay week", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Week starts on", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        val names = remember { DateFormatSymbols(Locale.getDefault()).weekdays } // index 1 = Sunday
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            WeekSettings.choices.forEachIndexed { index, day ->
                                SegmentedButton(
                                    selected = weekStartDay == day,
                                    onClick = {
                                        weekStartDay = day
                                        WeekSettings.save(context, day)
                                        viewModel.onWeekStartChanged()
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index, WeekSettings.choices.size)
                                ) { Text(names[day].take(3)) }
                            }
                        }
                        Text(
                            "Your week, its total, and your history all follow this. Saved hours don't move.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text("Reminders", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                if ((settings.dailyEnabled || settings.weeklyEnabled) && !notificationsOk) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Notifications are turned off for TradeHours, so reminders won't show.",
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            TextButton(onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                )
                            }) { Text("Open notification settings") }
                        }
                    }
                }

                // Daily
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SwitchRow(
                            title = "Daily reminder",
                            subtitle = "A nudge to log your hours. Skipped if you already logged today.",
                            checked = settings.dailyEnabled,
                            onChange = { toggle(Which.DAILY, it) }
                        )
                        if (settings.dailyEnabled) {
                            ValueRow("Time", timeText(settings.dailyHour, settings.dailyMinute)) { editingTime = Which.DAILY }
                            SwitchRow(
                                title = "Weekdays only",
                                subtitle = null,
                                checked = settings.dailyWeekdaysOnly,
                                onChange = { update(settings.copy(dailyWeekdaysOnly = it)) }
                            )
                        }
                    }
                }

                // Weekly
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SwitchRow(
                            title = "Weekly reminder",
                            subtitle = "Shows your hours so far and reminds you to copy and send them.",
                            checked = settings.weeklyEnabled,
                            onChange = { toggle(Which.WEEKLY, it) }
                        )
                        if (settings.weeklyEnabled) {
                            DayPicker(
                                day = settings.weeklyDay,
                                onPick = { update(settings.copy(weeklyDay = it)) }
                            )
                            ValueRow("Time", timeText(settings.weeklyHour, settings.weeklyMinute)) { editingTime = Which.WEEKLY }
                        }
                    }
                }

                Text(
                    "Reminders are set on your phone and never leave it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text("Your hours", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Export all hours", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Saves every day you've logged as a spreadsheet file (CSV) that opens in Excel or Google Sheets. " +
                                "Handy for taxes, checking a paycheque, or keeping a copy off your phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                exportLauncher.launch("TradeHours-$stamp.csv")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                        ) { Text("EXPORT", fontWeight = FontWeight.Bold) }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text("Import hours", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Got a new phone? Pick a file you exported to bring your hours back. " +
                                "Days you've already filled in are never changed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            // Any type: phones label CSV files in many different ways.
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                        ) { Text("IMPORT", fontWeight = FontWeight.Bold) }
                    }
                }

                Text(
                    buildString {
                        append("TradeHours")
                        if (!versionName.isNullOrBlank()) append(" ").append(versionName)
                        append("  ·  Everything stays on this phone.")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Google Play requires the policy to be reachable from inside the app. It opens in the
                // phone's browser, so the app itself still needs no internet permission.
                TextButton(
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, PRIVACY_POLICY_URL, Toast.LENGTH_LONG).show()
                        }
                    },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .padding(bottom = 8.dp)
                ) { Text("Privacy policy") }
            }
        }
    }

    editingTime?.let { which ->
        val initialHour = if (which == Which.DAILY) settings.dailyHour else settings.weeklyHour
        val initialMinute = if (which == Which.DAILY) settings.dailyMinute else settings.weeklyMinute
        val state = rememberTimePickerState(initialHour, initialMinute, DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { editingTime = null },
            title = { Text(if (which == Which.DAILY) "Daily reminder time" else "Weekly reminder time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    update(
                        when (which) {
                            Which.DAILY -> settings.copy(dailyHour = state.hour, dailyMinute = state.minute)
                            Which.WEEKLY -> settings.copy(weeklyHour = state.hour, weeklyMinute = state.minute)
                        }
                    )
                    editingTime = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { editingTime = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DayPicker(day: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val names = remember { DateFormatSymbols(Locale.getDefault()).weekdays } // index 1 = Sunday
    Box {
        ValueRow("Day", names[day]) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (Calendar.SUNDAY..Calendar.SATURDAY).forEach { d ->
                DropdownMenuItem(text = { Text(names[d]) }, onClick = {
                    onPick(d)
                    open = false
                })
            }
        }
    }
}

private fun timeText(hour: Int, minute: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }
    return java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(cal.time)
}
