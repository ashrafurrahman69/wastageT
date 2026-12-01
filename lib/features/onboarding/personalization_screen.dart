import 'package:flutter/material.dart';
import '../../core/localization/app_strings.dart';
import '../../core/models/wellbeing_goals.dart';
import '../../core/theme/app_theme.dart';

class PersonalizationScreen extends StatefulWidget {
  final WellbeingGoals initialGoals;
  final bool initialIsDark;
  final bool initialIsBangla;
  final Function(WellbeingGoals, bool, bool) onFinish;

  const PersonalizationScreen({
    super.key,
    required this.initialGoals,
    required this.initialIsDark,
    required this.initialIsBangla,
    required this.onFinish,
  });

  @override
  State<PersonalizationScreen> createState() => _PersonalizationScreenState();
}

class _PersonalizationScreenState extends State<PersonalizationScreen> {
  late double _dailyMinutes;
  late double _dailyVideos;
  late bool _showTotalTime;
  late bool _showVideoCount;
  late bool _isDark;
  late bool _isBangla;

  @override
  void initState() {
    super.initState();
    _dailyMinutes = widget.initialGoals.dailyTimeGoalMinutes.toDouble();
    _dailyVideos = widget.initialGoals.dailyVideoGoal.toDouble();
    _showTotalTime = widget.initialGoals.showTotalTimeOnOverlay;
    _showVideoCount = widget.initialGoals.showVideoCountOnOverlay;
    _isDark = widget.initialIsDark;
    _isBangla = widget.initialIsBangla;
  }

  @override
  Widget build(BuildContext context) {
    final isDarkTheme = Theme.of(context).brightness == Brightness.dark;

    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 20.0, vertical: 12.0),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            AppStrings.personalizationTitle,
            style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.5,
                ),
          ),
          const SizedBox(height: 6),
          Text(
            "Customize your daily wellbeing goals, floating timer, and theme.",
            style: TextStyle(
              fontSize: 13,
              color: isDarkTheme ? AppTheme.darkTextSecondary : AppTheme.lightTextSecondary,
            ),
          ),
          const SizedBox(height: 16),

          Expanded(
            child: ListView(
              children: [
                // 1. Time Goal Card
                _buildGoalCard(
                  title: AppStrings.dailyTimeGoal,
                  valueText: "${_dailyMinutes.toInt()} ${AppStrings.minutes} (${(_dailyMinutes / 60).toStringAsFixed(1)} hrs)",
                  sliderValue: _dailyMinutes,
                  min: 30,
                  max: 480,
                  divisions: 30,
                  icon: Icons.timer_outlined,
                  iconColor: AppTheme.primaryBlue,
                  onChanged: (val) {
                    setState(() {
                      _dailyMinutes = val;
                    });
                  },
                  isDark: isDarkTheme,
                ),
                const SizedBox(height: 12),

                // 2. Video Count Goal Card
                _buildGoalCard(
                  title: AppStrings.dailyVideoGoal,
                  valueText: "${_dailyVideos.toInt()} ${AppStrings.videos}",
                  sliderValue: _dailyVideos,
                  min: 20,
                  max: 500,
                  divisions: 24,
                  icon: Icons.movie_creation_outlined,
                  iconColor: AppTheme.reelsPink,
                  onChanged: (val) {
                    setState(() {
                      _dailyVideos = val;
                    });
                  },
                  isDark: isDarkTheme,
                ),
                const SizedBox(height: 16),

                // 3. Floating Overlay Preferences Card
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: isDarkTheme ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
                    borderRadius: BorderRadius.circular(18),
                    border: Border.all(
                      color: isDarkTheme ? AppTheme.darkBorder : AppTheme.lightBorder,
                    ),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text(
                        "Floating Bubble Preferences",
                        style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14),
                      ),
                      const SizedBox(height: 10),
                      SwitchListTile(
                        contentPadding: EdgeInsets.zero,
                        title: const Text("Show Total Daily Social Time", style: TextStyle(fontSize: 13)),
                        subtitle: const Text("Displays cumulative time across all apps", style: TextStyle(fontSize: 11)),
                        value: _showTotalTime,
                        activeThumbColor: AppTheme.primaryBlue,
                        onChanged: (val) {
                          setState(() {
                            _showTotalTime = val;
                          });
                        },
                      ),
                      SwitchListTile(
                        contentPadding: EdgeInsets.zero,
                        title: const Text("Show Reels / Shorts Counter", style: TextStyle(fontSize: 13)),
                        subtitle: const Text("Displays counted short-form videos", style: TextStyle(fontSize: 11)),
                        value: _showVideoCount,
                        activeThumbColor: AppTheme.reelsPink,
                        onChanged: (val) {
                          setState(() {
                            _showVideoCount = val;
                          });
                        },
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 16),

                // 4. Appearance & Language
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: isDarkTheme ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
                    borderRadius: BorderRadius.circular(18),
                    border: Border.all(
                      color: isDarkTheme ? AppTheme.darkBorder : AppTheme.lightBorder,
                    ),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text(
                        "Appearance & Language",
                        style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14),
                      ),
                      const SizedBox(height: 12),
                      Row(
                        children: [
                          Expanded(
                            child: OutlinedButton.icon(
                              onPressed: () {
                                setState(() {
                                  _isDark = !_isDark;
                                });
                              },
                              icon: Icon(_isDark ? Icons.dark_mode : Icons.light_mode, size: 18),
                              label: Text(_isDark ? "Dark Theme" : "Light Theme"),
                              style: OutlinedButton.styleFrom(
                                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                              ),
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),

          const SizedBox(height: 12),
          SizedBox(
            width: double.infinity,
            height: 52,
            child: ElevatedButton(
              onPressed: () {
                final newGoals = widget.initialGoals.copyWith(
                  dailyTimeGoalMinutes: _dailyMinutes.toInt(),
                  dailyVideoGoal: _dailyVideos.toInt(),
                  showTotalTimeOnOverlay: _showTotalTime,
                  showVideoCountOnOverlay: _showVideoCount,
                );
                widget.onFinish(newGoals, _isDark, _isBangla);
              },
              style: ElevatedButton.styleFrom(
                backgroundColor: AppTheme.emeraldGreen,
                foregroundColor: Colors.white,
                elevation: 0,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(16),
                ),
              ),
              child: const Text(
                "Save & Launch WastageT",
                style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildGoalCard({
    required String title,
    required String valueText,
    required double sliderValue,
    required double min,
    required double max,
    required int divisions,
    required IconData icon,
    required Color iconColor,
    required ValueChanged<double> onChanged,
    required bool isDark,
  }) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(
          color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder,
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(icon, color: iconColor, size: 20),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  title,
                  style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13),
                ),
              ),
              Text(
                valueText,
                style: TextStyle(
                  fontWeight: FontWeight.w700,
                  fontSize: 13,
                  color: iconColor,
                ),
              ),
            ],
          ),
          Slider(
            value: sliderValue,
            min: min,
            max: max,
            divisions: divisions,
            activeColor: iconColor,
            onChanged: onChanged,
          ),
        ],
      ),
    );
  }
}
