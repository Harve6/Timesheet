package com.example.timesheet.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.timesheet.ui.PeriodTotal
import com.example.timesheet.ui.TimesheetViewModel
import com.example.timesheet.ui.WeekSummary
import com.example.timesheet.ui.buildWeekText
import com.example.timesheet.ui.copyToClipboard
import com.example.timesheet.ui.formatHours
import com.example.timesheet.ui.localNoon
import com.example.timesheet.ui.shareText
import com.example.timesheet.ui.weekStartOf
import kotlinx.coroutines.launch
import com.example.timesheet.ui.theme.bar
import com.example.timesheet.ui.theme.onBar

private val tabs = listOf("Weeks", "Months", "Years")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: TimesheetViewModel,
    onOpenWeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val weekHours by viewModel.totalHoursThisWeek.collectAsStateWithLifecycle()
    val monthHours by viewModel.totalHoursThisMonth.collectAsStateWithLifecycle()
    val ytdHours by viewModel.totalHoursThisYear.collectAsStateWithLifecycle()
    val pastWeeks by viewModel.pastWeeksSummary.collectAsStateWithLifecycle()
    val months by viewModel.monthTotals.collectAsStateWithLifecycle()
    val years by viewModel.yearTotals.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val currentWeekStart = weekStartOf(today)

    fun copyWeek(week: WeekSummary) {
        val text = buildWeekText(week.startDate, week.entries)
        copyToClipboard(context, text, toast = false)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = "${week.weekRangeText} copied",
                actionLabel = "SEND",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) shareText(context, text)
        }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("History", fontWeight = FontWeight.Black) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.bar,
                    titleContentColor = MaterialTheme.colorScheme.onBar
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatsCard("Week", formatHours(weekHours), Modifier.weight(1f))
                        StatsCard("Month", formatHours(monthHours), Modifier.weight(1f))
                        StatsCard("Year", formatHours(ytdHours), Modifier.weight(1f))
                    }
                }

                item {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        tabs.forEachIndexed { index, label ->
                            SegmentedButton(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                shape = SegmentedButtonDefaults.itemShape(index, tabs.size)
                            ) { Text(label) }
                        }
                    }
                }

                when (selectedTab) {
                    0 -> {
                        if (pastWeeks.isEmpty()) item { EmptyHistory() }
                        items(pastWeeks, key = { it.startDate }) { week ->
                            WeekSummaryItem(
                                week = week,
                                isThisWeek = week.startDate == currentWeekStart,
                                onOpen = { onOpenWeek(week.startDate) },
                                onCopy = { copyWeek(week) }
                            )
                        }
                    }
                    1 -> {
                        if (months.isEmpty()) item { EmptyHistory() }
                        items(months, key = { it.label }) { PeriodRow(it) }
                    }
                    else -> {
                        if (years.isEmpty()) item { EmptyHistory() }
                        items(years, key = { it.label }) { PeriodRow(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHistory() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Nothing here yet. Hours you log show up here.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun StatsCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium)
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black)
            )
            Text(text = "hours", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun WeekSummaryItem(
    week: WeekSummary,
    isThisWeek: Boolean,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val days = week.entries.filter { it.hoursWorked > 0 }.map { localNoon(it.date) }.distinct().size
    val sites = week.entries.map { it.siteName.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
    Card(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = if (isThisWeek) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (isThisWeek) "${week.weekRangeText}  ·  This week" else week.weekRangeText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    buildString {
                        append(formatHours(week.totalHours)).append(" h")
                        if (days > 0) append("  ·  ").append(if (days == 1) "1 day" else "$days days")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (sites.isNotEmpty()) {
                    Text(
                        sites.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy this week")
            }
        }
    }
}

@Composable
private fun PeriodRow(period: PeriodTotal) {
    Card(modifier = Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(period.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                if (period.days > 0) {
                    Text(
                        if (period.days == 1) "1 day worked" else "${period.days} days worked",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                "${formatHours(period.totalHours)} h",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
