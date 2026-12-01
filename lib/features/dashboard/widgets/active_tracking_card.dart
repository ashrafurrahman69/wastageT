import 'package:flutter/material.dart';
import '../../../core/localization/app_strings.dart';
import '../../../core/theme/app_theme.dart';

class ActiveTrackingCard extends StatelessWidget {
  final String? activePackage;
  final String activeAppName;
  final int sessionDurationMs;
  final int todayAppDurationMs;
  final int todayVideoCount;
  final bool isFeedActive;
  final String? feedType;

  const ActiveTrackingCard({
    super.key,
    required this.activePackage,
    required this.activeAppName,
    required this.sessionDurationMs,
    required this.todayAppDurationMs,
    required this.todayVideoCount,
    required this.isFeedActive,
    required this.feedType,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final isActive = activePackage != null;

    if (!isActive) {
      return Container(
        margin: const EdgeInsets.symmetric(horizontal: 20, vertical: 8),
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
        decoration: BoxDecoration(
          color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(
            color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder,
          ),
        ),
        child: Row(
          children: [
            Container(
              padding: const EdgeInsets.all(8),
              decoration: BoxDecoration(
                color: isDark ? AppTheme.darkBackground : Colors.white,
                shape: BoxShape.circle,
              ),
              child: const Icon(
                Icons.pause_circle_outline_rounded,
                size: 20,
                color: AppTheme.darkTextMuted,
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Text(
                AppStrings.noActiveApp,
                style: TextStyle(
                  fontSize: 12,
                  color: isDark ? AppTheme.darkTextSecondary : AppTheme.lightTextSecondary,
                  fontWeight: FontWeight.w500,
                ),
              ),
            ),
          ],
        ),
      );
    }

    return Container(
      margin: const EdgeInsets.symmetric(horizontal: 20, vertical: 8),
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(
          color: isFeedActive
              ? AppTheme.reelsPink.withAlpha(100)
              : AppTheme.emeraldGreen.withAlpha(100),
          width: 1.2,
        ),
        boxShadow: [
          BoxShadow(
            color: (isFeedActive ? AppTheme.reelsPink : AppTheme.emeraldGreen).withAlpha(15),
            blurRadius: 16,
            offset: const Offset(0, 6),
          ),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                width: 10,
                height: 10,
                decoration: BoxDecoration(
                  color: isFeedActive ? AppTheme.reelsPink : AppTheme.emeraldGreen,
                  shape: BoxShape.circle,
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  "Currently Active: $activeAppName",
                  style: const TextStyle(
                    fontWeight: FontWeight.w700,
                    fontSize: 15,
                  ),
                ),
              ),
              // Status Pill
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                decoration: BoxDecoration(
                  color: (isFeedActive ? AppTheme.reelsPink : AppTheme.emeraldGreen).withAlpha(30),
                  borderRadius: BorderRadius.circular(8),
                ),
                child: Text(
                  isFeedActive ? "Reels Active" : "App Active",
                  style: TextStyle(
                    fontSize: 10,
                    fontWeight: FontWeight.w700,
                    color: isFeedActive ? AppTheme.reelsPink : AppTheme.emeraldGreen,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),

          // Session & Today Details
          Row(
            children: [
              Expanded(
                child: _buildMetricTile(
                  label: "Session",
                  value: _formatSessionClock(sessionDurationMs),
                  color: AppTheme.primaryBlue,
                  isDark: isDark,
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _buildMetricTile(
                  label: "Today's Usage",
                  value: _formatDuration(todayAppDurationMs),
                  color: isDark ? AppTheme.darkTextPrimary : AppTheme.lightTextPrimary,
                  isDark: isDark,
                ),
              ),
              if (isFeedActive) ...[
                const SizedBox(width: 10),
                Expanded(
                  child: _buildMetricTile(
                    label: feedType ?? "Shorts",
                    value: "$todayVideoCount videos",
                    color: AppTheme.reelsPink,
                    isDark: isDark,
                  ),
                ),
              ],
            ],
          ),
        ],
      ),
    );
  }

  Widget _buildMetricTile({
    required String label,
    required String value,
    required Color color,
    required bool isDark,
  }) {
    return Container(
      padding: const EdgeInsets.all(10),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkBackground.withAlpha(160) : Colors.white,
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            label,
            style: const TextStyle(
              fontSize: 10,
              fontWeight: FontWeight.w600,
              color: AppTheme.darkTextMuted,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            value,
            style: TextStyle(
              fontSize: 13,
              fontWeight: FontWeight.w700,
              color: color,
            ),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
          ),
        ],
      ),
    );
  }

  String _formatSessionClock(int durationMs) {
    final totalSecs = durationMs ~/ 1000;
    final hours = totalSecs ~/ 3600;
    final minutes = (totalSecs % 3600) ~/ 60;
    final seconds = totalSecs % 60;

    final h = hours.toString().padLeft(2, '0');
    final m = minutes.toString().padLeft(2, '0');
    final s = seconds.toString().padLeft(2, '0');

    return hours > 0 ? "$h:$m:$s" : "$m:$s";
  }

  String _formatDuration(int durationMs) {
    final totalSecs = durationMs ~/ 1000;
    final hours = totalSecs ~/ 3600;
    final minutes = (totalSecs % 3600) ~/ 60;

    if (hours > 0) {
      return "${hours}h ${minutes}m";
    } else {
      return "${minutes}m";
    }
  }
}

