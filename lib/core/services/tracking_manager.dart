import 'dart:async';
import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../database/database_helper.dart';
import '../models/tracked_app.dart';
import '../models/wellbeing_goals.dart';
import 'native_bridge_service.dart';

class TrackingManager extends ChangeNotifier {
  static final TrackingManager instance = TrackingManager._internal();
  TrackingManager._internal();

  final DatabaseHelper _db = DatabaseHelper.instance;
  final NativeBridgeService _native = NativeBridgeService.instance;

  StreamSubscription? _eventSubscription;

  // Onboarding state
  bool isOnboardingCompleted = false;

  // Permissions state
  bool hasUsageAccess = false;
  bool hasOverlayPermission = false;
  bool hasAccessibilityPermission = false;
  bool hasNotificationPermission = false;
  bool isBatteryOptimizationIgnored = false;

  // Service running
  bool isServiceActive = false;

  // Live session state
  String? activePackage;
  String activeAppName = '';
  int currentSessionDurationMs = 0;
  int todayLiveAppDurationMs = 0;
  int todayLiveTotalDurationMs = 0;
  int todayLiveVideoCount = 0;
  bool isFeedActive = false;
  String? currentFeedType;

  // Stored stats for today & yesterday
  int storedTodayUsageMs = 0;
  int storedYesterdayUsageMs = 0;
  int storedTodayVideosCount = 0;
  List<Map<String, dynamic>> todayAppBreakdown = [];
  List<int> hourlyDistribution = List.filled(24, 0);

  // Tracked apps
  List<TrackedApp> installedApps = [];

  // Goals
  WellbeingGoals goals = WellbeingGoals();

  // Settings
  ThemeMode themeMode = ThemeMode.dark;
  bool isBangla = false;
  int cycleStartHour = 0;
  int cycleStartMinute = 0;
  String stickerLanguage = 'en';

  Future<void> init() async {
    final prefs = await SharedPreferences.getInstance();
    isOnboardingCompleted = prefs.getBool('onboarding_completed') ?? false;
    isBangla = prefs.getBool('is_bangla') ?? false;
    final isDark = prefs.getBool('is_dark_theme') ?? true;
    themeMode = isDark ? ThemeMode.dark : ThemeMode.light;

    cycleStartHour = (prefs.getInt('cycle_start_hour') ?? 0).clamp(0, 23);
    cycleStartMinute = (prefs.getInt('cycle_start_minute') ?? 0).clamp(0, 59);
    _db.setCycleStartTime(cycleStartHour, cycleStartMinute);
    await _native.setCycleStartTime(cycleStartHour, cycleStartMinute);

    stickerLanguage = prefs.getString('sticker_language') ?? 'en';
    await _native.setStickerLanguage(stickerLanguage);

    final timeGoal = prefs.getInt('daily_time_goal') ?? 120;
    final videoGoal = prefs.getInt('daily_video_goal') ?? 100;
    final showTotal = prefs.getBool('overlay_show_total') ?? true;
    final showVideos = prefs.getBool('overlay_show_videos') ?? true;

    goals = WellbeingGoals(
      dailyTimeGoalMinutes: timeGoal,
      dailyVideoGoal: videoGoal,
      showTotalTimeOnOverlay: showTotal,
      showVideoCountOnOverlay: showVideos,
    );

    await checkPermissions();
    await loadInstalledApps();
    await refreshTodayStats();
    await _syncLiveStateFromNative();

    _listenToNativeEvents();
  }

