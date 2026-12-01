import 'package:flutter/material.dart';
import '../../../core/localization/app_strings.dart';
import '../../../core/theme/app_theme.dart';

class HeroUsageCard extends StatelessWidget {
  final int totalUsageMs;
  final int goalMinutes;
  final int yesterdayUsageMs;
  final int totalVideosCount;

  const HeroUsageCard({
    super.key,
    required this.totalUsageMs,
    required this.goalMinutes,
    required this.yesterdayUsageMs,
    required this.totalVideosCount,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    final goalMs = goalMinutes * 60 * 1000;
    final progress = goalMs > 0 ? (totalUsageMs / goalMs).clamp(0.0, 1.0) : 0.0;
    final percentUsed = (progress * 100).toInt();

    final remainingMs = (goalMs - totalUsageMs).clamp(0, goalMs);
    final isExceeded = totalUsageMs > goalMs;

    final diffMs = totalUsageMs - yesterdayUsageMs;
    final isMoreThanYesterday = diffMs > 0;
    final diffMinutes = (diffMs.abs() / 60000).round();

    final colorAccent = isExceeded
        ? AppTheme.roseDanger
        : (progress > 0.85 ? AppTheme.amberWarning : AppTheme.primaryBlue);

    return Container(
      margin: const EdgeInsets.symmetric(horizontal: 20, vertical: 8),
      padding: const EdgeInsets.all(22),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(24),
        border: Border.all(
          color: colorAccent.withAlpha(50),
          width: 1.2,
        ),
        boxShadow: [
          BoxShadow(
            color: colorAccent.withAlpha(20),
            blurRadius: 20,
            offset: const Offset(0, 8),
          ),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text(
                AppStrings.todaySocialTime,
                style: const TextStyle(
                  fontSize: 12,
                  fontWeight: FontWeight.w700,
                  letterSpacing: 0.8,
                  color: AppTheme.darkTextMuted,
                ),
              ),
              // Short videos badge
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                decoration: BoxDecoration(
                  color: AppTheme.reelsPink.withAlpha(30),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(Icons.movie_creation_outlined, size: 12, color: AppTheme.reelsPink),
                    const SizedBox(width: 4),
                    Text(
                      "$totalVideosCount Reels/Shorts",
                      style: const TextStyle(
                        fontSize: 11,
                        fontWeight: FontWeight.w700,
                        color: AppTheme.reelsPink,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),

          Row(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              // Circular progress ring
              Stack(
                alignment: Alignment.center,
                children: [
                  SizedBox(
                    width: 76,
                    height: 76,
                    child: CircularProgressIndicator(
                      value: progress,
                      strokeWidth: 8,
                      backgroundColor: isDark ? AppTheme.darkBorder : AppTheme.lightBorder,
                      valueColor: AlwaysStoppedAnimation<Color>(colorAccent),
                      strokeCap: StrokeCap.round,
                    ),
                  ),
                  Text(
                    "$percentUsed%",
                    style: TextStyle(
                      fontSize: 16,
                      fontWeight: FontWeight.w800,
                      color: colorAccent,
                    ),
                  ),
                ],
              ),
              const SizedBox(width: 20),

              // Time and Goal details
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      _formatDuration(totalUsageMs),
                      style: const TextStyle(
                        fontSize: 32,
                        fontWeight: FontWeight.w800,
                        letterSpacing: -1,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      "Daily Goal: ${_formatMinutesToHours(goalMinutes)}",
                      style: TextStyle(
                        fontSize: 13,
                        color: isDark ? AppTheme.darkTextSecondary : AppTheme.lightTextSecondary,
                        fontWeight: FontWeight.w500,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      isExceeded
                          ? "Goal exceeded by ${_formatDuration(totalUsageMs - goalMs)}"
                          : "${_formatDuration(remainingMs)} remaining",
                      style: TextStyle(
                        fontSize: 12,
                        color: isExceeded ? AppTheme.roseDanger : AppTheme.emeraldGreen,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),

          const SizedBox(height: 16),
          // Comparison vs Yesterday
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
            decoration: BoxDecoration(
              color: isDark ? AppTheme.darkBackground.withAlpha(120) : Colors.white,
              borderRadius: BorderRadius.circular(12),
            ),
            child: Row(
              children: [
                Icon(
                  isMoreThanYesterday ? Icons.trending_up_rounded : Icons.trending_down_rounded,
                  size: 16,
                  color: isMoreThanYesterday ? AppTheme.roseDanger : AppTheme.emeraldGreen,
                ),
                const SizedBox(width: 6),
                Expanded(
                  child: Text(
                    isMoreThanYesterday
                        ? "+$diffMinutes mins compared with yesterday"
                        : "-$diffMinutes mins compared with yesterday",
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w500,
                      color: isDark ? AppTheme.darkTextSecondary : AppTheme.lightTextSecondary,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  String _formatDuration(int durationMs) {
    final totalSecs = durationMs ~/ 1000;
    final hours = totalSecs ~/ 3600;
    final minutes = (totalSecs % 3600) ~/ 60;
    final seconds = totalSecs % 60;

    if (hours > 0) {
      return "${hours}h ${minutes}m";
    } else if (minutes > 0) {
      return "${minutes}m ${seconds}s";
    } else {
      return "${seconds}s";
    }
  }

  String _formatMinutesToHours(int totalMinutes) {
    final hours = totalMinutes ~/ 60;
    final mins = totalMinutes % 60;
    if (hours > 0 && mins > 0) {
      return "${hours}h ${mins}m";
    } else if (hours > 0) {
      return "${hours}h 00m";
    } else {
      return "${mins}m";
    }
  }
}

