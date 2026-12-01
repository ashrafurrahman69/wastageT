package com.dhurbolab.wastaget.tracking

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

class SessionDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        try {
            db.rawQuery("PRAGMA busy_timeout = 5000", null).close()
        } catch (_: Exception) {}
        ensureTablesExist(db)
    }

    companion object {
        const val DATABASE_NAME = "wastaget.db"
        const val DATABASE_VERSION = 2
        private const val TAG = "SessionDbHelper"

        // Tables
        const val TABLE_SESSIONS = "usage_sessions"
        const val TABLE_VIDEOS = "video_count_events"
        const val TABLE_AGGREGATES = "daily_aggregates"
        const val TABLE_TRACKED_APPS = "tracked_apps"
    }

    override fun onCreate(db: SQLiteDatabase) {
        ensureTablesExist(db)
        Log.i(TAG, "Native SQLite database initialized successfully.")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        ensureTablesExist(db)
    }

    private fun ensureTablesExist(db: SQLiteDatabase) {
        val createSessionsTable = """
            CREATE TABLE IF NOT EXISTS $TABLE_SESSIONS (
                id TEXT PRIMARY KEY,
                package_name TEXT NOT NULL,
                app_name TEXT NOT NULL,
                session_start_wall_time INTEGER NOT NULL,
                session_end_wall_time INTEGER NOT NULL,
                elapsed_duration_ms INTEGER NOT NULL,
                local_date_key TEXT NOT NULL,
                tracking_source TEXT NOT NULL,
                completion_reason TEXT NOT NULL,
                is_reconciled INTEGER NOT NULL DEFAULT 1,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            );
        """.trimIndent()

        val createVideosTable = """
            CREATE TABLE IF NOT EXISTS $TABLE_VIDEOS (
                id TEXT PRIMARY KEY,
                package_name TEXT NOT NULL,
                feed_type TEXT NOT NULL,
                event_timestamp INTEGER NOT NULL,
                local_date_key TEXT NOT NULL,
                detection_method TEXT NOT NULL,
                confidence_category TEXT NOT NULL,
                deduplication_key TEXT NOT NULL
            );
        """.trimIndent()

        val createAggregatesTable = """
            CREATE TABLE IF NOT EXISTS $TABLE_AGGREGATES (
                local_date_key TEXT PRIMARY KEY,
                total_duration_ms INTEGER NOT NULL DEFAULT 0,
                total_videos_count INTEGER NOT NULL DEFAULT 0,
                session_count INTEGER NOT NULL DEFAULT 0,
                longest_session_ms INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            );
        """.trimIndent()

        val createTrackedAppsTable = """
            CREATE TABLE IF NOT EXISTS $TABLE_TRACKED_APPS (
                package_name TEXT PRIMARY KEY,
                app_name TEXT NOT NULL,
                is_social_candidate INTEGER NOT NULL DEFAULT 1,
                reels_supported INTEGER NOT NULL DEFAULT 0,
                is_experimental INTEGER NOT NULL DEFAULT 0,
                is_selected INTEGER NOT NULL DEFAULT 1
            );
        """.trimIndent()

        // Indexes
        val indexSessionsDate = "CREATE INDEX IF NOT EXISTS idx_sessions_date ON $TABLE_SESSIONS(local_date_key);"
        val indexSessionsPkg = "CREATE INDEX IF NOT EXISTS idx_sessions_pkg ON $TABLE_SESSIONS(package_name);"
        val indexVideosDate = "CREATE INDEX IF NOT EXISTS idx_videos_date ON $TABLE_VIDEOS(local_date_key);"
        val indexVideosPkg = "CREATE INDEX IF NOT EXISTS idx_videos_pkg ON $TABLE_VIDEOS(package_name);"

        db.execSQL(createSessionsTable)
        db.execSQL(createVideosTable)
        db.execSQL(createAggregatesTable)
        db.execSQL(createTrackedAppsTable)
        db.execSQL(indexSessionsDate)
        db.execSQL(indexSessionsPkg)
        db.execSQL(indexVideosDate)
        db.execSQL(indexVideosPkg)
    }

    fun insertSession(
        id: String,
        packageName: String,
        appName: String,
        startWall: Long,
        endWall: Long,
        durationMs: Long,
        dateKey: String,
        source: String,
        reason: String
    ) {
        try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put("id", id)
                put("package_name", packageName)
                put("app_name", appName)
                put("session_start_wall_time", startWall)
                put("session_end_wall_time", endWall)
                put("elapsed_duration_ms", durationMs)
                put("local_date_key", dateKey)
                put("tracking_source", source)
                put("completion_reason", reason)
                put("is_reconciled", 1)
                put("created_at", System.currentTimeMillis())
                put("updated_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict(TABLE_SESSIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            updateDailyAggregate(dateKey)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to insert session: ${e.message}")
        }
    }

    fun insertVideoCountEvent(
        id: String,
        packageName: String,
        feedType: String,
        timestamp: Long,
        dateKey: String,
        method: String,
        confidence: String,
        dedupKey: String
    ) {
        try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put("id", id)
                put("package_name", packageName)
                put("feed_type", feedType)
                put("event_timestamp", timestamp)
                put("local_date_key", dateKey)
                put("detection_method", method)
                put("confidence_category", confidence)
                put("deduplication_key", dedupKey)
            }
            val rowId = db.insertWithOnConflict(TABLE_VIDEOS, null, values, SQLiteDatabase.CONFLICT_IGNORE)
            updateDailyAggregate(dateKey)
            Log.d(TAG, "Video count persisted: pkg=$packageName dateKey=$dateKey rowId=$rowId")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to insert video count: ${e.message}")
        }
    }

    fun getTodayUsageMs(dateKey: String): Long {
        return try {
            val db = readableDatabase
            val cursor = db.rawQuery(
                "SELECT SUM(elapsed_duration_ms) FROM $TABLE_SESSIONS WHERE local_date_key = ?",
                arrayOf(dateKey)
            )
            var total = 0L
            if (cursor.moveToFirst()) {
                total = cursor.getLong(0)
            }
            cursor.close()
            total
        } catch (e: Exception) {
            0L
        }
    }

    fun getTodayAppUsageMs(dateKey: String, packageName: String): Long {
        return try {
            val db = readableDatabase
            val cursor = db.rawQuery(
                "SELECT SUM(elapsed_duration_ms) FROM $TABLE_SESSIONS WHERE local_date_key = ? AND package_name = ?",
                arrayOf(dateKey, packageName)
            )
            var total = 0L
            if (cursor.moveToFirst()) {
                total = cursor.getLong(0)
            }
            cursor.close()
            total
        } catch (e: Exception) {
            0L
        }
    }

    fun getTodayVideosCount(dateKey: String): Int {
        return try {
            val db = readableDatabase
            val cursor = db.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_VIDEOS WHERE local_date_key = ?",
                arrayOf(dateKey)
            )
            var count = 0
            if (cursor.moveToFirst()) {
                count = cursor.getInt(0)
            }
            cursor.close()
            count
        } catch (e: Exception) {
            0
        }
    }

    fun getTodayAppVideosCount(dateKey: String, packageName: String): Int {
        return try {
            val db = readableDatabase
            val cursor = db.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_VIDEOS WHERE local_date_key = ? AND package_name = ?",
                arrayOf(dateKey, packageName)
            )
            var count = 0
            if (cursor.moveToFirst()) {
                count = cursor.getInt(0)
            }
            cursor.close()
            count
        } catch (e: Exception) {
            0
        }
    }

    private fun updateDailyAggregate(dateKey: String) {
        try {
            val db = writableDatabase
            val cursor = db.rawQuery(
                """
                SELECT 
                    COALESCE(SUM(elapsed_duration_ms), 0) AS total_dur,
                    COUNT(*) AS sess_cnt,
                    COALESCE(MAX(elapsed_duration_ms), 0) AS longest_sess
                FROM $TABLE_SESSIONS WHERE local_date_key = ?
                """.trimIndent(),
                arrayOf(dateKey)
            )

            var totalDur = 0L
            var sessCnt = 0
            var longestSess = 0L

            if (cursor.moveToFirst()) {
                totalDur = cursor.getLong(0)
                sessCnt = cursor.getInt(1)
                longestSess = cursor.getLong(2)
            }
            cursor.close()

            val videoCursor = db.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_VIDEOS WHERE local_date_key = ?",
                arrayOf(dateKey)
            )
            var videoCnt = 0
            if (videoCursor.moveToFirst()) {
                videoCnt = videoCursor.getInt(0)
            }
            videoCursor.close()

            val values = ContentValues().apply {
                put("local_date_key", dateKey)
                put("total_duration_ms", totalDur)
                put("total_videos_count", videoCnt)
                put("session_count", sessCnt)
                put("longest_session_ms", longestSess)
                put("updated_at", System.currentTimeMillis())
            }

            db.insertWithOnConflict(TABLE_AGGREGATES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update daily aggregate: ${e.message}")
        }
    }

    /**
     * Reads selected tracked package names from Flutter's tracked_apps table if available.
     */
    fun getSelectedTrackedPackages(): List<String> {
        return try {
            val db = readableDatabase
            val tableCheck = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='tracked_apps'",
                null
            )
            val exists = tableCheck.moveToFirst()
            tableCheck.close()
            if (!exists) return emptyList()

            val cursor = db.rawQuery(
                "SELECT package_name FROM tracked_apps WHERE is_selected = 1",
                null
            )
            val list = mutableListOf<String>()
            while (cursor.moveToNext()) {
                val pkg = cursor.getString(0)
                if (!pkg.isNullOrEmpty()) list.add(pkg)
            }
            cursor.close()
            list
        } catch (e: Exception) {
            emptyList()
        }
    }
}

