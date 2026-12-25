package com.example.timesheet

import com.example.timesheet.data.SiteTimeEntry
import com.example.timesheet.ui.buildCsv
import com.example.timesheet.ui.entriesForEmptyDays
import com.example.timesheet.ui.parseCsv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class CsvImportTest {

    private fun date(y: Int, m: Int, d: Int): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0, 0) }.timeInMillis

    private fun entry(day: Long, hours: Double, site: String = "", travel: Boolean = false, parking: Double = 0.0) =
        SiteTimeEntry(
            date = day, siteName = site, siteAddress = "", jobNumber = "", hoursWorked = hours,
            workSummary = "", travelReimbursed = travel, parkingAmount = parking
        )

    @Test
    fun exportThenImport_givesBackTheSameDays() {
        val original = listOf(
            entry(date(2026, 3, 8), 8.0, "Shop"), // clocks change this day
            entry(date(2026, 3, 9), 9.5, "Main St, Unit 4", travel = true, parking = 10.5),
            entry(date(2026, 3, 10), 0.0, "The \"Big\" Job\nBack door"),
            entry(date(2026, 11, 1), 8.25)
        )
        val result = parseCsv(buildCsv(original))!!
        assertEquals(original, result.entries)
        assertEquals(0, result.badRows)
    }

    @Test
    fun handlesWindowsLineEndingsAndByteOrderMark() {
        val result = parseCsv("\uFEFFDate,Day,Hours,Jobsite,Travel,Parking\r\n2026-03-09,Mon,8,Shop,,\r\n\r\n")!!
        assertEquals(listOf(entry(date(2026, 3, 9), 8.0, "Shop")), result.entries)
        assertEquals(0, result.badRows)
    }

    @Test
    fun skipsAndCountsLinesItCannotRead() {
        val csv = """
            Date,Day,Hours,Jobsite,Travel,Parking
            2026-02-30,Mon,8,Shop,,
            2026-03-09,Mon,lots,Shop,,
            2026-03-10,Tue,NaN,Shop,,
            2026-03-11,Wed,-8,Shop,,
            2026-03-12,Thu,8,Shop,,
        """.trimIndent()
        val result = parseCsv(csv)!!
        assertEquals(listOf(entry(date(2026, 3, 12), 8.0, "Shop")), result.entries)
        assertEquals(4, result.badRows)
    }

    @Test
    fun rejectsOtherFiles() {
        assertNull(parseCsv(""))
        assertNull(parseCsv("Name,Phone\nBob,555"))
    }

    @Test
    fun neverTouchesDaysAlreadyFilledIn() {
        val mon = entry(date(2026, 3, 9), 8.0, "From file")
        val tue = entry(date(2026, 3, 10), 9.0, "From file")
        val saved = listOf(entry(date(2026, 3, 9), 4.0, "On phone"))
        assertEquals(listOf(tue), entriesForEmptyDays(listOf(mon, tue), saved))
    }
}