  void _listenToNativeEvents() {
    _eventSubscription?.cancel();
    _eventSubscription = _native.trackingEventsStream.listen((event) {
      final type = event['type'] as String?;
      if (type == 'TICK') {
        activePackage = event['activePackage'] as String?;
        activeAppName = event['activeAppName'] as String? ?? '';
        currentSessionDurationMs = event['sessionDurationMs'] as int? ?? 0;
        todayLiveAppDurationMs = event['todayAppDurationMs'] as int? ?? 0;
        todayLiveTotalDurationMs = event['todayTotalDurationMs'] as int? ?? 0;
        todayLiveVideoCount = event['todayVideoCount'] as int? ?? 0;
        isFeedActive = event['isFeedActive'] as bool? ?? false;
        currentFeedType = event['feedType'] as String?;
        notifyListeners();
      } else if (type == 'SESSION_ENDED') {
        activePackage = null;
        activeAppName = '';
        currentSessionDurationMs = 0;
        isFeedActive = false;
        currentFeedType = null;
        refreshTodayStats();
      } else if (type == 'VIDEO_COUNTED' || type == 'CYCLE_RESET') {
        refreshTodayStats();
      } else if (type == 'ACCESSIBILITY_STATUS') {
        hasAccessibilityPermission = event['enabled'] as bool? ?? false;
        notifyListeners();
      }
    }, onError: (_) {});
  }

  Future<void> _syncLiveStateFromNative() async {
    final liveState = await _native.getLiveTrackingState();
    if (liveState != null) {
      activePackage = liveState['activePackage'] as String?;
      activeAppName = liveState['activeAppName'] as String? ?? '';
      currentSessionDurationMs = liveState['sessionDurationMs'] as int? ?? 0;
      isFeedActive = liveState['isFeedActive'] as bool? ?? false;
      currentFeedType = liveState['feedType'] as String?;
      notifyListeners();
    }
  }

  Future<void> checkPermissions() async {
    final perms = await _native.checkPermissions();
    hasUsageAccess = perms['usageAccess'] ?? false;
    hasOverlayPermission = perms['overlay'] ?? false;
    hasAccessibilityPermission = perms['accessibility'] ?? false;
    hasNotificationPermission = perms['notifications'] ?? false;
    isBatteryOptimizationIgnored = perms['batteryOptimizationIgnored'] ?? false;
    isServiceActive = await _native.isTrackingActive();
    notifyListeners();
  }

  Future<void> loadInstalledApps() async {
    final apps = await _native.getInstalledApps();
    List<String> selectedPkgs = const [];
    try {
      selectedPkgs = await _db.getSelectedPackages();
    } catch (_) {}

    if (selectedPkgs.isNotEmpty) {
      for (var app in apps) {
        app.isSelected = selectedPkgs.contains(app.packageName);
      }
    }
    installedApps = apps;
    notifyListeners();
  }

  Future<void> toggleAppSelection(String packageName, bool selected) async {
    final index = installedApps.indexWhere((a) => a.packageName == packageName);
    if (index != -1) {
      installedApps[index].isSelected = selected;
      await _db.updateAppSelection(packageName, selected);
      final activePkgs = installedApps.where((a) => a.isSelected).map((a) => a.packageName).toList();
      await _native.updateTrackedApps(activePkgs);
      notifyListeners();
    }
  }

  Future<void> selectAllApps(bool select) async {
    for (var app in installedApps) {
      app.isSelected = select;
      await _db.updateAppSelection(app.packageName, select);
    }
    final activePkgs = select ? installedApps.map((a) => a.packageName).toList() : <String>[];
    await _native.updateTrackedApps(activePkgs);
    notifyListeners();
  }

  Future<void> startTracking() async {
    final activePkgs = installedApps.where((a) => a.isSelected).map((a) => a.packageName).toList();
    await _native.updateTrackedApps(activePkgs);
    await _native.updateGoals(
      dailyTimeGoalMinutes: goals.dailyTimeGoalMinutes,
      dailyVideoGoal: goals.dailyVideoGoal,
      perAppLimits: goals.perAppLimitsMinutes,
    );
    await _native.startTrackingService();
    isServiceActive = true;
    notifyListeners();
  }

  Future<void> stopTracking() async {
    await _native.stopTrackingService();
    isServiceActive = false;
    activePackage = null;
    currentSessionDurationMs = 0;
    notifyListeners();
  }

