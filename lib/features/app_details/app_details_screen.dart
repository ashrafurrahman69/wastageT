import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';
import '../../core/database/database_helper.dart';
import '../../core/services/tracking_manager.dart';
import '../../core/theme/app_theme.dart';

class AppDetailsScreen extends StatefulWidget {
  final String packageName;
  final String appName;
  final TrackingManager manager;

  const AppDetailsScreen({
    super.key,
    required this.packageName,
    required this.appName,
    required this.manager,
  });

  @override
  State<AppDetailsScreen> createState() => _AppDetailsScreenState();
}

class _AppDetailsScreenState extends State<AppDetailsScreen> {
  final DatabaseHelper _db = DatabaseHelper.instance;
  bool _isLoading = true;
  Map<String, dynamic> _stats = {};
  bool _isCurrentlyTracked = true;

  @override
  void initState() {
    super.initState();
    final app = widget.manager.installedApps.firstWhere(
      (a) => a.packageName == widget.packageName,
      orElse: () => widget.manager.installedApps.first,
    );
    _isCurrentlyTracked = app.isSelected;
    _loadStats();
  }

  Future<void> _loadStats() async {
    setState(() => _isLoading = true);
    final stats = await _db.getAppDetailedStats(widget.packageName);
    if (mounted) {
      setState(() {
        _stats = stats;
        _isLoading = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    final todayMs = (_stats['today_duration_ms'] as int? ?? 0);
    final weekMs = (_stats['week_duration_ms'] as int? ?? 0);
    final monthMs = (_stats['month_duration_ms'] as int? ?? 0);
    final yearMs = (_stats['year_duration_ms'] as int? ?? 0);
    final avgDailyMs = (_stats['average_daily_ms'] as int? ?? 0);
    final sessionCnt = (_stats['week_session_count'] as int? ?? 0);
    final longestMs = (_stats['longest_session_ms'] as int? ?? 0);
    final totalVideos = (_stats['total_video_count'] as int? ?? 0);
    final dailyHistory = (_stats['daily_history_7d'] as List<int>? ?? []);

    return Scaffold(
      appBar: AppBar(
        title: Text(widget.appName),
        actions: [
          IconButton(
            icon: const Icon(Icons.delete_outline_rounded),
            tooltip: "Delete App History",
            onPressed: () async {
              final confirm = await showDialog<bool>(
                context: context,
                builder: (ctx) => AlertDialog(
                  title: Text("Delete ${widget.appName} History?"),
                  content: const Text("This will permanently delete all tracked sessions and reels counts for this application."),
                  actions: [
                    TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text("Cancel")),
                    TextButton(
                      onPressed: () => Navigator.pop(ctx, true),
                      style: TextButton.styleFrom(foregroundColor: AppTheme.roseDanger),
                      child: const Text("Delete"),
                    ),
                  ],
                ),
              );
              if (confirm == true) {
                await _db.clearAppHistory(widget.packageName);
                await widget.manager.refreshTodayStats();
                _loadStats();
              }
            },
          ),
        ],
      ),
      body: _isLoading
          ? const Center(child: CircularProgressIndicator())
          : SingleChildScrollView(
              padding: const EdgeInsets.all(20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  // App Header Card
                  Container(
                    padding: const EdgeInsets.all(18),
                    decoration: BoxDecoration(
                      color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
                      borderRadius: BorderRadius.circular(20),
                      border: Border.all(color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
                    ),
                    child: Row(
                      children: [
                        Container(
                          width: 52,
                          height: 52,
                          decoration: BoxDecoration(
                            color: AppTheme.primaryBlue.withAlpha(30),
                            borderRadius: BorderRadius.circular(16),
                          ),
                          child: Center(
                            child: Text(
                              widget.appName.isNotEmpty ? widget.appName[0].toUpperCase() : '?',
                              style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 22, color: AppTheme.primaryBlue),
                            ),
                          ),
                        ),
                        const SizedBox(width: 16),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(widget.appName, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 18)),
                              const SizedBox(height: 2),
                              Text(
                                widget.packageName,
                                style: TextStyle(fontSize: 11, color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 16),

                  // Tracking Exclusion Toggle
                  SwitchListTile(
                    contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(16),
                      side: BorderSide(color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
                    ),
                    tileColor: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
                    title: const Text("Track this application", style: TextStyle(fontSize: 14, fontWeight: FontWeight.w600)),
                    subtitle: Text(
                      _isCurrentlyTracked ? "Active for time and floating overlay" : "Excluded from future tracking",
                      style: TextStyle(fontSize: 11, color: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted),
                    ),
                    value: _isCurrentlyTracked,
                    activeThumbColor: AppTheme.primaryBlue,
                    onChanged: (val) async {
                      setState(() => _isCurrentlyTracked = val);
                      await widget.manager.toggleAppSelection(widget.packageName, val);
                    },
                  ),
                  const SizedBox(height: 20),

                  // Key Metrics Grid
                  GridView.count(
                    crossAxisCount: 2,
                    crossAxisSpacing: 12,
                    mainAxisSpacing: 12,
                    shrinkWrap: true,
                    physics: const NeverScrollableScrollPhysics(),
                    childAspectRatio: 1.5,
                    children: [
                      _buildMetricTile("Today's Usage", _formatDuration(todayMs), Icons.today, AppTheme.primaryBlue, isDark),
                      _buildMetricTile("This Week", _formatDuration(weekMs), Icons.date_range, AppTheme.primaryPurple, isDark),
                      _buildMetricTile("This Month", _formatDuration(monthMs), Icons.calendar_month, AppTheme.emeraldGreen, isDark),
                      _buildMetricTile("This Year", _formatDuration(yearMs), Icons.auto_graph, AppTheme.amberWarning, isDark),
                      _buildMetricTile("Daily Average", _formatDuration(avgDailyMs), Icons.speed, AppTheme.primaryBlue, isDark),
                      _buildMetricTile("Reels Counted", "$totalVideos videos", Icons.movie_creation_outlined, AppTheme.reelsPink, isDark),
                      _buildMetricTile("Sessions (7d)", "$sessionCnt sessions", Icons.play_arrow_rounded, isDark ? AppTheme.darkTextPrimary : AppTheme.lightTextPrimary, isDark),
                      _buildMetricTile("Longest Session", _formatDuration(longestMs), Icons.timer, AppTheme.roseDanger, isDark),
                    ],
                  ),
                  const SizedBox(height: 24),

                  // 7-Day Usage Trend Chart
                  const Text("7-Day Usage Trend", style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
                  const SizedBox(height: 12),
                  Container(
                    height: 160,
                    padding: const EdgeInsets.all(16),
                    decoration: BoxDecoration(
                      color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
                      borderRadius: BorderRadius.circular(20),
                      border: Border.all(color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
                    ),
                    child: dailyHistory.isEmpty
                        ? const Center(child: Text("No 7-day data"))
                        : BarChart(
                            BarChartData(
                              alignment: BarChartAlignment.spaceAround,
                              titlesData: const FlTitlesData(show: false),
                              gridData: const FlGridData(show: false),
                              borderData: FlBorderData(show: false),
                              barGroups: List.generate(dailyHistory.length, (i) {
                                return BarChartGroupData(
                                  x: i,
                                  barRods: [
                                    BarChartRodData(
                                      toY: (dailyHistory[i] / 60000).toDouble(),
                                      color: AppTheme.primaryBlue,
                                      width: 14,
                                      borderRadius: BorderRadius.circular(6),
                                    ),
                                  ],
                                );
                              }),
                            ),
                          ),
                  ),
                ],
              ),
            ),
    );
  }

  Widget _buildMetricTile(String title, String value, IconData icon, Color color, bool isDark) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Row(
            children: [
              Icon(icon, size: 16, color: color),
              const SizedBox(width: 6),
              Expanded(
                child: Text(
                  title,
                  style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w600, color: AppTheme.darkTextMuted),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Text(
            value,
            style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w800),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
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
}
