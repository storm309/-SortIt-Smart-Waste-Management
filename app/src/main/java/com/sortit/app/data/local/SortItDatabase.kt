package com.sortit.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.sortit.app.data.local.dao.CampusBinDao
import com.sortit.app.data.local.dao.CampusWorkerDao
import com.sortit.app.data.local.dao.WasteRecordDao
import com.sortit.app.data.local.entity.CampusBinEntity
import com.sortit.app.data.local.entity.CampusWorkerEntity
import com.sortit.app.data.local.entity.WasteRecordEntity

/**
 * SortIt Local Room Database (Offline-First Single Source of Truth)
 * Local SQLite database providing offline caching and reliable local storage.
 */
@Database(
    entities = [
        WasteRecordEntity::class,
        CampusBinEntity::class,
        CampusWorkerEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class SortItDatabase : RoomDatabase() {

    abstract fun wasteRecordDao(): WasteRecordDao
    abstract fun campusBinDao(): CampusBinDao
    abstract fun campusWorkerDao(): CampusWorkerDao

    companion object {
        @Volatile
        private var INSTANCE: SortItDatabase? = null

        fun getDatabase(context: Context): SortItDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    SortItDatabase::class.java,
                    "sortit_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
