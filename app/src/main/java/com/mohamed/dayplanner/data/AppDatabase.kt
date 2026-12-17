package com.mohamed.dayplanner.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [DayItem::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dayItemDao(): DayItemDao

    companion object {
        /**
         * v1 -> v2 («مواعيدي» design): adds category, repeat, the two
         * toggles and the device-ringtone columns. Every new column has a
         * default, so Mohamed's already-saved appointments survive the
         * update untouched (alarm + speech on, شخصي, مرة واحدة).
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE day_items ADD COLUMN category TEXT NOT NULL DEFAULT 'شخصي'"
                )
                db.execSQL(
                    "ALTER TABLE day_items ADD COLUMN repeatType TEXT NOT NULL DEFAULT 'مرة واحدة'"
                )
                db.execSQL(
                    "ALTER TABLE day_items ADD COLUMN alarmEnabled INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE day_items ADD COLUMN speakEnabled INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE day_items ADD COLUMN ringtoneUri TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE day_items ADD COLUMN ringtoneName TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "day_planner.db"
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
        }
    }
}
