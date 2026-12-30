package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [LocalSmsEntity::class], version = 1, exportSchema = false)
abstract class SmsSyncDatabase : RoomDatabase() {
    abstract fun localSmsDao(): LocalSmsDao

    companion object {
        @Volatile
        private var INSTANCE: SmsSyncDatabase? = null

        fun getInstance(context: Context): SmsSyncDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmsSyncDatabase::class.java,
                    "sms_sync_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
