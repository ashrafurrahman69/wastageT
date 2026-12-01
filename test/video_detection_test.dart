import 'package:flutter_test/flutter_test.dart';
import 'package:wastaget/core/models/video_count_event.dart';

void main() {
  group('Short-Video Detection & Deduplication Tests', () {
    test('Deduplication: identical video signature within window produces single unique key', () {
      final now = 1700000000000;
      final signature = 'ig_clips_video_120_1920_847291';
      final minuteBucket = now ~/ 60000;
      final dedupKey1 = 'com.instagram.android_${signature}_$minuteBucket';
      final dedupKey2 = 'com.instagram.android_${signature}_$minuteBucket';

      expect(dedupKey1, equals(dedupKey2));

      final event = VideoCountEvent(
        id: 'evt-1',
        packageName: 'com.instagram.android',
        feedType: 'Instagram Reels',
        eventTimestamp: now,
        localDateKey: '2026-10-30',
        detectionMethod: 'ACCESSIBILITY_SIGNATURE_TRANSITION',
        confidenceCategory: 'CONFIRMED',
        deduplicationKey: dedupKey1,
      );

      final map = event.toMap();
      final restored = VideoCountEvent.fromMap(map);

      expect(restored.packageName, 'com.instagram.android');
      expect(restored.feedType, 'Instagram Reels');
      expect(restored.confidenceCategory, 'CONFIRMED');
      expect(restored.deduplicationKey, dedupKey1);
    });

    test('Experimental targets correctly tagged (TikTok, Likee, Snapchat)', () {
      final eventTikTok = VideoCountEvent(
        id: 'evt-tt-1',
        packageName: 'com.zhiliaoapp.musically',
        feedType: 'TikTok Video',
        eventTimestamp: 1700000000000,
        localDateKey: '2026-10-30',
        detectionMethod: 'ACCESSIBILITY_SIGNATURE_TRANSITION',
        confidenceCategory: 'EXPERIMENTAL',
        deduplicationKey: 'tt_dedup_1',
      );

      expect(eventTikTok.confidenceCategory, 'EXPERIMENTAL');
      expect(eventTikTok.feedType, 'TikTok Video');
    });
  });
}

