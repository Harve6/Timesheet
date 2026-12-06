package com.example.timesheet

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.example.timesheet.reminders.ReminderScheduler
import com.example.timesheet.ui.WeekSettings
import com.example.timesheet.ui.settings.SettingsScreen
import com.example.timesheet.data.TimesheetDao
import com.example.timesheet.data.TimesheetDatabase
import com.example.timesheet.ui.TimesheetViewModel
import com.example.timesheet.ui.history.HistoryScreen
import com.example.timesheet.ui.hours.WeeklyHoursScreen
import com.example.timesheet.ui.theme.AppearanceSettings
import com.example.timesheet.ui.theme.TimesheetTheme
import com.example.timesheet.ui.theme.isAppDark
import kotlinx.serialization.Serializable

@Serializable
object WeeklyHoursRoute : NavKey

@Serializable
object HistoryRoute : NavKey

@Serializable
object SettingsRoute : NavKey

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))

        AppearanceSettings.load(this)
        WeekSettings.load(this) // must happen before the ViewModel works out "this week"

        // Make sure any saved reminders have a pending alarm (cheap, and safe to repeat).
        ReminderScheduler.scheduleAll(this)

        val database = TimesheetDatabase.getDatabase(this)
        val dao = database.timesheetDao()

        setContent {
            // The top bars are always solid blue, so status bar icons stay light; the bottom
            // navigation bar follows the light/dark theme.
            val dark = isAppDark()
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = if (dark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            TimesheetTheme {
                val viewModel: TimesheetViewModel = viewModel(
                    factory = TimesheetViewModelFactory(dao)
                )

                // Keep "today" fresh when the app comes back from the background (e.g. the next morning).
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshToday() }

                // Hours is home. Other tabs sit on top of it, so the back button returns to Hours
                // instead of closing the app.
                val backStack = rememberNavBackStack(WeeklyHoursRoute)
                val currentKey = backStack.last()

                fun selectTab(route: NavKey) {
                    if (backStack.lastOrNull() == route) return
                    backStack.clear()
                    backStack.add(WeeklyHoursRoute)
                    if (route != WeeklyHoursRoute) backStack.add(route)
                }

                val adaptiveInfo = currentWindowAdaptiveInfo()
                val navSuiteType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo)

                NavigationSuiteScaffold(
                    layoutType = navSuiteType,
                    navigationSuiteItems = {
                        item(
                            selected = currentKey is WeeklyHoursRoute,
                            onClick = { selectTab(WeeklyHoursRoute) },
                            icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                            label = { Text("Hours") }
                        )
                        item(
                            selected = currentKey is HistoryRoute,
                            onClick = { selectTab(HistoryRoute) },
                            icon = { Icon(Icons.Default.History, contentDescription = null) },
                            label = { Text("History") }
                        )
                        item(
                            selected = currentKey is SettingsRoute,
                            onClick = { selectTab(SettingsRoute) },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text("Settings") }
                        )
                    }
                ) {
                    NavDisplay(
                        backStack = backStack
                    ) { key ->
                        androidx.navigation3.runtime.NavEntry(key) {
                            when (key) {
                                is WeeklyHoursRoute -> {
                                    WeeklyHoursScreen(viewModel = viewModel)
                                }
                                is HistoryRoute -> {
                                    HistoryScreen(
                                        viewModel = viewModel,
                                        onOpenWeek = { start ->
                                            viewModel.goToWeek(start)
                                            selectTab(WeeklyHoursRoute)
                                        }
                                    )
                                }
                                is SettingsRoute -> {
                                    SettingsScreen(viewModel = viewModel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

class TimesheetViewModelFactory(private val dao: TimesheetDao) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TimesheetViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TimesheetViewModel(dao, androidx.lifecycle.SavedStateHandle()) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
