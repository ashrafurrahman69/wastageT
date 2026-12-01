import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';
import '../../../core/theme/app_theme.dart';

class QuickChartsSection extends StatelessWidget {
  final List<int> hourlyDistribution;
  final int totalUsageMs;
  final int totalVideosCount;

  const QuickChartsSection({
    super.key,
    required this.hourlyDistribution,
    required this.totalUsageMs,
    required this.totalVideosCount,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    // Find peak hour
    int peakHour = 0;
    int maxMs = 0;
    for (int i = 0; i < hourlyDistribution.length; i++) {
      if (hourlyDistribution[i] > maxMs) {
        maxMs = hourlyDistribution[i];
        peakHour = i;
      }
    }

    final peakHourText = maxMs > 0
        ? "${peakHour % 12 == 0 ? 12 : peakHour % 12} ${peakHour >= 12 ? 'PM' : 'AM'} (${(maxMs / 60000).round()}m)"
        : "No usage yet";

    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              const Text(
                "Hourly Activity Today",
                style: TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.3,
                ),
              ),
              Text(
                "Peak: $peakHourText",
                style: const TextStyle(
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                  color: AppTheme.primaryBlue,
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),

          // Hourly Bar Chart Container
          Container(
            height: 160,
            padding: const EdgeInsets.fromLTRB(14, 20, 14, 10),
            decoration: BoxDecoration(
              color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
              borderRadius: BorderRadius.circular(20),
              border: Border.all(
                color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder,
              ),
            ),
            child: BarChart(
              BarChartData(
                alignment: BarChartAlignment.spaceAround,
                maxY: maxMs > 0 ? (maxMs / 60000).toDouble() * 1.2 : 60,
                barTouchData: BarTouchData(
                  touchTooltipData: BarTouchTooltipData(
                    getTooltipColor: (_) => isDark ? AppTheme.darkSurface : Colors.white,
                    getTooltipItem: (group, groupIndex, rod, rodIndex) {
                      final h = group.x.toInt();
                      final period = h >= 12 ? 'PM' : 'AM';
                      final displayH = h % 12 == 0 ? 12 : h % 12;
                      return BarTooltipItem(
                        "$displayH $period\n${rod.toY.round()} mins",
                        TextStyle(
                          color: isDark ? AppTheme.darkTextPrimary : AppTheme.lightTextPrimary,
                          fontWeight: FontWeight.w700,
                          fontSize: 11,
                        ),
                      );
                    },
                  ),
                ),
                titlesData: FlTitlesData(
                  show: true,
                  topTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                  rightTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                  leftTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
                  bottomTitles: AxisTitles(
                    sideTitles: SideTitles(
                      showTitles: true,
                      reservedSize: 22,
                      getTitlesWidget: (value, meta) {
                        final val = value.toInt();
                        if (val == 0) return _buildHourLabel("12A");
                        if (val == 6) return _buildHourLabel("6A");
                        if (val == 12) return _buildHourLabel("12P");
                        if (val == 18) return _buildHourLabel("6P");
                        if (val == 23) return _buildHourLabel("11P");
                        return const SizedBox.shrink();
                      },
                    ),
                  ),
                ),
                gridData: const FlGridData(show: false),
                borderData: FlBorderData(show: false),
                barGroups: List.generate(24, (i) {
                  final minutes = (hourlyDistribution[i] / 60000).toDouble();
                  final isPeak = i == peakHour && maxMs > 0;
                  return BarChartGroupData(
                    x: i,
                    barRods: [
                      BarChartRodData(
                        toY: minutes,
                        color: isPeak ? AppTheme.reelsPink : AppTheme.primaryBlue,
                        width: 7,
                        borderRadius: BorderRadius.circular(4),
                        backDrawRodData: BackgroundBarChartRodData(
                          show: true,
                          toY: maxMs > 0 ? (maxMs / 60000).toDouble() * 1.2 : 60,
                          color: isDark ? AppTheme.darkBackground.withAlpha(60) : Colors.black.withAlpha(8),
                        ),
                      ),
                    ],
                  );
                }),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildHourLabel(String text) {
    return Padding(
      padding: const EdgeInsets.only(top: 4),
      child: Text(
        text,
        style: const TextStyle(
          fontSize: 10,
          fontWeight: FontWeight.w600,
          color: AppTheme.darkTextMuted,
        ),
      ),
    );
  }
}

