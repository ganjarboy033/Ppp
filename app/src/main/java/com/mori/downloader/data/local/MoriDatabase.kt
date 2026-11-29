package com.mori.downloader.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        HistoryEntity::class,
        LocalMediaFolderEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@TypeConverters(MoriTypeConverters::class)
abstract class MoriDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun playlistAndFolderDao(): PlaylistAndFolderDao

    companion object {
        @Volatile
        private var INSTANCE: MoriDatabase? = null

        fun getInstance(context: Context): MoriDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MoriDatabase::class.java,
                    "mori_database.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
