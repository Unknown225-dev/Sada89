package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [FolderEntity::class, RecordingEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SadaDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun recordingDao(): RecordingDao

    companion object {
        @Volatile
        private var instance: SadaDatabase? = null

        fun getInstance(context: Context): SadaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SadaDatabase::class.java,
                    "sada_recordings.db"
                ).build().also { instance = it }
            }
        }
    }
}
