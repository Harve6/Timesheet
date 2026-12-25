package com.example.timesheet.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.example.timesheet.data.SiteTimeEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 8.0 -> "8", 8.5 -> "8.5", 8.25 -> "8.25" */
fun formatHours(hours: Double): String = trimNumber(hours)

fun formatMoney(amount: Double): String = trimNumber(amount)

private fun trimNumber(value: Double): String =
    java.math.BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** More than this in one day is almost certainly a typo (85 instead of 8.5). */
const val MAX_DAY_HOURS = 24.0

/**
 * Cleans what's typed in a number box: digits and at most one decimal point, max two decimals.
 * A comma counts as the decimal point, for keyboards that show one.
 */
fun cleanDecimalInput(input: String): String {
    var dotUsed = false
    val sb = StringBuilder()
    for (ch in input) {
        when {
            ch.isDigit() -> sb.append(ch)
            (ch == '.' || ch == ',') && !dotUsed -> { dotUsed = true; sb.append('.') }
        }
    }
    val s = sb.toString()
    val dot = s.indexOf('.')
    return if (dot >= 0) s.substring(0, dot + 1) + s.substring(dot + 1).take(2) else s
}

/**
 * Plain-text week for pasting into a text message. One line per day, all seven
 * days listed, e.g. "Tue  9.5  Main St +Travel +Park $10".
 */
fun buildWeekText(weekStart: Long, entries: List<SiteTimeEntry>): String {
    val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
    val byDay = entries.groupBy { localNoon(it.date) }

    return buildString {
        for (i in 0..6) {
            val date = localNoon(addDays(weekStart, i))
            val day = byDay[date].orEmpty()
            val hours = day.sumOf { it.hoursWorked }
            val site = day.map { it.siteName }.filter { it.isNotBlank() }.distinct().joinToString(" / ")
            val parking = day.sumOf { it.parkingAmount }

            append(dayFmt.format(Date(date)))
            append("  ")
            if (hours > 0) append(formatHours(hours))
            if (hours > 0 && site.isNotEmpty()) append("  ")
            append(site)
            if (day.any { it.travelReimbursed }) append(" +Travel")
            if (parking > 0) append(" +Park $${formatMoney(parking)}")
            appendLine()
        }
    }.trimEnd()
}

/**
 * Every saved day as a spreadsheet-friendly CSV (opens in Excel or Google Sheets),
 * oldest first. Used for the "Export all hours" backup in Settings.
 */
fun buildCsv(entries: List<SiteTimeEntry>): String {
    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayFmt = SimpleDateFormat("EEE", Locale.US)
    return buildString {
        appendLine("Date,Day,Hours,Jobsite,Travel,Parking")
        entries.sortedWith(compareBy({ it.date }, { it.id })).forEach { e ->
            val date = Date(e.date)
            append(dateFmt.format(date)).append(',')
            append(dayFmt.format(date)).append(',')
            append(formatHours(e.hoursWorked)).append(',')
            append(csvField(e.siteName)).append(',')
            append(if (e.travelReimbursed) "Yes" else "").append(',')
            append(if (e.parkingAmount > 0) formatMoney(e.parkingAmount) else "")
            appendLine()
        }
    }
}

private fun csvField(value: String): String {
    val v = value.trim()
    return if (v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + v.replace("\"", "\"\"") + "\"" else v
}

/**
 * Puts [text] on the clipboard. Screens that show their own confirmation (a snackbar with a
 * SEND button) pass `toast = false`.
 */
fun copyToClipboard(context: Context, text: String, toast: Boolean = true) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Timesheet", text))
    if (toast) Toast.makeText(context, "Copied! Paste it into a text.", Toast.LENGTH_SHORT).show()
}

/** Opens the share sheet so the week can go straight into Messages, WhatsApp, email... */
fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Send hours"))
}

/** Noon of the local day, so a date never drifts across a day boundary. */
fun localNoon(millis: Long): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    set(Calendar.HOUR_OF_DAY, 12)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis
