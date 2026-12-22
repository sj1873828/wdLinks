package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        IndexedEntryEntity::class,
        IndexedEntryFtsEntity::class,
        UrlMetadataEntity::class,
        ReadLaterEntity::class,
        SyncFileStateEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class WdLinksDatabase : RoomDatabase() {
    abstract fun wdLinksDao(): WdLinksDao

    companion object {
        @Volatile
        private var INSTANCE: WdLinksDatabase? = null

        fun getInstance(context: Context): WdLinksDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WdLinksDatabase::class.java,
                    "wdlinks_index.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
