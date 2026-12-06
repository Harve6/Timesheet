package com.example.timesheet.ui.hours

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.timesheet.data.SiteTimeEntry
import com.example.timesheet.ui.DayData
import com.example.timesheet.ui.MAX_DAY_HOURS
import com.example.timesheet.ui.TimesheetViewModel
import com.example.timesheet.ui.addDays
import com.example.timesheet.ui.buildWeekText
import com.example.timesheet.ui.cleanDecimalInput
import com.example.timesheet.ui.copyToClipboard
import com.example.timesheet.ui.formatHours
import com.example.timesheet.ui.formatMoney
import com.example.timesheet.ui.localNoon
import com.example.timesheet.ui.shareText
import com.example.timesheet.ui.theme.bar
import com.example.timesheet.ui.theme.onBar
import com.example.timesheet.ui.weekStartOf
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A copy of one row's typed values, for undoing CLEAR. */
private data class DaySnapshot(val hours: String, val site: String, val travel: Boolean, val parking: String)

/** Editable state for one row of the grid. */
private class DayState(val date: Long, initial: DayData?) {
    var hours by mutableStateOf(initial?.hours?.takeIf { it > 0 }?.let { formatHours(it) } ?: "")
    var site by mutableStateOf(initial?.site ?: "")
    var travel by mutableStateOf(initial?.travel ?: false)
    var parking by mutableStateOf(initial?.parking?.takeIf { it > 0 }?.let { formatMoney(it) } ?: "")

    fun hoursValue(): Double = hours.toDoubleOrNull() ?: 0.0

    fun toData() = DayData(
        hours = hoursValue(),
        site = site.trim(),
        travel = travel,
        parking = parking.toDoubleOrNull() ?: 0.0
    )

    fun hasExtras() = travel || (parking.toDoubleOrNull() ?: 0.0) > 0

    fun snapshot() = DaySnapshot(hours, site, travel, parking)

    fun restore(s: DaySnapshot) {
        hours = s.hours; site = s.site; travel = s.travel; parking = s.parking
    }

