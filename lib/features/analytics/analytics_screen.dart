import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';
import '../../core/database/database_helper.dart';
import '../../core/models/daily_aggregate.dart';
import '../../core/services/tracking_manager.dart';
import '../../core/theme/app_theme.dart';

class AnalyticsScreen extends StatefulWidget {
  final TrackingManager manager;

  const AnalyticsScreen({super.key, required this.manager});

  @override
  State<AnalyticsScreen> createState() => _AnalyticsScreenState();
}

class _AnalyticsScreenState extends State<AnalyticsScreen> with SingleTickerProviderStateMixin {
  late TabController _tabController;
  final DatabaseHelper _db = DatabaseHelper.instance;

  bool _isLoading = true;
  List<DailyAggregate> _weeklyTrend = [];
  List<DailyAggregate> _monthlyTrend = [];
  List<Map<String, dynamic>> _yearlyTrend = [];

  @override
  void initState() {
    super.initState();
    _tabController = TabController(length: 4, vsync: this);
    _loadAnalyticsData();
  }

  Future<void> _loadAnalyticsData() async {
    setState(() => _isLoading = true);
    final now = DateTime.now();

    final weekly = await _db.getWeeklyTrend();
    final monthly = await _db.getMonthlyTrend(now.year, now.month);
    final yearly = await _db.getYearlyTrend(now.year);

    if (mounted) {
      setState(() {
        _weeklyTrend = weekly;
        _monthlyTrend = monthly;
        _yearlyTrend = yearly;
        _isLoading = false;
      });
    }
  }

