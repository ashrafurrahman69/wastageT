import 'package:flutter/material.dart';
import '../../core/services/tracking_manager.dart';
import '../app_details/app_details_screen.dart';
import '../settings/settings_screen.dart';
import 'widgets/active_tracking_card.dart';
import 'widgets/app_breakdown_section.dart';
import 'widgets/dashboard_header.dart';
import 'widgets/hero_usage_card.dart';
import 'widgets/quick_charts_section.dart';

class DashboardScreen extends StatelessWidget {
  final TrackingManager manager;

  const DashboardScreen({
    super.key,
    required this.manager,
  });

  @override
  Widget build(BuildContext context) {
    // Current live usage includes stored today total + current active session duration
    final currentLiveUsage = manager.activePackage != null
        ? (manager.storedTodayUsageMs + manager.currentSessionDurationMs)
        : manager.storedTodayUsageMs;

    return Scaffold(
      body: SafeArea(
        child: RefreshIndicator(
          onRefresh: () async {
            await manager.refreshTodayStats();
            await manager.checkPermissions();
          },
          child: SingleChildScrollView(
            physics: const AlwaysScrollableScrollPhysics(),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                // Top Header
                DashboardHeader(
                  isTrackingActive: manager.isServiceActive,
                  onOpenSettings: () {
                    Navigator.push(
                      context,
                      MaterialPageRoute(
                        builder: (_) => SettingsScreen(manager: manager),
                      ),
                    );
                  },
                ),

                // Hero Usage Card
                HeroUsageCard(
                  totalUsageMs: currentLiveUsage,
                  goalMinutes: manager.goals.dailyTimeGoalMinutes,
                  yesterdayUsageMs: manager.storedYesterdayUsageMs,
                  totalVideosCount: manager.storedTodayVideosCount,
                ),

                // Active Live Tracking Card
                ActiveTrackingCard(
                  activePackage: manager.activePackage,
                  activeAppName: manager.activeAppName,
                  sessionDurationMs: manager.currentSessionDurationMs,
                  todayAppDurationMs: manager.todayLiveAppDurationMs,
                  todayVideoCount: manager.todayLiveVideoCount,
                  isFeedActive: manager.isFeedActive,
                  feedType: manager.currentFeedType,
                ),

                // Quick Hourly Chart
                QuickChartsSection(
                  hourlyDistribution: manager.hourlyDistribution,
                  totalUsageMs: currentLiveUsage,
                  totalVideosCount: manager.storedTodayVideosCount,
                ),

                // App Usage Breakdown List
                AppBreakdownSection(
                  appBreakdown: manager.todayAppBreakdown,
                  installedApps: manager.installedApps,
                  onOpenAppDetails: (packageName, appName) {
                    Navigator.push(
                      context,
                      MaterialPageRoute(
                        builder: (_) => AppDetailsScreen(
                          packageName: packageName,
                          appName: appName,
                          manager: manager,
                        ),
                      ),
                    );
                  },
                ),

                const SizedBox(height: 32),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

