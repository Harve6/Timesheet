package com.example.timesheet.ui

import com.example.timesheet.data.SiteTimeEntry
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** What came out of a CSV file: the days it holds, and how many lines couldn't be understood. */
data class CsvParseResult(val entries: List<SiteTimeEntry>, val badRows: Int)

/** What an import did, for the message shown afterwards. */
data class ImportResult(val daysAdded: Int, val daysKept: Int, val badRows: Int)

/**
 * Reads a file made by [buildCsv]. Columns are found by name, so extra or reordered columns are
 * fine. Returns null when it isn't a TradeHours export at all.
 */
fun parseCsv(text: String): CsvParseResult? {
    val rows = splitCsv(text.removePrefix("\uFEFF"))
    val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return null
    val dateCol = header.indexOf("date")
    val hoursCol = header.indexOf("hours")
    val siteCol = header.indexOf("jobsite")
    if (dateCol < 0 || hoursCol < 0 || siteCol < 0) return null
    val travelCol = header.indexOf("travel")
    val parkingCol = header.indexOf("parking")

    val entries = mutableListOf<SiteTimeEntry>()
    var bad = 0
    for (row in rows.drop(1)) {
        if (row.all { it.isBlank() }) continue
        fun cell(col: Int) = row.getOrNull(col)?.trim().orEmpty()
        val date = parseDay(cell(dateCol))
        val hours = parseAmount(cell(hoursCol))
        val parking = parseAmount(cell(parkingCol))
        if (date == null || hours == null || parking == null) {
            bad++
            continue
        }
        entries += SiteTimeEntry(
            date = date,
            siteName = cell(siteCol),
            siteAddress = "",
            jobNumber = "",
            hoursWorked = hours,
            workSummary = "",
            travelReimbursed = cell(travelCol).equals("yes", ignoreCase = true),
            parkingAmount = parking
        )
    }
    return CsvParseResult(entries, bad)
}

/** Only the entries whose day has nothing saved yet, so an import can never overwrite hours. */
fun entriesForEmptyDays(imported: List<SiteTimeEntry>, saved: List<SiteTimeEntry>): List<SiteTimeEntry> {
    val taken = saved.map { localNoon(it.date) }.toSet()
    return imported.filter { localNoon(it.date) !in taken }
}

private fun parseDay(value: String): Long? = try {
    LocalDate.parse(value).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
} catch (e: DateTimeParseException) {
    null
}

/** Blank counts as zero; anything that isn't a sensible number is null. */
private fun parseAmount(value: String): Double? =
    if (value.isEmpty()) 0.0 else value.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

/** Splits CSV text into rows of cells, honouring quotes (commas, line breaks and "" inside them). */
private fun splitCsv(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        when {
            quoted && ch == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
            ch == '"' -> quoted = !quoted
            quoted -> cell.append(ch)
            ch == ',' -> { row.add(cell.toString()); cell.clear() }
            ch == '\n' -> {
                row.add(cell.toString()); cell.clear()
                rows.add(row); row = mutableListOf()
            }
            ch != '\r' -> cell.append(ch)
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }
    return rows
}
