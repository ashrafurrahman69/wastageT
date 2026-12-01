class DailyAggregate {
  final String localDateKey;
  final int totalDurationMs;
  final int totalVideosCount;
  final int sessionCount;
  final int longestSessionMs;
  final int updatedAt;

  DailyAggregate({
    required this.localDateKey,
    required this.totalDurationMs,
    required this.totalVideosCount,
    required this.sessionCount,
    required this.longestSessionMs,
    required this.updatedAt,
  });

  Map<String, dynamic> toMap() {
    return {
      'local_date_key': localDateKey,
      'total_duration_ms': totalDurationMs,
      'total_videos_count': totalVideosCount,
      'session_count': sessionCount,
      'longest_session_ms': longestSessionMs,
      'updated_at': updatedAt,
    };
  }

  factory DailyAggregate.fromMap(Map<String, dynamic> map) {
    return DailyAggregate(
      localDateKey: map['local_date_key'] as String,
      totalDurationMs: map['total_duration_ms'] as int? ?? 0,
      totalVideosCount: map['total_videos_count'] as int? ?? 0,
      sessionCount: map['session_count'] as int? ?? 0,
      longestSessionMs: map['longest_session_ms'] as int? ?? 0,
      updatedAt: map['updated_at'] as int? ?? 0,
    );
  }

  Duration get totalDuration => Duration(milliseconds: totalDurationMs);
  Duration get longestSession => Duration(milliseconds: longestSessionMs);
}

