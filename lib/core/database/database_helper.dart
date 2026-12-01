import 'dart:convert';
import 'package:intl/intl.dart';
import 'package:path/path.dart';
import 'package:sqflite/sqflite.dart';
import '../models/usage_session.dart';
import '../models/video_count_event.dart';
import '../models/daily_aggregate.dart';

class DatabaseHelper {
  static final DatabaseHelper instance = DatabaseHelper._internal();
  static Database? _database;

  DatabaseHelper._internal();

  static const String dbName = 'wastaget.db';
  static const int dbVersion = 2;

  static const String tableSessions = 'usage_sessions';
  static const String tableVideos = 'video_count_events';
  static const String tableAggregates = 'daily_aggregates';
  static const String tableTrackedApps = 'tracked_apps';

  int cycleStartHour = 0;
  int cycleStartMinute = 0;

  void setCycleStartTime(int hour, int minute) {
    cycleStartHour = hour.clamp(0, 23);
    cycleStartMinute = minute.clamp(0, 59);
  }

  String getCycleDateKey([DateTime? dt]) {
    final target = dt ?? DateTime.now();
    final shifted = target.subtract(Duration(hours: cycleStartHour, minutes: cycleStartMinute));
    return DateFormat('yyyy-MM-dd').format(shifted);
  }

  String getTodayDateKey() {
    return getCycleDateKey();
  }

  Future<Database> get database async {
    if (_database != null) return _database!;
    _database = await _initDatabase();
    return _database!;
  }

  Future<Database> _initDatabase() async {
    final dbPath = await getDatabasesPath();
    final path = join(dbPath, dbName);

    return await openDatabase(
      path,
      version: dbVersion,
      onConfigure: (db) async {
        await db.rawQuery('PRAGMA busy_timeout = 5000');
      },
      onCreate: (db, version) async {
        await _ensureSchema(db);
      },
      onUpgrade: (db, oldVersion, newVersion) async {
        await _ensureSchema(db);
      },
      onOpen: (db) async {
        await _ensureSchema(db);
      },
    );
  }

  Future<void> _ensureSchema(Database db) async {
        await db.execute('''
          CREATE TABLE IF NOT EXISTS $tableSessions (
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
        ''');

        await db.execute('''
          CREATE TABLE IF NOT EXISTS $tableVideos (
            id TEXT PRIMARY KEY,
            package_name TEXT NOT NULL,
            feed_type TEXT NOT NULL,
            event_timestamp INTEGER NOT NULL,
            local_date_key TEXT NOT NULL,
            detection_method TEXT NOT NULL,
            confidence_category TEXT NOT NULL,
            deduplication_key TEXT NOT NULL
          );
        ''');

        await db.execute('''
          CREATE TABLE IF NOT EXISTS $tableAggregates (
            local_date_key TEXT PRIMARY KEY,
            total_duration_ms INTEGER NOT NULL DEFAULT 0,
            total_videos_count INTEGER NOT NULL DEFAULT 0,
            session_count INTEGER NOT NULL DEFAULT 0,
            longest_session_ms INTEGER NOT NULL DEFAULT 0,
            updated_at INTEGER NOT NULL
          );
        ''');

        await db.execute('''
          CREATE TABLE IF NOT EXISTS $tableTrackedApps (
            package_name TEXT PRIMARY KEY,
            app_name TEXT NOT NULL,
            is_social_candidate INTEGER NOT NULL DEFAULT 1,
            reels_supported INTEGER NOT NULL DEFAULT 0,
            is_experimental INTEGER NOT NULL DEFAULT 0,
            is_selected INTEGER NOT NULL DEFAULT 1
          );
        ''');

        await db.execute('CREATE INDEX IF NOT EXISTS idx_sessions_date ON $tableSessions(local_date_key);');
        await db.execute('CREATE INDEX IF NOT EXISTS idx_sessions_pkg ON $tableSessions(package_name);');
        await db.execute('CREATE INDEX IF NOT EXISTS idx_videos_date ON $tableVideos(local_date_key);');
        await db.execute('CREATE INDEX IF NOT EXISTS idx_videos_pkg ON $tableVideos(package_name);');
  }

  // 1. Session Insert & Retrieval
  Future<int> insertSession(UsageSession session) async {
    final db = await database;
    final res = await db.insert(
      tableSessions,
      session.toMap(),
      conflictAlgorithm: ConflictAlgorithm.replace,
    );
    await recalculateDailyAggregate(session.localDateKey);
    return res;
  }

