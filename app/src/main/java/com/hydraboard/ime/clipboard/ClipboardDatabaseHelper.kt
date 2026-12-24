package com.hydraboard.ime.clipboard

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Dedicated SQLite store separating transient [TABLE_RECENT] from immutable [TABLE_PINNED]
 * and [TABLE_FOLDERS]. Uses standard Android SQLiteOpenHelper for zero build overhead and
 * reliable ACID transactions.
 */
internal class ClipboardDatabaseHelper(
    context: Context,
    dbName: String = DEFAULT_DB_NAME,
) : SQLiteOpenHelper(context, dbName, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_RECENT (
                id TEXT PRIMARY KEY NOT NULL,
                text TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                byte_size INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_recent_created_at ON $TABLE_RECENT(created_at DESC)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_FOLDERS (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                sort_order INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_folders_sort ON $TABLE_FOLDERS(sort_order ASC, created_at ASC)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_PINNED (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                preview TEXT NOT NULL,
                inline_text TEXT,
                blob_file TEXT,
                byte_size INTEGER NOT NULL,
                folder_id TEXT REFERENCES $TABLE_FOLDERS(id) ON DELETE SET NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_pinned_created_at ON $TABLE_PINNED(created_at DESC)")
        db.execSQL("CREATE INDEX idx_pinned_folder_id ON $TABLE_PINNED(folder_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Initial v1 schema; future schema bumps add non-destructive ALTER TABLE migrations.
    }

    companion object {
        const val DEFAULT_DB_NAME = "hydraboard_clipboard.db"
        const val DB_VERSION = 1
        const val TABLE_RECENT = "recent_clips"
        const val TABLE_PINNED = "pinned_clips"
        const val TABLE_FOLDERS = "pin_folders"
    }
}