  Future<void> refreshTodayStats() async {
    final todayKey = _db.getTodayDateKey();
    final yesterdayKey = _db.getCycleDateKey(DateTime.now().subtract(const Duration(days: 1)));

    storedTodayUsageMs = await _db.getTodayTotalUsageMs(todayKey);
    storedYesterdayUsageMs = await _db.getTodayTotalUsageMs(yesterdayKey);
    storedTodayVideosCount = await _db.getTodayTotalVideosCount(todayKey);
    todayAppBreakdown = await _db.getTodayAppBreakdown(todayKey);
    hourlyDistribution = await _db.getHourlyDistribution(todayKey);

    notifyListeners();
  }

  Future<void> updateGoals({
    required int dailyTimeGoalMinutes,
    required int dailyVideoGoal,
    Map<String, int>? perAppLimits,
  }) async {
    goals = goals.copyWith(
      dailyTimeGoalMinutes: dailyTimeGoalMinutes,
      dailyVideoGoal: dailyVideoGoal,
      perAppLimitsMinutes: perAppLimits,
    );

    final prefs = await SharedPreferences.getInstance();
    await prefs.setInt('daily_time_goal', dailyTimeGoalMinutes);
    await prefs.setInt('daily_video_goal', dailyVideoGoal);

    await _native.updateGoals(
      dailyTimeGoalMinutes: dailyTimeGoalMinutes,
      dailyVideoGoal: dailyVideoGoal,
      perAppLimits: goals.perAppLimitsMinutes,
    );

    notifyListeners();
  }

  Future<void> completeOnboarding() async {
    isOnboardingCompleted = true;
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool('onboarding_completed', true);

    // Save tracked apps to DB
    final appMaps = installedApps.map((a) => {
      'package_name': a.packageName,
      'app_name': a.appName,
      'is_social_candidate': a.isSocialCandidate,
      'reels_supported': a.reelsSupported,
      'is_experimental': a.isExperimental,
      'is_selected': a.isSelected,
    }).toList();
    await _db.saveTrackedApps(appMaps);

    // Start background tracking service
    await startTracking();
    notifyListeners();
  }

  Future<void> updateCycleStartTime(int hour, int minute, {bool reindexExisting = true}) async {
    cycleStartHour = hour.clamp(0, 23);
    cycleStartMinute = minute.clamp(0, 59);

    final prefs = await SharedPreferences.getInstance();
    await prefs.setInt('cycle_start_hour', cycleStartHour);
    await prefs.setInt('cycle_start_minute', cycleStartMinute);

    await _native.setCycleStartTime(cycleStartHour, cycleStartMinute);
    if (reindexExisting) {
      await _db.reindexDatesForCycle(cycleStartHour, cycleStartMinute);
    } else {
      _db.setCycleStartTime(cycleStartHour, cycleStartMinute);
    }
    await _syncLiveStateFromNative();
    await refreshTodayStats();
  }

  Future<void> clearAllData() async {
    await _db.clearAllHistory();
    await _native.clearNativeTrackingState();
    todayLiveAppDurationMs = 0;
    todayLiveTotalDurationMs = 0;
    todayLiveVideoCount = 0;
    await refreshTodayStats();
  }

  Future<void> setStickerLanguage(String lang) async {
    stickerLanguage = (lang == 'bn') ? 'bn' : 'en';
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString('sticker_language', stickerLanguage);
    await _native.setStickerLanguage(stickerLanguage);
    notifyListeners();
  }

  Future<void> setThemeMode(ThemeMode mode) async {
    themeMode = mode;
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool('is_dark_theme', mode == ThemeMode.dark);
    notifyListeners();
  }

  Future<void> setBangla(bool bangla) async {
    isBangla = bangla;
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool('is_bangla', bangla);
    notifyListeners();
  }

  @override
  void dispose() {
    _eventSubscription?.cancel();
    super.dispose();
  }
}

