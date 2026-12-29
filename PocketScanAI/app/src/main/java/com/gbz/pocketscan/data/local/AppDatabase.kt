package com.gbz.pocketscan.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Migration strategy
 * ------------------
 * User documents must never be lost to a schema change, so `fallbackToDestructiveMigration` is NOT used.
 * Schemas are exported to `app/schemas/` on every build. When the schema changes:
 *  1. bump [VERSION],
 *  2. add a `Migration(from, to)` to [MIGRATIONS] (the FTS table has to be dropped/recreated and
 *     re-populated with `INSERT INTO document_fts(document_fts) VALUES('rebuild')` if its columns change),
 *  3. extend the androidTest `MigrationTestHelper` coverage.
 */
@Database(
    entities = [FolderEntity::class, DocumentEntity::class, PageEntity::class, DocumentFtsEntity::class],
    version = AppDatabase.VERSION,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun documentDao(): DocumentDao

    companion object {
        const val VERSION = 1
        const val NAME = "pocketscan.db"

        val MIGRATIONS: Array<Migration> = emptyArray()

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