  @override
  void dispose() {
    _tabController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return Scaffold(
      appBar: AppBar(
        title: const Text("Usage Analytics & Insights"),
        bottom: TabBar(
          controller: _tabController,
          indicatorColor: AppTheme.primaryBlue,
          indicatorWeight: 3,
          labelColor: AppTheme.primaryBlue,
          unselectedLabelColor: isDark ? AppTheme.darkTextMuted : AppTheme.lightTextMuted,
          labelStyle: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13),
          tabs: const [
            Tab(text: "Daily"),
            Tab(text: "Weekly"),
            Tab(text: "Monthly"),
            Tab(text: "Yearly"),
          ],
        ),
      ),
      body: _isLoading
          ? const Center(child: CircularProgressIndicator())
          : TabBarView(
              controller: _tabController,
              children: [
                _buildDailyTab(isDark),
                _buildWeeklyTab(isDark),
                _buildMonthlyTab(isDark),
                _buildYearlyTab(isDark),
              ],
            ),
    );
  }

  // 1. Daily Tab
  Widget _buildDailyTab(bool isDark) {
    final breakdown = widget.manager.todayAppBreakdown;
    final totalDurMs = widget.manager.storedTodayUsageMs;
    final totalVideos = widget.manager.storedTodayVideosCount;

    int totalSessions = 0;
    for (var row in breakdown) {
      totalSessions += (row['session_count'] as int? ?? 0);
    }
    final avgSessionMs = totalSessions > 0 ? (totalDurMs ~/ totalSessions) : 0;

    return SingleChildScrollView(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _buildSummaryGrid([
            _buildStatCard("Total Screen Time", _formatDuration(totalDurMs), Icons.timer, AppTheme.primaryBlue, isDark),
            _buildStatCard("Reels & Shorts", "$totalVideos videos", Icons.movie_creation_outlined, AppTheme.reelsPink, isDark),
            _buildStatCard("Total Sessions", "$totalSessions", Icons.play_arrow_rounded, AppTheme.emeraldGreen, isDark),
            _buildStatCard("Avg Session", _formatDuration(avgSessionMs), Icons.timelapse, AppTheme.amberWarning, isDark),
          ]),
          const SizedBox(height: 20),

          const Text("Hourly Distribution", style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          const SizedBox(height: 12),
          _buildHourlyChart(widget.manager.hourlyDistribution, isDark),

          const SizedBox(height: 20),
          const Text("App Breakdown", style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          const SizedBox(height: 12),
          _buildAppListBreakdown(breakdown, isDark),
        ],
      ),
    );
  }

  // 2. Weekly Tab
  Widget _buildWeeklyTab(bool isDark) {
    int totalWeeklyMs = 0;
    int totalWeeklyVideos = 0;
    for (var a in _weeklyTrend) {
      totalWeeklyMs += a.totalDurationMs;
      totalWeeklyVideos += a.totalVideosCount;
    }
    final avgDailyMs = (totalWeeklyMs / 7).round();

    return SingleChildScrollView(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _buildSummaryGrid([
            _buildStatCard("7-Day Total", _formatDuration(totalWeeklyMs), Icons.date_range, AppTheme.primaryBlue, isDark),
            _buildStatCard("Daily Average", _formatDuration(avgDailyMs), Icons.speed, AppTheme.emeraldGreen, isDark),
            _buildStatCard("Total Short Videos", "$totalWeeklyVideos", Icons.movie_outlined, AppTheme.reelsPink, isDark),
            _buildStatCard("Days Tracked", "${_weeklyTrend.where((d) => d.totalDurationMs > 0).length} of 7", Icons.check_circle_outline, AppTheme.amberWarning, isDark),
          ]),
          const SizedBox(height: 20),

          const Text("Last 7 Days Usage Trend", style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          const SizedBox(height: 12),
          _buildTrendBarChart(_weeklyTrend, isDark),

          const SizedBox(height: 20),
          const Text("Daily Breakdown", style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          const SizedBox(height: 12),
          ..._weeklyTrend.reversed.map((agg) => _buildDayTile(agg, isDark)),
        ],
      ),
    );
  }

  // 3. Monthly Tab
  Widget _buildMonthlyTab(bool isDark) {
    int totalMonthMs = 0;
    int totalMonthVideos = 0;
    int highestDayMs = 0;
    String highestDayKey = '';

    for (var a in _monthlyTrend) {
      totalMonthMs += a.totalDurationMs;
      totalMonthVideos += a.totalVideosCount;
      if (a.totalDurationMs > highestDayMs) {
        highestDayMs = a.totalDurationMs;
        highestDayKey = a.localDateKey;
      }
    }
    final avgDailyMs = _monthlyTrend.isNotEmpty ? (totalMonthMs / _monthlyTrend.length).round() : 0;

    return SingleChildScrollView(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _buildSummaryGrid([
            _buildStatCard("Monthly Total", _formatDuration(totalMonthMs), Icons.calendar_month, AppTheme.primaryBlue, isDark),
            _buildStatCard("Daily Average", _formatDuration(avgDailyMs), Icons.show_chart, AppTheme.emeraldGreen, isDark),
            _buildStatCard("Peak Usage Day", highestDayKey.isNotEmpty ? "${highestDayKey.substring(5)} (${_formatDuration(highestDayMs)})" : "None", Icons.trending_up, AppTheme.roseDanger, isDark),
            _buildStatCard("Monthly Short Videos", "$totalMonthVideos", Icons.movie_filter_outlined, AppTheme.reelsPink, isDark),
          ]),
          const SizedBox(height: 20),

          const Text("Monthly Daily Usage (Line Chart)", style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          const SizedBox(height: 12),
          _buildMonthLineChart(_monthlyTrend, isDark),
        ],
      ),
    );
  }

  // 4. Yearly Tab
  Widget _buildYearlyTab(bool isDark) {
    int totalYearMs = 0;
    int totalYearVideos = 0;
    for (var m in _yearlyTrend) {
      totalYearMs += (m['duration_ms'] as int? ?? 0);
      totalYearVideos += (m['video_count'] as int? ?? 0);
    }
    final avgMonthMs = (totalYearMs / 12).round();

    return SingleChildScrollView(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _buildSummaryGrid([
            _buildStatCard("Yearly Total", _formatDuration(totalYearMs), Icons.auto_graph, AppTheme.primaryBlue, isDark),
            _buildStatCard("Monthly Average", _formatDuration(avgMonthMs), Icons.bar_chart, AppTheme.emeraldGreen, isDark),
            _buildStatCard("Total Reels & Shorts", "$totalYearVideos", Icons.movie_creation_outlined, AppTheme.reelsPink, isDark),
            _buildStatCard("Current Year", "${DateTime.now().year}", Icons.calendar_today, AppTheme.amberWarning, isDark),
          ]),
          const SizedBox(height: 20),

          const Text("12 Months Trend", style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          const SizedBox(height: 12),
          _buildYearlyBarChart(_yearlyTrend, isDark),
        ],
      ),
    );
  }

  Widget _buildSummaryGrid(List<Widget> children) {
    return GridView.count(
      crossAxisCount: 2,
      crossAxisSpacing: 12,
      mainAxisSpacing: 12,
      shrinkWrap: true,
      physics: const NeverScrollableScrollPhysics(),
      childAspectRatio: 1.5,
      children: children,
    );
  }

  Widget _buildStatCard(String title, String value, IconData icon, Color color, bool isDark) {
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
            style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
          ),
        ],
      ),
    );
  }

  Widget _buildHourlyChart(List<int> distribution, bool isDark) {
    return Container(
      height: 150,
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
      ),
      child: BarChart(
        BarChartData(
          alignment: BarChartAlignment.spaceAround,
          titlesData: const FlTitlesData(show: false),
          gridData: const FlGridData(show: false),
          borderData: FlBorderData(show: false),
          barGroups: List.generate(24, (i) {
            return BarChartGroupData(
              x: i,
              barRods: [
                BarChartRodData(
                  toY: (distribution[i] / 60000).toDouble(),
                  color: AppTheme.primaryBlue,
                  width: 6,
                  borderRadius: BorderRadius.circular(3),
                ),
              ],
            );
          }),
        ),
      ),
    );
  }

  Widget _buildTrendBarChart(List<DailyAggregate> list, bool isDark) {
    return Container(
      height: 180,
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 12),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
      ),
      child: BarChart(
        BarChartData(
          alignment: BarChartAlignment.spaceAround,
          titlesData: FlTitlesData(
            leftTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
            rightTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
            topTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
            bottomTitles: AxisTitles(
              sideTitles: SideTitles(
                showTitles: true,
                getTitlesWidget: (val, _) {
                  final idx = val.toInt();
                  if (idx >= 0 && idx < list.length) {
                    final dateKey = list[idx].localDateKey;
                    return Padding(
                      padding: const EdgeInsets.only(top: 4.0),
                      child: Text(
                        dateKey.length >= 5 ? dateKey.substring(5) : dateKey,
                        style: const TextStyle(fontSize: 10, fontWeight: FontWeight.w600, color: AppTheme.darkTextMuted),
                      ),
                    );
                  }
                  return const SizedBox.shrink();
                },
              ),
            ),
          ),
          gridData: const FlGridData(show: false),
          borderData: FlBorderData(show: false),
          barGroups: List.generate(list.length, (i) {
            final mins = (list[i].totalDurationMs / 60000).toDouble();
            return BarChartGroupData(
              x: i,
              barRods: [
                BarChartRodData(
                  toY: mins,
                  color: AppTheme.primaryPurple,
                  width: 16,
                  borderRadius: BorderRadius.circular(6),
                ),
              ],
            );
          }),
        ),
      ),
    );
  }

  Widget _buildMonthLineChart(List<DailyAggregate> list, bool isDark) {
    return Container(
      height: 180,
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 12),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
      ),
      child: LineChart(
        LineChartData(
          gridData: const FlGridData(show: false),
          titlesData: const FlTitlesData(show: false),
          borderData: FlBorderData(show: false),
          lineBarsData: [
            LineChartBarData(
              spots: List.generate(list.length, (i) {
                return FlSpot(i.toDouble(), (list[i].totalDurationMs / 60000).toDouble());
              }),
              isCurved: true,
              color: AppTheme.emeraldGreen,
              barWidth: 3,
              isStrokeCapRound: true,
              dotData: const FlDotData(show: false),
              belowBarData: BarAreaData(
                show: true,
                color: AppTheme.emeraldGreen.withAlpha(35),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildYearlyBarChart(List<Map<String, dynamic>> list, bool isDark) {
    const monthNames = ["J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D"];

    return Container(
      height: 180,
      padding: const EdgeInsets.fromLTRB(16, 20, 16, 12),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
      ),
      child: BarChart(
        BarChartData(
          alignment: BarChartAlignment.spaceAround,
          titlesData: FlTitlesData(
            leftTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
            rightTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
            topTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
            bottomTitles: AxisTitles(
              sideTitles: SideTitles(
                showTitles: true,
                getTitlesWidget: (val, _) {
                  final idx = val.toInt();
                  if (idx >= 0 && idx < 12) {
                    return Padding(
                      padding: const EdgeInsets.only(top: 4.0),
                      child: Text(
                        monthNames[idx],
                        style: const TextStyle(fontSize: 10, fontWeight: FontWeight.w600, color: AppTheme.darkTextMuted),
                      ),
                    );
                  }
                  return const SizedBox.shrink();
                },
              ),
            ),
          ),
          gridData: const FlGridData(show: false),
          borderData: FlBorderData(show: false),
          barGroups: List.generate(list.length, (i) {
            final hours = ((list[i]['duration_ms'] as int? ?? 0) / 3600000).toDouble();
            return BarChartGroupData(
              x: i,
              barRods: [
                BarChartRodData(
                  toY: hours,
                  color: AppTheme.primaryBlue,
                  width: 12,
                  borderRadius: BorderRadius.circular(4),
                ),
              ],
            );
          }),
        ),
      ),
    );
  }

  Widget _buildAppListBreakdown(List<Map<String, dynamic>> breakdown, bool isDark) {
    if (breakdown.isEmpty) {
      return const Text("No app usage recorded today.", style: TextStyle(color: AppTheme.darkTextMuted));
    }
    return Column(
      children: breakdown.map((item) {
        final name = item['app_name'] as String;
        final dur = item['duration_ms'] as int;
        final vCount = item['video_count'] as int;

        return Container(
          margin: const EdgeInsets.only(bottom: 8),
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
          decoration: BoxDecoration(
            color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
            borderRadius: BorderRadius.circular(12),
          ),
          child: Row(
            children: [
              Expanded(child: Text(name, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13))),
              if (vCount > 0) ...[
                Text("$vCount Reels", style: const TextStyle(fontSize: 11, color: AppTheme.reelsPink, fontWeight: FontWeight.w700)),
                const SizedBox(width: 10),
              ],
              Text(_formatDuration(dur), style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
            ],
          ),
        );
      }).toList(),
    );
  }

  Widget _buildDayTile(DailyAggregate agg, bool isDark) {
    return Container(
      margin: const EdgeInsets.only(bottom: 8),
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
      ),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(agg.localDateKey, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13)),
          Row(
            children: [
              if (agg.totalVideosCount > 0) ...[
                Text("${agg.totalVideosCount} videos", style: const TextStyle(fontSize: 11, color: AppTheme.reelsPink, fontWeight: FontWeight.w600)),
                const SizedBox(width: 12),
              ],
              Text(_formatDuration(agg.totalDurationMs), style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
            ],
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
