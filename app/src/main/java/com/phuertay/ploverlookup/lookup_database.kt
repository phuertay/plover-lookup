package com.phuertay.ploverlookup

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Dictionary::class, Entry::class],
    version = 3,
    exportSchema = false,
)
abstract class LookupDatabase : RoomDatabase() {
    abstract fun lookupDao(): LookupDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE dictionary ADD COLUMN engine_kind TEXT")
                db.execSQL("ALTER TABLE dictionary ADD COLUMN engine_dir TEXT")
                db.execSQL("ALTER TABLE dictionary ADD COLUMN bundle_id TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE dictionary ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0")
                val rows = db.query("SELECT id FROM dictionary ORDER BY built_in ASC, id ASC")
                var index = 0
                while (rows.moveToNext()) {
                    val id = rows.getLong(0)
                    db.execSQL("UPDATE dictionary SET sort_order = $index WHERE id = $id")
                    index += 1
                }
                rows.close()
            }
        }

        fun create(context: Context): LookupDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                LookupDatabase::class.java,
                "plover_lookup.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).addCallback(object : Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    db.execSQL("PRAGMA foreign_keys = ON")
                }
            }).build()
        }
    }
}
