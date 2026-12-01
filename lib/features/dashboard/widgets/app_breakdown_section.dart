import 'package:flutter/material.dart';
import '../../../core/localization/app_strings.dart';
import '../../../core/models/tracked_app.dart';
import '../../../core/theme/app_theme.dart';

class AppBreakdownSection extends StatelessWidget {
  final List<Map<String, dynamic>> appBreakdown;
  final List<TrackedApp> installedApps;
  final Function(String packageName, String appName) onOpenAppDetails;

  const AppBreakdownSection({
    super.key,
    required this.appBreakdown,
    required this.installedApps,
    required this.onOpenAppDetails,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text(
                AppStrings.appBreakdown,
                style: const TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.3,
                ),
              ),
              Text(
                "${appBreakdown.length} active apps",
                style: TextStyle(
                  fontSize: 12,
                  fontWeight: FontWeight.w500,
                  color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted,
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),

          if (appBreakdown.isEmpty) ...[
            Container(
              padding: const EdgeInsets.symmetric(vertical: 28, horizontal: 16),
              alignment: Alignment.center,
              decoration: BoxDecoration(
                color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
                borderRadius: BorderRadius.circular(18),
                border: Border.all(
                  color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder,
                ),
              ),
              child: Column(
                children: [
                  Icon(
                    Icons.history_toggle_off_rounded,
                    size: 36,
                    color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted,
                  ),
                  const SizedBox(height: 10),
                  Text(
                    "No app usage recorded yet today",
                    style: TextStyle(
                      fontSize: 13,
                      fontWeight: FontWeight.w600,
                      color: isDark ? AppTheme.darkTextSecondary : AppTheme.lightTextSecondary,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    "Open any selected social media app to start tracking.",
                    style: TextStyle(
                      fontSize: 11,
                      color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted,
                    ),
                  ),
                ],
              ),
            ),
          ] else ...[
            ListView.separated(
              shrinkWrap: true,
              physics: const NeverScrollableScrollPhysics(),
              itemCount: appBreakdown.length,
              separatorBuilder: (_, index) => const SizedBox(height: 10),
              itemBuilder: (context, index) {
                final item = appBreakdown[index];
                final pkg = item['package_name'] as String;
                final appName = item['app_name'] as String;
                final durationMs = item['duration_ms'] as int;
                final percentage = item['percentage'] as double;
                final videoCount = item['video_count'] as int;

                final appMeta = installedApps.firstWhere(
                  (a) => a.packageName == pkg,
                  orElse: () => TrackedApp(
                    packageName: pkg,
                    appName: appName,
                    isSocialCandidate: true,
                    reelsSupported: false,
                    isExperimental: false,
                  ),
                );

                return InkWell(
                  onTap: () => onOpenAppDetails(pkg, appName),
                  borderRadius: BorderRadius.circular(18),
                  child: Container(
                    padding: const EdgeInsets.all(14),
                    decoration: BoxDecoration(
                      color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
                      borderRadius: BorderRadius.circular(18),
                      border: Border.all(
                        color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder,
                      ),
                    ),
                    child: Column(
                      children: [
                        Row(
                          children: [
                            // App Icon
                            ClipRRect(
                              borderRadius: BorderRadius.circular(12),
                              child: appMeta.iconBytes != null
                                  ? Image.memory(
                                      appMeta.iconBytes!,
                                      width: 40,
                                      height: 40,
                                      fit: BoxFit.cover,
                                    )
                                  : Container(
                                      width: 40,
                                      height: 40,
                                      color: AppTheme.primaryBlue.withAlpha(30),
                                      child: Center(
                                        child: Text(
                                          appName.isNotEmpty ? appName[0].toUpperCase() : '?',
                                          style: const TextStyle(
                                            fontWeight: FontWeight.w700,
                                            color: AppTheme.primaryBlue,
                                          ),
                                        ),
                                      ),
                                    ),
                            ),
                            const SizedBox(width: 12),

                            // App Name & percentage
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      Flexible(
                                        child: Text(
                                          appName,
                                          style: const TextStyle(
                                            fontWeight: FontWeight.w700,
                                            fontSize: 14,
                                          ),
                                        ),
                                      ),
                                      if (videoCount > 0) ...[
                                        const SizedBox(width: 6),
                                        Container(
                                          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                                          decoration: BoxDecoration(
                                            color: AppTheme.reelsPink.withAlpha(30),
                                            borderRadius: BorderRadius.circular(6),
                                          ),
                                          child: Text(
                                            "$videoCount Reels",
                                            style: const TextStyle(
                                              fontSize: 10,
                                              fontWeight: FontWeight.w700,
                                              color: AppTheme.reelsPink,
                                            ),
                                          ),
                                        ),
                                      ],
                                    ],
                                  ),
                                  const SizedBox(height: 2),
                                  Text(
                                    "${(percentage * 100).toStringAsFixed(1)}% of social time",
                                    style: TextStyle(
                                      fontSize: 11,
                                      color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted,
                                    ),
                                  ),
                                ],
                              ),
                            ),

                            // Duration & Arrow
                            Column(
                              crossAxisAlignment: CrossAxisAlignment.end,
                              children: [
                                Text(
                                  _formatDuration(durationMs),
                                  style: const TextStyle(
                                    fontWeight: FontWeight.w700,
                                    fontSize: 14,
                                  ),
                                ),
                                const SizedBox(height: 2),
                                Icon(
                                  Icons.chevron_right_rounded,
                                  size: 16,
                                  color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted,
                                ),
                              ],
                            ),
                          ],
                        ),
                        const SizedBox(height: 10),

                        // Progress Bar
                        ClipRRect(
                          borderRadius: BorderRadius.circular(4),
                          child: LinearProgressIndicator(
                            value: percentage,
                            minHeight: 5,
                            backgroundColor: isDark ? AppTheme.darkBackground : AppTheme.lightBorder,
                            valueColor: AlwaysStoppedAnimation<Color>(
                              _getColorForApp(index),
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                );
              },
            ),
          ],
        ],
      ),
    );
  }

  Color _getColorForApp(int index) {
    const colors = [
      AppTheme.primaryBlue,
      AppTheme.primaryPurple,
      AppTheme.reelsPink,
      AppTheme.emeraldGreen,
      AppTheme.amberWarning,
    ];
    return colors[index % colors.length];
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
}