  Future<int> insertVideoCountEvent(VideoCountEvent event) async {
    final db = await database;
    final res = await db.insert(
      tableVideos,
      event.toMap(),
      conflictAlgorithm: ConflictAlgorithm.ignore,
    );
    await recalculateDailyAggregate(event.localDateKey);
    return res;
  }

  Future<List<UsageSession>> getSessionsForDate(String dateKey) async {
    final db = await database;
    final maps = await db.query(
      tableSessions,
      where: 'local_date_key = ?',
      whereArgs: [dateKey],
      orderBy: 'session_start_wall_time DESC',
    );
    return maps.map((m) => UsageSession.fromMap(m)).toList();
  }

  Future<int> getTodayTotalUsageMs(String dateKey) async {
    final db = await database;
    final result = await db.rawQuery(
      'SELECT SUM(elapsed_duration_ms) as total FROM $tableSessions WHERE local_date_key = ?',
      [dateKey],
    );
    return (result.first['total'] as int?) ?? 0;
  }

  Future<int> getTodayTotalVideosCount(String dateKey) async {
    final db = await database;
    final result = await db.rawQuery(
      'SELECT COUNT(*) as count FROM $tableVideos WHERE local_date_key = ?',
      [dateKey],
    );
    return (result.first['count'] as int?) ?? 0;
  }

  // Breakdown of each app for today
  Future<List<Map<String, dynamic>>> getTodayAppBreakdown(String dateKey) async {
    final db = await database;
    final totalMs = await getTodayTotalUsageMs(dateKey);

    final usageList = await db.rawQuery('''
      SELECT 
        package_name,
        app_name,
        SUM(elapsed_duration_ms) as duration_ms,
        COUNT(*) as session_count
      FROM $tableSessions
      WHERE local_date_key = ?
      GROUP BY package_name, app_name
      ORDER BY duration_ms DESC
    ''', [dateKey]);

    final videoList = await db.rawQuery('''
      SELECT 
        package_name,
        COUNT(*) as video_count
      FROM $tableVideos
      WHERE local_date_key = ?
      GROUP BY package_name
    ''', [dateKey]);

    final videoMap = {
      for (var row in videoList)
        row['package_name'] as String: row['video_count'] as int,
    };

    final usageMap = <String, Map<String, dynamic>>{};
    for (final row in usageList) {
      usageMap[row['package_name'] as String] = row;
    }

    // Include any apps that have counted videos in this cycle even if their session hasn't ended yet
    final missingPkgs = videoMap.keys.where((pkg) => !usageMap.containsKey(pkg)).toList();
    final trackedNameMap = <String, String>{};
    if (missingPkgs.isNotEmpty) {
      final trackedRows = await db.query(tableTrackedApps, columns: ['package_name', 'app_name']);
      for (final tr in trackedRows) {
        trackedNameMap[tr['package_name'] as String] = tr['app_name'] as String;
      }
    }

    final allPackages = <String>[
      ...usageMap.keys,
      ...missingPkgs,
    ];

    return allPackages.map((pkg) {
      final row = usageMap[pkg];
      final dur = (row?['duration_ms'] as int?) ?? 0;
      final sessCount = (row?['session_count'] as int?) ?? 0;
      final appName = (row?['app_name'] as String?) ??
          trackedNameMap[pkg] ??
          _fallbackAppName(pkg);
      final vCount = videoMap[pkg] ?? 0;
      final percentage = totalMs > 0 ? (dur / totalMs) : 0.0;

      return {
        'package_name': pkg,
        'app_name': appName,
        'duration_ms': dur,
        'session_count': sessCount,
        'video_count': vCount,
        'percentage': percentage,
      };
    }).toList();
  }

  String _fallbackAppName(String packageName) {
    if (packageName.contains('facebook')) return 'Facebook';
    if (packageName.contains('youtube')) return 'YouTube';
    if (packageName.contains('instagram')) return 'Instagram';
    if (packageName.contains('musically')) return 'TikTok';
    if (packageName.contains('like')) return 'Likee';
    if (packageName.contains('snapchat')) return 'Snapchat';
    return packageName;
  }

  // Hourly usage distribution (0 to 23) in milliseconds
  Future<List<int>> getHourlyDistribution(String dateKey) async {
    final sessions = await getSessionsForDate(dateKey);
    final hourly = List<int>.filled(24, 0);

    for (final session in sessions) {
      final dt = DateTime.fromMillisecondsSinceEpoch(session.sessionStartWallTime);
      final hour = dt.hour.clamp(0, 23);
      hourly[hour] += session.elapsedDurationMs;
    }
    return hourly;
  }

