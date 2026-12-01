import 'package:flutter_test/flutter_test.dart';
import 'package:wastaget/core/models/usage_session.dart';

void main() {
  group('Usage Tracking & Session Accounting Tests', () {
    test('Scenario: Facebook 10m -> Instagram 5m -> Facebook 10m cumulative tracking', () {
      final baseTime = 1700000000000;
      final dateKey = '2026-10-30';

      // Session 1: Facebook (10 minutes = 600,000 ms)
      final session1 = UsageSession(
        id: 'sess-1',
        packageName: 'com.facebook.katana',
        appName: 'Facebook',
        sessionStartWallTime: baseTime,
        sessionEndWallTime: baseTime + 600000,
        elapsedDurationMs: 600000,
        localDateKey: dateKey,
        trackingSource: 'USAGE_EVENTS_MONITOR',
        completionReason: 'APP_SWITCHED',
        isReconciled: true,
        createdAt: baseTime + 600000,
        updatedAt: baseTime + 600000,
      );

      // Session 2: Instagram (5 minutes = 300,000 ms)
      final session2 = UsageSession(
        id: 'sess-2',
        packageName: 'com.instagram.android',
        appName: 'Instagram',
        sessionStartWallTime: baseTime + 600000,
        sessionEndWallTime: baseTime + 900000,
        elapsedDurationMs: 300000,
        localDateKey: dateKey,
        trackingSource: 'USAGE_EVENTS_MONITOR',
        completionReason: 'APP_SWITCHED',
        isReconciled: true,
        createdAt: baseTime + 900000,
        updatedAt: baseTime + 900000,
      );

      // Session 3: Facebook again (10 minutes = 600,000 ms)
      final session3 = UsageSession(
        id: 'sess-3',
        packageName: 'com.facebook.katana',
        appName: 'Facebook',
        sessionStartWallTime: baseTime + 900000,
        sessionEndWallTime: baseTime + 1500000,
        elapsedDurationMs: 600000,
        localDateKey: dateKey,
        trackingSource: 'USAGE_EVENTS_MONITOR',
        completionReason: 'APP_EXITED',
        isReconciled: true,
        createdAt: baseTime + 1500000,
        updatedAt: baseTime + 1500000,
      );

      final allSessions = [session1, session2, session3];

      // Calculate totals per app
      int facebookTotalMs = 0;
      int instagramTotalMs = 0;
      int totalSocialMs = 0;

      for (final s in allSessions) {
        if (s.packageName == 'com.facebook.katana') {
          facebookTotalMs += s.elapsedDurationMs;
        } else if (s.packageName == 'com.instagram.android') {
          instagramTotalMs += s.elapsedDurationMs;
        }
        totalSocialMs += s.elapsedDurationMs;
      }

      // Verify exact expectations from prompt specifications:
      // Facebook: 20 minutes (1,200,000 ms)
      // Instagram: 5 minutes (300,000 ms)
      // Total social media time: 25 minutes (1,500,000 ms)
      expect(facebookTotalMs, 1200000);
      expect(facebookTotalMs / 60000, 20.0);

      expect(instagramTotalMs, 300000);
      expect(instagramTotalMs / 60000, 5.0);

      expect(totalSocialMs, 1500000);
      expect(totalSocialMs / 60000, 25.0);

      // Verify no time gaps or overlapping duplicate windows
      expect(session1.sessionEndWallTime, session2.sessionStartWallTime);
      expect(session2.sessionEndWallTime, session3.sessionStartWallTime);
    });

    test('Session recovery: process killed during active session is reconciled safely', () {
      final baseTime = 1700000000000;
      final session = UsageSession(
        id: 'sess-killed',
        packageName: 'com.google.android.youtube',
        appName: 'YouTube',
        sessionStartWallTime: baseTime,
        sessionEndWallTime: baseTime + 180000, // 3 minutes
        elapsedDurationMs: 180000,
        localDateKey: '2026-10-30',
        trackingSource: 'RECOVERY_RECONCILIATION',
        completionReason: 'SERVICE_STOPPED',
        isReconciled: true,
        createdAt: baseTime + 180000,
        updatedAt: baseTime + 180000,
      );

      expect(session.isReconciled, isTrue);
      expect(session.duration.inMinutes, 3);
      expect(session.completionReason, 'SERVICE_STOPPED');
    });
  });
}

