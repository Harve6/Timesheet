package com.example.timesheet.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TimesheetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: SiteTimeEntry): Long

    /** All or nothing: if one fails, none are saved. */
    @Insert
    suspend fun insertEntries(entries: List<SiteTimeEntry>)

    @Update
    suspend fun updateEntry(entry: SiteTimeEntry)

    @Delete
    suspend fun deleteEntry(entry: SiteTimeEntry)

    @Query("SELECT * FROM site_time_entries ORDER BY date DESC")
    fun getAllEntries(): Flow<List<SiteTimeEntry>>

    @Query("SELECT * FROM site_time_entries WHERE date >= :startDate AND date <= :endDate ORDER BY date ASC")
    fun getEntriesForDateRange(startDate: Long, endDate: Long): Flow<List<SiteTimeEntry>>

    @Query("SELECT * FROM site_time_entries WHERE date >= :startDate AND date <= :endDate ORDER BY date ASC, id ASC")
    suspend fun getEntriesOnce(startDate: Long, endDate: Long): List<SiteTimeEntry>

    @Query("SELECT * FROM site_time_entries ORDER BY date ASC, id ASC")
    suspend fun getAllEntriesOnce(): List<SiteTimeEntry>

    @Query("DELETE FROM site_time_entries WHERE date >= :startDate AND date <= :endDate")
    suspend fun deleteInRange(startDate: Long, endDate: Long)

    /**
     * Swaps whatever is saved for one day with [entry] (or just clears the day when it's null),
     * in one transaction so a crash or force-close can never leave the day half-saved.
     */
    @Transaction
    suspend fun replaceDay(startDate: Long, endDate: Long, entry: SiteTimeEntry?) {
        deleteInRange(startDate, endDate)
        if (entry != null) insertEntry(entry)
    }

    /** Jobsites you've actually logged hours at, most recently used first. */
    @Query(
        "SELECT siteName FROM site_time_entries WHERE TRIM(siteName) != '' " +
            "GROUP BY siteName COLLATE NOCASE ORDER BY MAX(date) DESC LIMIT 50"
    )
    fun getRecentSiteNames(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedLocation(location: SavedLocation)

    @Query("SELECT * FROM saved_locations ORDER BY siteName ASC")
    fun getAllSavedLocations(): Flow<List<SavedLocation>>
}
