package com.pulse.player.stats

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

internal class ListeningStatsDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_DAILY_TRACK_STATS (
                $COL_DAY_KEY TEXT NOT NULL,
                $COL_TRACK_ID TEXT NOT NULL,
                $COL_TITLE TEXT NOT NULL,
                $COL_ARTIST TEXT NOT NULL,
                $COL_LISTENED_MS INTEGER NOT NULL,
                PRIMARY KEY ($COL_DAY_KEY, $COL_TRACK_ID)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema version 1; add migrations here when bumping DATABASE_VERSION.
    }

    fun addDeltas(deltas: List<DailyTrackStat>) {
        if (deltas.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val updateStmt = db.compileStatement(
                """
                UPDATE $TABLE_DAILY_TRACK_STATS
                SET $COL_LISTENED_MS = $COL_LISTENED_MS + ?,
                    $COL_TITLE = CASE WHEN ? != '' THEN ? ELSE $COL_TITLE END,
                    $COL_ARTIST = CASE WHEN ? != '' THEN ? ELSE $COL_ARTIST END
                WHERE $COL_DAY_KEY = ? AND $COL_TRACK_ID = ?
                """.trimIndent()
            )
            val insertStmt = db.compileStatement(
                """
                INSERT INTO $TABLE_DAILY_TRACK_STATS (
                    $COL_DAY_KEY,
                    $COL_TRACK_ID,
                    $COL_TITLE,
                    $COL_ARTIST,
                    $COL_LISTENED_MS
                ) VALUES (?, ?, ?, ?, ?)
                """.trimIndent()
            )
            updateStmt.use { update ->
                insertStmt.use { insert ->
                    for (delta in deltas) {
                        if (delta.listenedMs <= 0L || delta.trackId.isBlank()) continue
                        update.clearBindings()
                        update.bindLong(1, delta.listenedMs)
                        update.bindString(2, delta.title)
                        update.bindString(3, delta.title)
                        update.bindString(4, delta.artist)
                        update.bindString(5, delta.artist)
                        update.bindString(6, delta.dayKey)
                        update.bindString(7, delta.trackId)
                        if (update.executeUpdateDelete() == 0) {
                            insert.clearBindings()
                            insert.bindString(1, delta.dayKey)
                            insert.bindString(2, delta.trackId)
                            insert.bindString(3, delta.title)
                            insert.bindString(4, delta.artist)
                            insert.bindLong(5, delta.listenedMs)
                            insert.executeInsert()
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun queryRange(startDayKey: String, endDayKey: String): List<DailyTrackStat> {
        val db = readableDatabase
        val results = ArrayList<DailyTrackStat>()
        db.rawQuery(
            """
            SELECT $COL_DAY_KEY, $COL_TRACK_ID, $COL_TITLE, $COL_ARTIST, $COL_LISTENED_MS
            FROM $TABLE_DAILY_TRACK_STATS
            WHERE $COL_DAY_KEY >= ? AND $COL_DAY_KEY <= ?
            """.trimIndent(),
            arrayOf(startDayKey, endDayKey)
        ).use { cursor ->
            val dayIdx = 0
            val trackIdx = 1
            val titleIdx = 2
            val artistIdx = 3
            val msIdx = 4
            while (cursor.moveToNext()) {
                results.add(
                    DailyTrackStat(
                        dayKey = cursor.getString(dayIdx),
                        trackId = cursor.getString(trackIdx),
                        title = cursor.getString(titleIdx),
                        artist = cursor.getString(artistIdx),
                        listenedMs = cursor.getLong(msIdx)
                    )
                )
            }
        }
        return results
    }

    fun clearAll() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_DAILY_TRACK_STATS, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        private const val DATABASE_NAME = "pulse_listening_stats.db"
        private const val DATABASE_VERSION = 1

        private const val TABLE_DAILY_TRACK_STATS = "daily_track_stats"
        private const val COL_DAY_KEY = "day_key"
        private const val COL_TRACK_ID = "track_id"
        private const val COL_TITLE = "title"
        private const val COL_ARTIST = "artist"
        private const val COL_LISTENED_MS = "listened_ms"
    }
}
