package com.example.dutifuldailydevotional.data.storage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.example.dutifuldailydevotional.model.FavoriteRecord

internal interface PrivateDataStore {
    /** Returns false if a previous transaction already committed the import. */
    fun migrateOnce(importData: () -> Unit): Boolean
    fun favorites(): List<FavoriteRecord>
    fun notedIds(): Set<String>
    fun note(id: String): EncryptedPayload?
    fun setFavorite(id: String, createdAt: Long?)
    fun setNote(id: String, payload: EncryptedPayload?, updatedAt: Long)
    fun clear()
    fun close() {}
}

internal class UserDataDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION), PrivateDataStore {
    private companion object {
        const val DB_NAME = "user_data.db"
        const val DB_VERSION = 1
    }

    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
    }

    override fun onOpen(db: SQLiteDatabase) {
        // The pragma returns a row. Pin it to the writer connection under WAL.
        db.transaction(exclusive = false) {
            compileStatement("PRAGMA secure_delete = ON").use { check(it.simpleQueryForLong() == 1L) }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE favorites (devotional_id TEXT PRIMARY KEY, created_at INTEGER NOT NULL)")
        db.execSQL(
            """CREATE TABLE journal_notes (
                devotional_id TEXT PRIMARY KEY,
                ciphertext BLOB NOT NULL,
                iv BLOB NOT NULL,
                updated_at INTEGER NOT NULL
            )""",
        )
        db.execSQL("CREATE TABLE migrations (name TEXT PRIMARY KEY)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Unsupported database upgrade from $oldVersion to $newVersion")
    }

    override fun migrateOnce(importData: () -> Unit): Boolean = writableDatabase.transaction {
        val done = rawQuery("SELECT 1 FROM migrations WHERE name = 'user_data'", null).use { it.moveToFirst() }
        if (!done) {
            importData()
            execSQL("INSERT INTO migrations(name) VALUES ('user_data')")
        }
        !done
    }

    override fun favorites() = readableDatabase.rawQuery(
        "SELECT devotional_id, created_at FROM favorites ORDER BY created_at DESC", null,
    ).use { rows ->
        buildList {
            while (rows.moveToNext()) add(FavoriteRecord(rows.getString(0), rows.getLong(1)))
        }
    }

    override fun notedIds() = readableDatabase.rawQuery("SELECT devotional_id FROM journal_notes", null).use { rows ->
        buildSet {
            while (rows.moveToNext()) add(rows.getString(0))
        }
    }

    override fun note(id: String) = readableDatabase.rawQuery(
        "SELECT ciphertext, iv FROM journal_notes WHERE devotional_id = ?", arrayOf(id),
    ).use { row ->
        if (row.moveToFirst()) EncryptedPayload(row.getBlob(0), row.getBlob(1)) else null
    }

    private fun checkpointTruncate(db: SQLiteDatabase) {
        db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
    }

    override fun setFavorite(id: String, createdAt: Long?) {
        if (createdAt == null) {
            writableDatabase.delete("favorites", "devotional_id = ?", arrayOf(id))
            checkpointTruncate(writableDatabase)
        } else {
            writableDatabase.replaceOrThrow("favorites", null, ContentValues().apply {
                put("devotional_id", id)
                put("created_at", createdAt)
            })
        }
    }

    override fun setNote(id: String, payload: EncryptedPayload?, updatedAt: Long) {
        if (payload == null) {
            writableDatabase.delete("journal_notes", "devotional_id = ?", arrayOf(id))
            checkpointTruncate(writableDatabase)
        } else {
            writableDatabase.replaceOrThrow("journal_notes", null, ContentValues().apply {
                put("devotional_id", id)
                put("ciphertext", payload.ciphertext)
                put("iv", payload.iv)
                put("updated_at", updatedAt)
            })
        }
    }

    override fun clear() {
        val db = writableDatabase
        db.transaction {
            delete("favorites", null, null)
            delete("journal_notes", null, null)
        }
        checkpointTruncate(db)
        db.execSQL("VACUUM")
        checkpointTruncate(db)
    }

    override fun close() {
        super<SQLiteOpenHelper>.close()
    }
}