    fun clear() {
        hours = ""; site = ""; travel = false; parking = ""
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyHoursScreen(
    viewModel: TimesheetViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val recentSites by viewModel.recentSites.collectAsStateWithLifecycle()

    // Rows are (re)loaded from the database whenever the week changes. The grid is
    // only shown once loaded, so a blank grid can never overwrite saved hours.
    var days by remember { mutableStateOf<List<DayState>?>(null) }
    LaunchedEffect(weekStart) {
        days = null
        val saved = viewModel.loadWeek(weekStart)
        days = (0..6).map { i ->
            val date = localNoon(addDays(weekStart, i))
            DayState(date, saved[date])
        }
    }

    val rows = days
    // At the biggest text sizes there is no room to put the site beside the hours, so it drops underneath.
    val stacked = LocalDensity.current.fontScale > 1.3f
    val totalHours = rows?.sumOf { it.hoursValue() } ?: 0.0
    val daysWorked = rows?.count { it.hoursValue() > 0 } ?: 0
    val isThisWeek = weekStart == weekStartOf(today)
    val rangeFmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val rangeText = "${rangeFmt.format(Date(weekStart))} - ${rangeFmt.format(Date(addDays(weekStart, 6)))}"

    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    var optionsFor by remember { mutableStateOf<DayState?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            rangeText,
                            fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1
                        )
                        if (isThisWeek) {
                            Text("THIS WEEK", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.sp)
                        } else {
                            // Looks like a button so it's obvious it can be tapped.
                            Surface(
                                onClick = { viewModel.goToThisWeek() },
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.onBar.copy(alpha = 0.18f),
                                contentColor = MaterialTheme.colorScheme.onBar
                            ) {
                                Text(
                                    "Back to this week",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.shiftWeek(-1) }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous week", modifier = Modifier.size(44.dp))
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.shiftWeek(1) }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next week", modifier = Modifier.size(44.dp))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.bar,
                    titleContentColor = MaterialTheme.colorScheme.onBar,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBar,
                    actionIconContentColor = MaterialTheme.colorScheme.onBar
                )
            )
        },
        bottomBar = {
            Surface(tonalElevation = 8.dp, color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 64.dp),
                        enabled = rows != null && rows.any { it.hoursValue() > 0 || it.site.isNotBlank() || it.hasExtras() },
                        onClick = { showClearConfirm = true },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Text("CLEAR", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    Button(
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 64.dp),
                        enabled = rows != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.bar,
                            contentColor = MaterialTheme.colorScheme.onBar
                        ),
                        onClick = {
                            val r = rows ?: return@Button
                            val text = weekText(weekStart, r)
                            copyToClipboard(context, text, toast = false)
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val result = snackbar.showSnackbar(
                                    message = "Copied! Paste it into a text.",
                                    actionLabel = "SEND",
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) shareText(context, text)
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("COPY", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TOTAL HOURS", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        if (daysWorked > 0) {
                            Text(
                                if (daysWorked == 1) "1 day" else "$daysWorked days",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                    Text(formatHours(totalHours), fontWeight = FontWeight.Black, style = MaterialTheme.typography.headlineLarge)
                }
            }

            Card(modifier = Modifier.weight(1f)) {
                if (rows == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (!stacked) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("DAY", modifier = Modifier.width(DAY_WIDTH), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Text("HRS", modifier = Modifier.width(HOURS_WIDTH), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Text("JOBSITE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                        rows.forEachIndexed { index, day ->
                            // The closest earlier day's site goes first: most weeks are the same site day after day.
                            val previousSite = rows.subList(0, index).lastOrNull { it.site.isNotBlank() }?.site?.trim()
                            val suggestions = remember(previousSite, recentSites) {
                                (listOfNotNull(previousSite) + recentSites).distinctBy { it.lowercase() }
                            }
                            DayRow(
                                stacked = stacked,
                                day = day,
                                isToday = day.date == today,
                                isLast = index == rows.lastIndex,
                                suggestions = suggestions,
                                onOptions = { optionsFor = day },
                                onSave = { viewModel.saveDay(day.date, day.toData()) }
                            )
                        }
                        Text(
                            "Tap a day for travel and parking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    optionsFor?.let { day ->
        val dayFmt = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { optionsFor = null },
            title = { Text(dayFmt.format(Date(day.date))) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { day.travel = !day.travel }
                            .padding(vertical = 4.dp)
                    ) {
                        Text("Travel paid", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = day.travel, onCheckedChange = { day.travel = it })
                    }
                    OutlinedTextField(
                        value = day.parking,
                        onValueChange = { day.parking = cleanDecimalInput(it) },
                        label = { Text("Parking") },
                        prefix = { Text("$") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = { TextButton(onClick = { optionsFor = null }) { Text("DONE") } }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear this week?") },
            text = { Text("This erases all hours and jobsites for $rangeText. You can undo it right after.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    val r = rows ?: return@TextButton
                    val clearedWeek = weekStart
                    val backup = r.map { it.date to it.snapshot() }
                    r.forEach { it.clear() }
                    viewModel.clearWeek(clearedWeek)
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        val result = snackbar.showSnackbar(
                            message = "Week cleared",
                            actionLabel = "UNDO",
                            duration = SnackbarDuration.Long
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            // Put the rows back if they're still on screen (they autosave), and save
                            // directly too in case you've already moved to another week.
                            r.zip(backup).forEach { (row, saved) -> row.restore(saved.second) }
                            backup.forEach { (date, s) ->
                                viewModel.saveDay(
                                    date,
                                    DayData(
                                        hours = s.hours.toDoubleOrNull() ?: 0.0,
                                        site = s.site.trim(),
                                        travel = s.travel,
                                        parking = s.parking.toDoubleOrNull() ?: 0.0
                                    )
                                )
                            }
                        }
                    }
                }) { Text("CLEAR", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("CANCEL") } }
        )
    }
}

private val DAY_WIDTH = 60.dp
private val HOURS_WIDTH = 74.dp

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    errorContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
)

/** Outlined text box with tight, adjustable side padding so every pixel goes to the text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GridField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    textStyle: TextStyle,
    keyboardOptions: KeyboardOptions,
    placeholder: (@Composable () -> Unit)?,
    singleLine: Boolean,
    maxLines: Int,
    horizontalPadding: Dp,
    verticalPadding: Dp = 9.dp,
    isError: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = fieldColors()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = textStyle.copy(
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        ),
        keyboardOptions = keyboardOptions,
        singleLine = singleLine,
        maxLines = maxLines,
        interactionSource = interaction,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { inner ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value,
                innerTextField = inner,
                enabled = true,
                singleLine = singleLine,
                visualTransformation = VisualTransformation.None,
                interactionSource = interaction,
                isError = isError,
                placeholder = placeholder,
                colors = colors,
                contentPadding = OutlinedTextFieldDefaults.contentPadding(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = verticalPadding,
                    bottom = verticalPadding
                ),
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = true,
                        isError = isError,
                        interactionSource = interaction,
                        colors = colors
                    )
                }
            )
        }
    )
}

@Composable
private fun DayRow(
    stacked: Boolean,
    day: DayState,
    isToday: Boolean,
    isLast: Boolean,
    suggestions: List<String>,
    onOptions: () -> Unit,
    onSave: () -> Unit
) {
    // Save on every change (skipping the initial load); the ViewModel writes in order.
    val currentOnSave by rememberUpdatedState(onSave)
    LaunchedEffect(day) {
        snapshotFlow { listOf(day.hours, day.site, day.travel.toString(), day.parking) }
            .drop(1)
            .collect { currentOnSave() }
    }

    val dayFmt = remember { SimpleDateFormat("EEE", Locale.getDefault()) }
    val dateFmt = remember { SimpleDateFormat("M/d", Locale.getDefault()) }
    val tooManyHours = day.hoursValue() > MAX_DAY_HOURS

    val dayChip: @Composable () -> Unit = {
        Surface(
            onClick = onOptions,
            color = when {
                day.hasExtras() -> MaterialTheme.colorScheme.tertiaryContainer
                isToday -> MaterialTheme.colorScheme.bar
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = when {
                day.hasExtras() -> MaterialTheme.colorScheme.onTertiaryContainer
                isToday -> MaterialTheme.colorScheme.onBar
                else -> MaterialTheme.colorScheme.onSurface
            },
            // Today keeps a blue outline even when travel/parking turns its chip orange.
            border = if (isToday && day.hasExtras()) BorderStroke(3.dp, MaterialTheme.colorScheme.bar) else null,
            shape = MaterialTheme.shapes.small,
            modifier = if (stacked) Modifier.widthIn(min = DAY_WIDTH) else Modifier.width(DAY_WIDTH)
        ) {
            Column(
                modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Tight line heights keep the row as short as the text boxes beside it.
                Text(
                    dayFmt.format(Date(day.date)),
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleMedium.copy(lineHeight = 24.sp)
                )
                Text(
                    dateFmt.format(Date(day.date)),
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp)
                )
            }
        }
    }

    val hoursField: @Composable (Modifier) -> Unit = { mod ->
        GridField(
            value = day.hours,
            onValueChange = { day.hours = cleanDecimalInput(it) },
            modifier = mod,
            textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.Black),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            // No column header in the stacked layout, so say what the box is for.
            placeholder = if (stacked) {
                { Text("Hours", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium) }
            } else null,
            singleLine = true,
            maxLines = 1,
            horizontalPadding = 4.dp,
            verticalPadding = if (stacked) 5.dp else 9.dp,
            isError = tooManyHours
        )
    }

    val extras: @Composable () -> Unit = {
        if (tooManyHours || day.hasExtras()) {
            val tags: @Composable () -> Unit = {
                if (tooManyHours) Text("Over 24 hrs?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                if (day.travel) Text("+Travel", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                val parking = day.parking.toDoubleOrNull() ?: 0.0
                if (parking > 0) Text("+Park $${formatMoney(parking)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
            }
            // Beside the hours box at Biggest (stacked to fit); under the site otherwise.
            if (stacked) Column { tags() } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { tags() }
        }
    }

    if (stacked) {
        // Biggest text: the day label sits on the left; hours (with any travel/parking tags beside
        // it) and the site stack on the right. Two rows per day instead of three.
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                dayChip()
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        hoursField(Modifier.width(132.dp))
                        extras()
                    }
                    SiteField(
                        value = day.site,
                        onValueChange = { day.site = it },
                        suggestions = suggestions,
                        isLast = isLast,
                        verticalPadding = 5.dp
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 4.dp))
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            dayChip()
            hoursField(Modifier.width(HOURS_WIDTH))
            Column(modifier = Modifier.weight(1f)) {
                SiteField(value = day.site, onValueChange = { day.site = it }, suggestions = suggestions, isLast = isLast)
                extras()
            }
        }
    }
}

/**
 * Jobsite box. Tapping into an empty box offers your recent sites (yesterday's first), so a
 * normal day is: type the hours, tap the site. Typing filters the list.
 */
@Composable
private fun SiteField(
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    isLast: Boolean,
    verticalPadding: Dp = 9.dp
) {
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var dismissed by remember { mutableStateOf(false) }
    val matches = remember(value, suggestions) {
        val typed = value.trim()
        if (typed.isEmpty()) suggestions.take(5)
        else suggestions.filter { it.contains(typed, ignoreCase = true) && !it.equals(typed, ignoreCase = true) }.take(5)
    }
    Box {
        GridField(
            value = value,
            onValueChange = { new ->
                if (new.contains('\n')) {
                    // The keyboard's Enter key: move on to the next day instead of adding a line.
                    onValueChange(new.replace("\n", ""))
                    if (isLast) focusManager.clearFocus() else focusManager.moveFocus(FocusDirection.Next)
                } else {
                    onValueChange(new)
                    dismissed = false
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused) dismissed = false
                },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (isLast) ImeAction.Done else ImeAction.Next
            ),
            placeholder = { Text("Site", style = MaterialTheme.typography.bodyLarge) },
            // Long names wrap onto a second line rather than scrolling the start out of view.
            singleLine = false,
            maxLines = 2,
            horizontalPadding = 10.dp,
            verticalPadding = verticalPadding
        )
        DropdownMenu(
            expanded = focused && !dismissed && matches.isNotEmpty(),
            onDismissRequest = { dismissed = true },
            properties = PopupProperties(focusable = false)
        ) {
            matches.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name, style = MaterialTheme.typography.bodyLarge) },
                    onClick = {
                        onValueChange(name)
                        dismissed = true
                    }
                )
            }
        }
    }
}

private fun weekText(weekStart: Long, rows: List<DayState>): String {
    val entries = rows.mapNotNull { day ->
        val d = day.toData()
        if (d.hours <= 0 && d.site.isBlank() && !d.travel && d.parking <= 0) null
        else SiteTimeEntry(
            date = day.date,
            siteName = d.site,
            siteAddress = "",
            jobNumber = "",
            hoursWorked = d.hours,
            workSummary = "",
            travelReimbursed = d.travel,
            parkingAmount = d.parking
        )
    }
    return buildWeekText(weekStart, entries)
}