  // Weekly Trend (last 7 cycles including active cycle)
  Future<List<DailyAggregate>> getWeeklyTrend() async {
    final now = DateTime.now();
    final aggregates = <DailyAggregate>[];

    for (int i = 6; i >= 0; i--) {
      final day = now.subtract(Duration(days: i));
      final dateKey = getCycleDateKey(day);
      final row = await getDailyAggregate(dateKey);
      aggregates.add(row);
    }
    return aggregates;
  }

  // Monthly Trend (daily usage for specified year and month)
  Future<List<DailyAggregate>> getMonthlyTrend(int year, int month) async {
    final format = DateFormat('yyyy-MM-dd');
    final daysInMonth = DateTime(year, month + 1, 0).day;
    final aggregates = <DailyAggregate>[];

    for (int day = 1; day <= daysInMonth; day++) {
      final dateKey = format.format(DateTime(year, month, day));
      final row = await getDailyAggregate(dateKey);
      aggregates.add(row);
    }
    return aggregates;
  }

  // Yearly Trend (12 months of usage in ms)
  Future<List<Map<String, dynamic>>> getYearlyTrend(int year) async {
    final db = await database;
    final result = <Map<String, dynamic>>[];

    for (int month = 1; month <= 12; month++) {
      final monthPrefix = '$year-${month.toString().padLeft(2, '0')}-%';
      final row = await db.rawQuery('''
        SELECT 
          COALESCE(SUM(elapsed_duration_ms), 0) as total_dur,
          COUNT(*) as session_cnt
        FROM $tableSessions
        WHERE local_date_key LIKE ?
      ''', [monthPrefix]);

      final videoRow = await db.rawQuery('''
        SELECT COUNT(*) as video_cnt
        FROM $tableVideos
        WHERE local_date_key LIKE ?
      ''', [monthPrefix]);

      result.add({
        'month': month,
        'duration_ms': (row.first['total_dur'] as int?) ?? 0,
        'session_count': (row.first['session_cnt'] as int?) ?? 0,
        'video_count': (videoRow.first['video_cnt'] as int?) ?? 0,
      });
    }
    return result;
  }

  // App Detailed Stats
  Future<Map<String, dynamic>> getAppDetailedStats(String packageName) async {
    final db = await database;
    final todayKey = getTodayDateKey();
    final now = DateTime.now();

    // Today
    final todayRow = await db.rawQuery('''
      SELECT COALESCE(SUM(elapsed_duration_ms), 0) as dur, COUNT(*) as cnt
      FROM $tableSessions WHERE package_name = ? AND local_date_key = ?
    ''', [packageName, todayKey]);

    final todayVideoRow = await db.rawQuery('''
      SELECT COUNT(*) as cnt FROM $tableVideos WHERE package_name = ? AND local_date_key = ?
    ''', [packageName, todayKey]);

    // Last 7 days
    final weekStartKey = getCycleDateKey(now.subtract(const Duration(days: 6)));
    final weekRow = await db.rawQuery('''
      SELECT COALESCE(SUM(elapsed_duration_ms), 0) as dur, COUNT(*) as cnt, COALESCE(MAX(elapsed_duration_ms), 0) as longest
      FROM $tableSessions WHERE package_name = ? AND local_date_key >= ?
    ''', [packageName, weekStartKey]);

    // Last 30 days
    final monthStartKey = getCycleDateKey(now.subtract(const Duration(days: 29)));
    final monthRow = await db.rawQuery('''
      SELECT COALESCE(SUM(elapsed_duration_ms), 0) as dur, COUNT(*) as cnt
      FROM $tableSessions WHERE package_name = ? AND local_date_key >= ?
    ''', [packageName, monthStartKey]);

    // Current Year
    final yearPrefix = '${now.year}-%';
    final yearRow = await db.rawQuery('''
      SELECT COALESCE(SUM(elapsed_duration_ms), 0) as dur, COUNT(*) as cnt
      FROM $tableSessions WHERE package_name = ? AND local_date_key LIKE ?
    ''', [packageName, yearPrefix]);

    final totalVideosRow = await db.rawQuery('''
      SELECT COUNT(*) as cnt FROM $tableVideos WHERE package_name = ?
    ''', [packageName]);

    final totalVideos = (totalVideosRow.first['cnt'] as int?) ?? 0;
    final todayDur = (todayRow.first['dur'] as int?) ?? 0;
    final weekDur = (weekRow.first['dur'] as int?) ?? 0;
    final monthDur = (monthRow.first['dur'] as int?) ?? 0;
    final yearDur = (yearRow.first['dur'] as int?) ?? 0;
    final weekSessionCount = (weekRow.first['cnt'] as int?) ?? 0;
    final longestSessionMs = (weekRow.first['longest'] as int?) ?? 0;

    final avgDailyMs = (weekDur / 7).round();

    // 7-day usage chart points for this app
    final dailyHistory = <int>[];
    for (int i = 6; i >= 0; i--) {
      final d = getCycleDateKey(now.subtract(Duration(days: i)));
      final dRow = await db.rawQuery('''
        SELECT COALESCE(SUM(elapsed_duration_ms), 0) as dur
        FROM $tableSessions WHERE package_name = ? AND local_date_key = ?
      ''', [packageName, d]);
      dailyHistory.add((dRow.first['dur'] as int?) ?? 0);
    }

    return {
      'today_duration_ms': todayDur,
      'today_video_count': (todayVideoRow.first['cnt'] as int?) ?? 0,
      'week_duration_ms': weekDur,
      'month_duration_ms': monthDur,
      'year_duration_ms': yearDur,
      'average_daily_ms': avgDailyMs,
      'week_session_count': weekSessionCount,
      'longest_session_ms': longestSessionMs,
      'total_video_count': totalVideos,
      'daily_history_7d': dailyHistory,
    };
  }

