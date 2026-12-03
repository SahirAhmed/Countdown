package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [LocalCountdownEventEntity::class],
    version = 1,
    exportSchema = false
)
abstract class CountdownDatabase : RoomDatabase() {
    abstract fun localCountdownDao(): LocalCountdownDao

    companion object {
        @Volatile
        private var instance: CountdownDatabase? = null

        fun getInstance(context: Context): CountdownDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CountdownDatabase::class.java,
                    "countdown_local.db"
                ).build().also { instance = it }
            }
        }
    }
}
