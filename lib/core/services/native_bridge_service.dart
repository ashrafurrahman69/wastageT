import 'dart:async';
import 'package:flutter/services.dart';
import '../models/tracked_app.dart';

class NativeBridgeService {
  static const MethodChannel _methodChannel = MethodChannel('com.dhurbolab.wastaget/tracking');
  static const EventChannel _eventChannel = EventChannel('com.dhurbolab.wastaget/tracking_events');

  static final NativeBridgeService instance = NativeBridgeService._internal();
  NativeBridgeService._internal();

  Stream<Map<String, dynamic>>? _trackingEventsStream;

  Stream<Map<String, dynamic>> get trackingEventsStream {
    _trackingEventsStream ??= _eventChannel
        .receiveBroadcastStream()
        .map((event) => Map<String, dynamic>.from(event as Map));
    return _trackingEventsStream!;
  }

  Future<Map<String, bool>> checkPermissions() async {
    try {
      final res = await _methodChannel.invokeMethod<Map>('checkPermissions');
      if (res != null) {
        return {
          'usageAccess': res['usageAccess'] as bool? ?? false,
          'overlay': res['overlay'] as bool? ?? false,
          'accessibility': res['accessibility'] as bool? ?? false,
          'notifications': res['notifications'] as bool? ?? false,
          'batteryOptimizationIgnored': res['batteryOptimizationIgnored'] as bool? ?? false,
        };
      }
    } catch (e) {
      // In non-Android or mock environment
    }
    return {
      'usageAccess': false,
      'overlay': false,
      'accessibility': false,
      'notifications': false,
      'batteryOptimizationIgnored': false,
    };
  }

  Future<bool> requestUsageAccess() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('requestUsageAccess');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> requestOverlayPermission() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('requestOverlayPermission');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> requestAccessibilityPermission() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('requestAccessibilityPermission');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> requestBatteryOptimization() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('requestBatteryOptimization');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> requestNotificationPermission() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('requestNotificationPermission');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<List<TrackedApp>> getInstalledApps() async {
    try {
      final res = await _methodChannel.invokeMethod<List>('getInstalledApps');
      if (res != null) {
        return res.map((item) {
          final map = Map<String, dynamic>.from(item as Map);
          final iconBytes = map['iconBytes'] as Uint8List?;
          return TrackedApp(
            packageName: map['packageName'] as String,
            appName: map['appName'] as String,
            isSocialCandidate: map['isSocialCandidate'] as bool? ?? false,
            reelsSupported: map['reelsSupported'] as bool? ?? false,
            isExperimental: map['isExperimental'] as bool? ?? false,
            isSelected: map['isSocialCandidate'] as bool? ?? false,
            iconBytes: iconBytes != null && iconBytes.isNotEmpty ? iconBytes : null,
          );
        }).toList();
      }
    } catch (e) {
      // Return default list if native call fails
    }

    return _getDefaultCandidateApps();
  }

  Future<bool> startTrackingService() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('startTrackingService');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> stopTrackingService() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('stopTrackingService');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> isTrackingActive() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('isTrackingActive');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> updateTrackedApps(List<String> packages) async {
    try {
      final res = await _methodChannel.invokeMethod<bool>(
        'updateTrackedApps',
        {'packages': packages},
      );
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> updateGoals({
    required int dailyTimeGoalMinutes,
    required int dailyVideoGoal,
    required Map<String, int> perAppLimits,
  }) async {
    try {
      final res = await _methodChannel.invokeMethod<bool>(
        'updateGoals',
        {
          'dailyTimeGoalMinutes': dailyTimeGoalMinutes,
          'dailyVideoGoal': dailyVideoGoal,
          'perAppLimits': perAppLimits,
        },
      );
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> testShowOverlay() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('testShowOverlay');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> testShowInterventionSticker({
    String level = 'GENTLE',
    int reels = 15,
    int timeMs = 1800000,
  }) async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('testShowInterventionSticker', {
        'level': level,
        'reels': reels,
        'timeMs': timeMs,
      });
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<Map<String, dynamic>?> getLiveTrackingState() async {
    try {
      final res = await _methodChannel.invokeMethod<Map>('getLiveTrackingState');
      if (res != null) {
        return Map<String, dynamic>.from(res);
      }
    } catch (_) {}
    return null;
  }

  Future<bool> setCycleStartTime(int hour, int minute) async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('setCycleStartTime', {
        'hour': hour,
        'minute': minute,
      });
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<Map<String, int>?> getCycleStartTime() async {
    try {
      final res = await _methodChannel.invokeMethod<Map>('getCycleStartTime');
      if (res != null) {
        return {
          'hour': (res['hour'] as num?)?.toInt() ?? 0,
          'minute': (res['minute'] as num?)?.toInt() ?? 0,
        };
      }
    } catch (_) {}
    return null;
  }

  Future<bool> clearNativeTrackingState() async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('clearNativeTrackingState');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> setStickerLanguage(String language) async {
    try {
      final res = await _methodChannel.invokeMethod<bool>('setStickerLanguage', {
        'language': language,
      });
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<String> getStickerLanguage() async {
    try {
      final res = await _methodChannel.invokeMethod<String>('getStickerLanguage');
      return res ?? 'en';
    } catch (_) {
      return 'en';
    }
  }

  Future<void> triggerNativeLimitNotification(String title, String message) async {
    try {
      await _methodChannel.invokeMethod('triggerNativeLimitNotification', {
        'title': title,
        'message': message,
      });
    } catch (_) {}
  }

  List<TrackedApp> _getDefaultCandidateApps() {
    return [
      TrackedApp(
        packageName: 'com.instagram.android',
        appName: 'Instagram',
        isSocialCandidate: true,
        reelsSupported: true,
        isExperimental: false,
        isSelected: true,
      ),
      TrackedApp(
        packageName: 'com.google.android.youtube',
        appName: 'YouTube',
        isSocialCandidate: true,
        reelsSupported: true,
        isExperimental: false,
        isSelected: true,
      ),
      TrackedApp(
        packageName: 'com.facebook.katana',
        appName: 'Facebook',
        isSocialCandidate: true,
        reelsSupported: true,
        isExperimental: false,
        isSelected: true,
      ),
      TrackedApp(
        packageName: 'com.zhiliaoapp.musically',
        appName: 'TikTok',
        isSocialCandidate: true,
        reelsSupported: true,
        isExperimental: true,
        isSelected: true,
      ),
      TrackedApp(
        packageName: 'video.like',
        appName: 'Likee',
        isSocialCandidate: true,
        reelsSupported: true,
        isExperimental: true,
        isSelected: false,
      ),
      TrackedApp(
        packageName: 'com.snapchat.android',
        appName: 'Snapchat',
        isSocialCandidate: true,
        reelsSupported: true,
        isExperimental: true,
        isSelected: true,
      ),
    ];
  }
}