  // Session History
  Future<List<UsageSession>> getSessionHistory({
    String? packageName,
    String? dateKey,
    int limit = 100,
  }) async {
    final db = await database;
    String? whereClause;
    List<dynamic>? whereArgs;

    if (packageName != null && dateKey != null) {
      whereClause = 'package_name = ? AND local_date_key = ?';
      whereArgs = [packageName, dateKey];
    } else if (packageName != null) {
      whereClause = 'package_name = ?';
      whereArgs = [packageName];
    } else if (dateKey != null) {
      whereClause = 'local_date_key = ?';
      whereArgs = [dateKey];
    }

    final maps = await db.query(
      tableSessions,
      where: whereClause,
      whereArgs: whereArgs,
      orderBy: 'session_start_wall_time DESC',
      limit: limit,
    );
    return maps.map((m) => UsageSession.fromMap(m)).toList();
  }

  // Daily Aggregate Helper
  Future<DailyAggregate> getDailyAggregate(String dateKey) async {
    final db = await database;
    final maps = await db.query(
      tableAggregates,
      where: 'local_date_key = ?',
      whereArgs: [dateKey],
    );

    if (maps.isNotEmpty) {
      return DailyAggregate.fromMap(maps.first);
    }

    // If not in aggregates table, compute live from sessions
    return await recalculateDailyAggregate(dateKey);
  }

  Future<DailyAggregate> recalculateDailyAggregate(String dateKey) async {
    final db = await database;
    final sessionRow = await db.rawQuery('''
      SELECT 
        COALESCE(SUM(elapsed_duration_ms), 0) as total_dur,
        COUNT(*) as sess_cnt,
        COALESCE(MAX(elapsed_duration_ms), 0) as longest_sess
      FROM $tableSessions WHERE local_date_key = ?
    ''', [dateKey]);

    final videoRow = await db.rawQuery('''
      SELECT COUNT(*) as video_cnt FROM $tableVideos WHERE local_date_key = ?
    ''', [dateKey]);

    final totalDur = (sessionRow.first['total_dur'] as int?) ?? 0;
    final sessCnt = (sessionRow.first['sess_cnt'] as int?) ?? 0;
    final longestSess = (sessionRow.first['longest_sess'] as int?) ?? 0;
    final videoCnt = (videoRow.first['video_cnt'] as int?) ?? 0;

    final aggregate = DailyAggregate(
      localDateKey: dateKey,
      totalDurationMs: totalDur,
      totalVideosCount: videoCnt,
      sessionCount: sessCnt,
      longestSessionMs: longestSess,
      updatedAt: DateTime.now().millisecondsSinceEpoch,
    );

    await db.insert(
      tableAggregates,
      aggregate.toMap(),
      conflictAlgorithm: ConflictAlgorithm.replace,
    );
    return aggregate;
  }

  // Tracked Apps Management
  Future<void> saveTrackedApps(List<Map<String, dynamic>> apps) async {
    final db = await database;
    final batch = db.batch();
    for (final app in apps) {
      batch.insert(
        tableTrackedApps,
        {
          'package_name': app['package_name'],
          'app_name': app['app_name'],
          'is_social_candidate': (app['is_social_candidate'] as bool? ?? true) ? 1 : 0,
          'reels_supported': (app['reels_supported'] as bool? ?? false) ? 1 : 0,
          'is_experimental': (app['is_experimental'] as bool? ?? false) ? 1 : 0,
          'is_selected': (app['is_selected'] as bool? ?? true) ? 1 : 0,
        },
        conflictAlgorithm: ConflictAlgorithm.replace,
      );
    }
    await batch.commit(noResult: true);
  }

