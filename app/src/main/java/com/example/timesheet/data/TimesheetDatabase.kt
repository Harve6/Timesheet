package com.example.timesheet.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

// Schema is exported to app/schemas so a future version can migrate your saved hours
// instead of losing them. Never bump the version without adding a Migration.
@Database(entities = [SiteTimeEntry::class, SavedLocation::class], version = 1, exportSchema = true)
abstract class TimesheetDatabase : RoomDatabase() {
    abstract fun timesheetDao(): TimesheetDao

    companion object {
        @Volatile
        private var INSTANCE: TimesheetDatabase? = null

        fun getDatabase(context: Context): TimesheetDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TimesheetDatabase::class.java,
                    "timesheet_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
