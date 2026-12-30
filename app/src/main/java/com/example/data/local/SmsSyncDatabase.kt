package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [LocalSmsEntity::class], version = 2, exportSchema = false)
abstract class SmsSyncDatabase : RoomDatabase() {
    abstract fun localSmsDao(): LocalSmsDao

    companion object {
        @Volatile
        private var INSTANCE: SmsSyncDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE local_sms ADD COLUMN sourceApp TEXT NOT NULL DEFAULT 'SMS'")
                db.execSQL("ALTER TABLE local_sms ADD COLUMN packageName TEXT NOT NULL DEFAULT 'sms'")
            }
        }

        fun getInstance(context: Context): SmsSyncDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmsSyncDatabase::class.java,
                    "sms_sync_local.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
        }
    }
}