  Future<List<String>> getSelectedPackages() async {
    final db = await database;
    final rows = await db.query(
      tableTrackedApps,
      columns: ['package_name'],
      where: 'is_selected = 1',
    );
    return rows.map((r) => r['package_name'] as String).toList();
  }

  Future<void> updateAppSelection(String packageName, bool isSelected) async {
    final db = await database;
    await db.update(
      tableTrackedApps,
      {'is_selected': isSelected ? 1 : 0},
      where: 'package_name = ?',
      whereArgs: [packageName],
    );
  }

  // Data Deletion
  Future<void> deleteSession(String id) async {
    final db = await database;
    final rows = await db.query(tableSessions, columns: ['local_date_key'], where: 'id = ?', whereArgs: [id]);
    await db.delete(tableSessions, where: 'id = ?', whereArgs: [id]);
    if (rows.isNotEmpty) {
      final dateKey = rows.first['local_date_key'] as String;
      await recalculateDailyAggregate(dateKey);
    }
  }

  Future<void> clearAppHistory(String packageName) async {
    final db = await database;
    await db.delete(tableSessions, where: 'package_name = ?', whereArgs: [packageName]);
    await db.delete(tableVideos, where: 'package_name = ?', whereArgs: [packageName]);
  }

  Future<void> reindexDatesForCycle(int hour, int minute) async {
    setCycleStartTime(hour, minute);
    final db = await database;
    final affectedKeys = <String>{getTodayDateKey()};

    await db.transaction((txn) async {
      final sessions = await txn.query(
        tableSessions,
        columns: ['id', 'session_start_wall_time', 'local_date_key'],
      );
      for (final row in sessions) {
        final id = row['id'] as String;
        final startWall = row['session_start_wall_time'] as int;
        final oldKey = row['local_date_key'] as String;
        final newKey = getCycleDateKey(DateTime.fromMillisecondsSinceEpoch(startWall));
        if (oldKey != newKey) {
          affectedKeys.add(oldKey);
          affectedKeys.add(newKey);
          await txn.update(
            tableSessions,
            {'local_date_key': newKey},
            where: 'id = ?',
            whereArgs: [id],
          );
        }
      }

      final videos = await txn.query(
        tableVideos,
        columns: ['id', 'event_timestamp', 'local_date_key'],
      );
      for (final row in videos) {
        final id = row['id'] as String;
        final ts = row['event_timestamp'] as int;
        final oldKey = row['local_date_key'] as String;
        final newKey = getCycleDateKey(DateTime.fromMillisecondsSinceEpoch(ts));
        if (oldKey != newKey) {
          affectedKeys.add(oldKey);
          affectedKeys.add(newKey);
          await txn.update(
            tableVideos,
            {'local_date_key': newKey},
            where: 'id = ?',
            whereArgs: [id],
          );
        }
      }
    });

    for (final key in affectedKeys) {
      await recalculateDailyAggregate(key);
    }
  }

  Future<void> clearAllHistory() async {
    final db = await database;
    await db.delete(tableSessions);
    await db.delete(tableVideos);
    await db.delete(tableAggregates);
  }

  // Export Data (JSON & CSV)
  Future<String> exportAllDataAsJson() async {
    final db = await database;
    final sessions = await db.query(tableSessions);
    final videos = await db.query(tableVideos);
    final aggregates = await db.query(tableAggregates);

    final exportData = {
      'app': 'WastageT',
      'exported_at': DateTime.now().toIso8601String(),
      'sessions': sessions,
      'videos': videos,
      'daily_aggregates': aggregates,
    };
    return const JsonEncoder.withIndent('  ').convert(exportData);
  }

  Future<String> exportSessionsAsCsv() async {
    final db = await database;
    final sessions = await db.query(tableSessions, orderBy: 'session_start_wall_time ASC');

    final buffer = StringBuffer();
    buffer.writeln('ID,Package,AppName,StartTime,EndTime,DurationMs,DateKey,Source,Reason');

    for (final s in sessions) {
      buffer.writeln(
        '${s['id']},'
        '${s['package_name']},'
        '"${s['app_name']}",'
        '${s['session_start_wall_time']},'
        '${s['session_end_wall_time']},'
        '${s['elapsed_duration_ms']},'
        '${s['local_date_key']},'
        '${s['tracking_source']},'
        '${s['completion_reason']}',
      );
    }
    return buffer.toString();
  }
}
