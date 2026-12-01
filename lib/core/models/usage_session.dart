class UsageSession {
  final String id;
  final String packageName;
  final String appName;
  final int sessionStartWallTime;
  final int sessionEndWallTime;
  final int elapsedDurationMs;
  final String localDateKey;
  final String trackingSource;
  final String completionReason;
  final bool isReconciled;
  final int createdAt;
  final int updatedAt;

  UsageSession({
    required this.id,
    required this.packageName,
    required this.appName,
    required this.sessionStartWallTime,
    required this.sessionEndWallTime,
    required this.elapsedDurationMs,
    required this.localDateKey,
    required this.trackingSource,
    required this.completionReason,
    this.isReconciled = true,
    required this.createdAt,
    required this.updatedAt,
  });

  Map<String, dynamic> toMap() {
    return {
      'id': id,
      'package_name': packageName,
      'app_name': appName,
      'session_start_wall_time': sessionStartWallTime,
      'session_end_wall_time': sessionEndWallTime,
      'elapsed_duration_ms': elapsedDurationMs,
      'local_date_key': localDateKey,
      'tracking_source': trackingSource,
      'completion_reason': completionReason,
      'is_reconciled': isReconciled ? 1 : 0,
      'created_at': createdAt,
      'updated_at': updatedAt,
    };
  }

  factory UsageSession.fromMap(Map<String, dynamic> map) {
    return UsageSession(
      id: map['id'] as String,
      packageName: map['package_name'] as String,
      appName: map['app_name'] as String,
      sessionStartWallTime: map['session_start_wall_time'] as int,
      sessionEndWallTime: map['session_end_wall_time'] as int,
      elapsedDurationMs: map['elapsed_duration_ms'] as int,
      localDateKey: map['local_date_key'] as String,
      trackingSource: map['tracking_source'] as String,
      completionReason: map['completion_reason'] as String,
      isReconciled: (map['is_reconciled'] as int? ?? 1) == 1,
      createdAt: map['created_at'] as int,
      updatedAt: map['updated_at'] as int,
    );
  }

  Duration get duration => Duration(milliseconds: elapsedDurationMs);
  DateTime get startTime => DateTime.fromMillisecondsSinceEpoch(sessionStartWallTime);
  DateTime get endTime => DateTime.fromMillisecondsSinceEpoch(sessionEndWallTime);
}

