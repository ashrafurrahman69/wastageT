import 'dart:async';
import 'package:flutter/material.dart';
import '../../core/services/export_service.dart';
import '../../core/services/native_bridge_service.dart';
import '../../core/services/tracking_manager.dart';
import '../../core/theme/app_theme.dart';
import '../onboarding/app_selection_screen.dart';

class SettingsScreen extends StatefulWidget {
  final TrackingManager manager;

  const SettingsScreen({super.key, required this.manager});

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  final NativeBridgeService _native = NativeBridgeService.instance;
  final ExportService _export = ExportService.instance;

  bool _isUpdatingCycle = false;
  Timer? _clockTimer;

  @override
  void initState() {
    super.initState();
    // Refresh live countdown once per minute while screen is open
    _clockTimer = Timer.periodic(const Duration(seconds: 30), (_) {
      if (mounted) setState(() {});
    });
  }

  @override
  void dispose() {
    _clockTimer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final m = widget.manager;

    final grantedCount = [
      m.hasUsageAccess,
      m.hasOverlayPermission,
      m.hasAccessibilityPermission,
      m.hasNotificationPermission,
      m.isBatteryOptimizationIgnored,
    ].where((e) => e).length;

    final selectedAppsCount =
        m.installedApps.where((a) => a.isSelected).length;

    return Scaffold(
      appBar: AppBar(
        title: const Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text("Settings & Wellbeing",
                style: TextStyle(fontSize: 19, fontWeight: FontWeight.w800)),
            Text("Customize your 24h cycle, goals & stickers",
                style: TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w500,
                    color: AppTheme.darkTextMuted)),
          ],
        ),
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(18, 10, 18, 36),
        children: [
          // 1. Live Engine Hero Banner
          _buildEngineHeroCard(isDark, m, selectedAppsCount),
          const SizedBox(height: 16),

          // 2. 24-Hour Custom Cycle Studio
          _buildCycleStudioCard(isDark, m),
          const SizedBox(height: 16),

          // 3. Wellbeing Goals, Sticker Language & App Preferences
          _buildGoalsAndPreferencesCard(isDark, m, selectedAppsCount),
          const SizedBox(height: 16),

          // 4. System Health & Permissions Diagnostics
          _buildSystemHealthCard(isDark, m, grantedCount),
          const SizedBox(height: 16),

          // 5. Data Export & Reset Zone
          _buildDataAndPrivacyCard(isDark, m),
        ],
      ),
    );
  }

  // ---------------------------------------------------------------------------
  // 1. Live Engine & Tracking Hero Card
  // ---------------------------------------------------------------------------
  Widget _buildEngineHeroCard(
      bool isDark, TrackingManager m, int selectedAppsCount) {
    final active = m.isServiceActive;
    final cycleStats = _computeCycleProgress(m.cycleStartHour, m.cycleStartMinute);
    final accent = active ? AppTheme.emeraldGreen : AppTheme.amberWarning;

    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: isDark
              ? [
                  const Color(0xFF141E33),
                  const Color(0xFF1A2540),
                ]
              : [
                  const Color(0xFFEEF4FF),
                  const Color(0xFFF6F8FC),
                ],
        ),
        borderRadius: BorderRadius.circular(24),
        border: Border.all(color: accent.withAlpha(90), width: 1.3),
        boxShadow: [
          BoxShadow(
            color: accent.withAlpha(isDark ? 22 : 18),
            blurRadius: 18,
            offset: const Offset(0, 8),
          ),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: accent.withAlpha(32),
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Icon(
                  active
                      ? Icons.shield_rounded
                      : Icons.pause_circle_outline_rounded,
                  color: accent,
                  size: 24,
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Container(
                          width: 8,
                          height: 8,
                          decoration: BoxDecoration(
                            color: accent,
                            shape: BoxShape.circle,
                          ),
                        ),
                        const SizedBox(width: 6),
                        Text(
                          active ? "TRACKING ENGINE ACTIVE" : "ENGINE PAUSED",
                          style: TextStyle(
                            fontSize: 10.5,
                            fontWeight: FontWeight.w800,
                            letterSpacing: 0.7,
                            color: accent,
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 3),
                    Text(
                      active
                          ? "Monitoring $selectedAppsCount apps & floating HUD"
                          : "Enable to track reels & screen time",
                      style: TextStyle(
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        color: isDark
                            ? AppTheme.darkTextPrimary
                            : AppTheme.lightTextPrimary,
                      ),
                    ),
                  ],
                ),
              ),
              Switch.adaptive(
                value: active,
                activeThumbColor: AppTheme.emeraldGreen,
                onChanged: (val) async {
                  if (val) {
                    await m.startTracking();
                  } else {
                    await m.stopTracking();
                  }
                  if (mounted) setState(() {});
                },
              ),
            ],
          ),
          const SizedBox(height: 14),
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
            decoration: BoxDecoration(
              color: isDark
                  ? AppTheme.darkBackground.withAlpha(150)
                  : Colors.white.withAlpha(200),
              borderRadius: BorderRadius.circular(14),
              border: Border.all(
                  color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
            ),
            child: Row(
              children: [
                const Icon(Icons.autorenew_rounded,
                    size: 16, color: AppTheme.primaryBlue),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    "Active Cycle: ${cycleStats['windowLabel']}",
                    style: const TextStyle(
                        fontSize: 11.5, fontWeight: FontWeight.w600),
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
                Container(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                  decoration: BoxDecoration(
                    color: AppTheme.primaryBlue.withAlpha(26),
                    borderRadius: BorderRadius.circular(8),
                  ),
                  child: Text(
                    "Resets in ${cycleStats['remainingLabel']}",
                    style: const TextStyle(
                      fontSize: 10.5,
                      fontWeight: FontWeight.w700,
                      color: AppTheme.primaryBlue,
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

  // ---------------------------------------------------------------------------
  // 2. 24-Hour Day Cycle Studio Card
  // ---------------------------------------------------------------------------
  Widget _buildCycleStudioCard(bool isDark, TrackingManager m) {
    final cycleStats = _computeCycleProgress(m.cycleStartHour, m.cycleStartMinute);
    final progress = cycleStats['progress'] as double;
    final startLabel = _formatHourMinute(m.cycleStartHour, m.cycleStartMinute);
    final endLabel = _formatCycleEnd(m.cycleStartHour, m.cycleStartMinute);

    final presets = <Map<String, dynamic>>[
      {"label": "12:00 AM", "hour": 0, "minute": 0},
      {"label": "5:00 AM", "hour": 5, "minute": 0},
      {"label": "6:00 AM", "hour": 6, "minute": 0},
      {"label": "8:00 AM", "hour": 8, "minute": 0},
      {"label": "9:00 AM", "hour": 9, "minute": 0},
    ];

    return _buildSectionCard(
      isDark: isDark,
      icon: Icons.schedule_rounded,
      iconColor: AppTheme.primaryPurple,
      title: "24-Hour Cycle Reset",
      trailing: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
        decoration: BoxDecoration(
          color: AppTheme.primaryPurple.withAlpha(30),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Text(
          startLabel,
          style: const TextStyle(
            fontSize: 11.5,
            fontWeight: FontWeight.w800,
            color: AppTheme.primaryPurple,
          ),
        ),
      ),
      children: [
        Text(
          "Choose when your daily video & screen-time counters reset to zero. Ideal if your day starts at 8:00 AM instead of midnight.",
          style: TextStyle(
            fontSize: 12,
            height: 1.4,
            color:
                isDark ? AppTheme.darkTextSecondary : AppTheme.lightTextSecondary,
          ),
        ),
        const SizedBox(height: 14),

        // Dynamic 24h Cycle Timeline Bar
        Container(
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
            color: isDark ? AppTheme.darkBackground.withAlpha(150) : Colors.white,
            borderRadius: BorderRadius.circular(14),
            border: Border.all(
                color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
          ),
          child: Column(
            children: [
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Text("Start: $startLabel",
                      style: const TextStyle(
                          fontSize: 11, fontWeight: FontWeight.w700)),
                  Text(
                    "${(progress * 100).round()}% elapsed",
                    style: const TextStyle(
                      fontSize: 11,
                      fontWeight: FontWeight.w700,
                      color: AppTheme.primaryPurple,
                    ),
                  ),
                  Text("End: $endLabel",
                      style: const TextStyle(
                          fontSize: 11, fontWeight: FontWeight.w700)),
                ],
              ),
              const SizedBox(height: 8),
              ClipRRect(
                borderRadius: BorderRadius.circular(8),
                child: LinearProgressIndicator(
                  value: progress,
                  minHeight: 8,
                  backgroundColor: isDark
                      ? AppTheme.darkBorder
                      : const Color(0xFFE2E8F0),
                  valueColor: const AlwaysStoppedAnimation<Color>(
                      AppTheme.primaryPurple),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),

        // Quick Presets + Custom Time Picker
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            ...presets.map((p) {
              final h = p['hour'] as int;
              final min = p['minute'] as int;
              final isSelected =
                  m.cycleStartHour == h && m.cycleStartMinute == min;
              return _buildPresetChip(
                label: p['label'] as String,
                isSelected: isSelected,
                accentColor: AppTheme.primaryPurple,
                isDark: isDark,
                onTap: _isUpdatingCycle ? null : () => _applyCycleTime(h, min),
              );
            }),
            ActionChip(
              avatar: _isUpdatingCycle
                  ? const SizedBox(
                      width: 14,
                      height: 14,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.edit_calendar_rounded,
                      size: 15, color: AppTheme.primaryBlue),
              label: const Text("Custom Time",
                  style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700)),
              side: BorderSide(color: AppTheme.primaryBlue.withAlpha(110)),
              backgroundColor: AppTheme.primaryBlue.withAlpha(20),
              onPressed: _isUpdatingCycle
                  ? null
                  : () async {
                      final picked = await showTimePicker(
                        context: context,
                        initialTime: TimeOfDay(
                          hour: m.cycleStartHour,
                          minute: m.cycleStartMinute,
                        ),
                      );
                      if (picked != null) {
                        await _applyCycleTime(picked.hour, picked.minute);
                      }
                    },
            ),
          ],
        ),
      ],
    );
  }

  Future<void> _applyCycleTime(int hour, int minute) async {
    setState(() => _isUpdatingCycle = true);
    await widget.manager.updateCycleStartTime(hour, minute);
    if (!mounted) return;
    setState(() => _isUpdatingCycle = false);
    final label = _formatHourMinute(hour, minute);
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text("24h cycle updated — daily tracking resets at $label"),
        behavior: SnackBarBehavior.floating,
      ),
    );
  }

  // ---------------------------------------------------------------------------
  // 3. Wellbeing Goals & App Customization Card
  // ---------------------------------------------------------------------------
  Widget _buildGoalsAndPreferencesCard(
      bool isDark, TrackingManager m, int selectedAppsCount) {
    final timePresets = [60, 90, 120, 180];
    final videoPresets = [30, 50, 100, 150];

    return _buildSectionCard(
      isDark: isDark,
      icon: Icons.track_changes_rounded,
      iconColor: AppTheme.primaryBlue,
      title: "Wellbeing Goals & Apps",
      children: [
        // Time Goal Header + Custom Edit
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            const Row(
              children: [
                Icon(Icons.timer_outlined,
                    size: 18, color: AppTheme.primaryBlue),
                SizedBox(width: 8),
                Text("Daily Screen Time Goal",
                    style:
                        TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
              ],
            ),
            TextButton.icon(
              style: TextButton.styleFrom(
                padding:
                    const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                minimumSize: Size.zero,
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
              ),
              onPressed: () => _showGoalEditDialog(
                title: "Daily Time Goal (minutes)",
                initialValue: m.goals.dailyTimeGoalMinutes,
                onSave: (val) => m.updateGoals(
                    dailyTimeGoalMinutes: val,
                    dailyVideoGoal: m.goals.dailyVideoGoal),
              ),
              icon: const Icon(Icons.edit_rounded, size: 13),
              label: Text("${m.goals.dailyTimeGoalMinutes} mins",
                  style: const TextStyle(
                      fontWeight: FontWeight.w800, color: AppTheme.primaryBlue)),
            ),
          ],
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 6,
          children: timePresets.map((mins) {
            return _buildPresetChip(
              label: "${mins}m",
              isSelected: m.goals.dailyTimeGoalMinutes == mins,
              accentColor: AppTheme.primaryBlue,
              isDark: isDark,
              onTap: () async {
                await m.updateGoals(
                  dailyTimeGoalMinutes: mins,
                  dailyVideoGoal: m.goals.dailyVideoGoal,
                );
                if (mounted) setState(() {});
              },
            );
          }).toList(),
        ),
        const Padding(
          padding: EdgeInsets.symmetric(vertical: 12),
          child: Divider(height: 1),
        ),

        // Video Goal Header + Custom Edit
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            const Row(
              children: [
                Icon(Icons.movie_creation_outlined,
                    size: 18, color: AppTheme.reelsPink),
                SizedBox(width: 8),
                Text("Daily Short-Video Limit",
                    style:
                        TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
              ],
            ),
            TextButton.icon(
              style: TextButton.styleFrom(
                padding:
                    const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                minimumSize: Size.zero,
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
              ),
              onPressed: () => _showGoalEditDialog(
                title: "Daily Video Goal (count)",
                initialValue: m.goals.dailyVideoGoal,
                onSave: (val) => m.updateGoals(
                    dailyTimeGoalMinutes: m.goals.dailyTimeGoalMinutes,
                    dailyVideoGoal: val),
              ),
              icon: const Icon(Icons.edit_rounded,
                  size: 13, color: AppTheme.reelsPink),
              label: Text("${m.goals.dailyVideoGoal} reels",
                  style: const TextStyle(
                      fontWeight: FontWeight.w800, color: AppTheme.reelsPink)),
            ),
          ],
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 6,
          children: videoPresets.map((cnt) {
            return _buildPresetChip(
              label: "$cnt reels",
              isSelected: m.goals.dailyVideoGoal == cnt,
              accentColor: AppTheme.reelsPink,
              isDark: isDark,
              onTap: () async {
                await m.updateGoals(
                  dailyTimeGoalMinutes: m.goals.dailyTimeGoalMinutes,
                  dailyVideoGoal: cnt,
                );
                if (mounted) setState(() {});
              },
            );
          }).toList(),
        ),
        const Padding(
          padding: EdgeInsets.symmetric(vertical: 10),
          child: Divider(height: 1),
        ),

        // Tracked Apps Picker
        ListTile(
          contentPadding: EdgeInsets.zero,
          dense: true,
          leading: Container(
            padding: const EdgeInsets.all(8),
            decoration: BoxDecoration(
              color: AppTheme.primaryBlue.withAlpha(24),
              borderRadius: BorderRadius.circular(10),
            ),
            child: const Icon(Icons.apps_rounded,
                color: AppTheme.primaryBlue, size: 18),
          ),
          title: const Text("Tracked Social Applications",
              style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
          subtitle: Text("$selectedAppsCount applications monitored",
              style: const TextStyle(fontSize: 11.5)),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () async {
            await Navigator.push(
              context,
              MaterialPageRoute(
                builder: (_) => Scaffold(
                  appBar: AppBar(title: const Text("Selected Applications")),
                  body: AppSelectionScreen(
                    apps: m.installedApps,
                    onContinue: () => Navigator.pop(context),
                    onToggle: (pkg, sel) => m.toggleAppSelection(pkg, sel),
                    onSelectAll: (sel) => m.selectAllApps(sel),
                  ),
                ),
              ),
            );
            if (mounted) setState(() {});
          },
        ),
        const Divider(height: 6),

        // Dark / Light Appearance Toggle
        SwitchListTile.adaptive(
          contentPadding: EdgeInsets.zero,
          dense: true,
          secondary: Container(
            padding: const EdgeInsets.all(8),
            decoration: BoxDecoration(
              color: AppTheme.primaryPurple.withAlpha(24),
              borderRadius: BorderRadius.circular(10),
            ),
            child: Icon(
              isDark ? Icons.dark_mode_rounded : Icons.light_mode_rounded,
              color: AppTheme.primaryPurple,
              size: 18,
            ),
          ),
          title: const Text("Dark Theme Appearance",
              style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
          subtitle: Text(
            isDark ? "Obsidian dark mode active" : "Clean daylight mode active",
            style: const TextStyle(fontSize: 11.5),
          ),
          value: m.themeMode == ThemeMode.dark,
          activeThumbColor: AppTheme.primaryPurple,
          onChanged: (val) async {
            await m.setThemeMode(val ? ThemeMode.dark : ThemeMode.light);
            if (mounted) setState(() {});
          },
        ),
        const Divider(height: 12),

        // Sticker Language Switcher (English / বাংলা)
        Row(
          children: [
            Container(
              padding: const EdgeInsets.all(8),
              decoration: BoxDecoration(
                color: AppTheme.amberWarning.withAlpha(24),
                borderRadius: BorderRadius.circular(10),
              ),
              child: const Icon(Icons.translate_rounded,
                  color: AppTheme.amberWarning, size: 18),
            ),
            const SizedBox(width: 12),
            const Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text("Sticker Language",
                      style: TextStyle(
                          fontWeight: FontWeight.w700, fontSize: 13.5)),
                  Text("Language for reminder stickers",
                      style: TextStyle(
                          fontSize: 11.5, color: AppTheme.darkTextMuted)),
                ],
              ),
            ),
            _buildPresetChip(
              label: "English",
              isSelected: m.stickerLanguage == 'en',
              accentColor: AppTheme.amberWarning,
              isDark: isDark,
              onTap: () async {
                await m.setStickerLanguage('en');
                if (mounted) setState(() {});
              },
            ),
            const SizedBox(width: 6),
            _buildPresetChip(
              label: "বাংলা",
              isSelected: m.stickerLanguage == 'bn',
              accentColor: AppTheme.amberWarning,
              isDark: isDark,
              onTap: () async {
                await m.setStickerLanguage('bn');
                if (mounted) setState(() {});
              },
            ),
          ],
        ),
      ],
    );
  }

  // ---------------------------------------------------------------------------
  // 4. System Health & Permissions Card
  // ---------------------------------------------------------------------------
  Widget _buildSystemHealthCard(
      bool isDark, TrackingManager m, int grantedCount) {
    final allGood = grantedCount == 5;
    final badgeColor = allGood ? AppTheme.emeraldGreen : AppTheme.amberWarning;

    return _buildSectionCard(
      isDark: isDark,
      icon: Icons.health_and_safety_rounded,
      iconColor: badgeColor,
      title: "System Health & Permissions",
      trailing: Container(
        padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 3),
        decoration: BoxDecoration(
          color: badgeColor.withAlpha(28),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Text(
          "$grantedCount/5 ${allGood ? 'Optimal' : 'Action Needed'}",
          style: TextStyle(
              fontSize: 10.5, fontWeight: FontWeight.w800, color: badgeColor),
        ),
      ),
      children: [
        _buildPermissionTile(
          title: "Usage Access",
          subtitle: "Detects active social apps",
          isGranted: m.hasUsageAccess,
          onTap: () => _native.requestUsageAccess(),
        ),
        _buildPermissionTile(
          title: "Display Over Other Apps",
          subtitle: "Floating timer & sticker alerts",
          isGranted: m.hasOverlayPermission,
          onTap: () => _native.requestOverlayPermission(),
        ),
        _buildPermissionTile(
          title: "Accessibility Service",
          subtitle: "Real-time Reels & Shorts detection",
          isGranted: m.hasAccessibilityPermission,
          onTap: () => _native.requestAccessibilityPermission(),
        ),
        _buildPermissionTile(
          title: "Notification Reminders",
          subtitle: "Foreground stability & limit alerts",
          isGranted: m.hasNotificationPermission,
          onTap: () => _native.requestNotificationPermission(),
        ),
        _buildPermissionTile(
          title: "Battery Optimization Ignored",
          subtitle: "Prevents OEM background termination",
          isGranted: m.isBatteryOptimizationIgnored,
          onTap: () => _native.requestBatteryOptimization(),
        ),
      ],
    );
  }

  // ---------------------------------------------------------------------------
  // 6. Data Backup, Privacy & Reset Card
  // ---------------------------------------------------------------------------
  Widget _buildDataAndPrivacyCard(bool isDark, TrackingManager m) {
    return _buildSectionCard(
      isDark: isDark,
      icon: Icons.storage_rounded,
      iconColor: AppTheme.emeraldGreen,
      title: "Data Backup & Privacy",
      children: [
        Row(
          children: [
            Expanded(
              child: OutlinedButton.icon(
                style: OutlinedButton.styleFrom(
                  padding: const EdgeInsets.symmetric(vertical: 12),
                  shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14)),
                ),
                icon: const Icon(Icons.file_download_outlined,
                    size: 18, color: AppTheme.emeraldGreen),
                label: const Text("Export JSON",
                    style:
                        TextStyle(fontSize: 12, fontWeight: FontWeight.w700)),
                onPressed: () async => _export.shareJsonBackup(),
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: OutlinedButton.icon(
                style: OutlinedButton.styleFrom(
                  padding: const EdgeInsets.symmetric(vertical: 12),
                  shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14)),
                ),
                icon: const Icon(Icons.table_chart_outlined,
                    size: 18, color: AppTheme.primaryPurple),
                label: const Text("Export CSV",
                    style:
                        TextStyle(fontSize: 12, fontWeight: FontWeight.w700)),
                onPressed: () async => _export.shareCsvSessions(),
              ),
            ),
          ],
        ),
        const SizedBox(height: 10),
        SizedBox(
          width: double.infinity,
          child: TextButton.icon(
            style: TextButton.styleFrom(
              foregroundColor: AppTheme.roseDanger,
              backgroundColor: AppTheme.roseDanger.withAlpha(18),
              padding: const EdgeInsets.symmetric(vertical: 12),
              shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(14)),
            ),
            icon: const Icon(Icons.delete_forever_rounded, size: 18),
            label: const Text("Reset & Clear All Data",
                style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w700)),
            onPressed: () async {
              final confirm = await showDialog<bool>(
                context: context,
                builder: (ctx) => AlertDialog(
                  title: const Text("Clear All Data?"),
                  content: const Text(
                      "This will permanently remove all tracked sessions, video events, and daily aggregates."),
                  actions: [
                    TextButton(
                        onPressed: () => Navigator.pop(ctx, false),
                        child: const Text("Cancel")),
                    TextButton(
                      onPressed: () => Navigator.pop(ctx, true),
                      style: TextButton.styleFrom(
                          foregroundColor: AppTheme.roseDanger),
                      child: const Text("Clear All"),
                    ),
                  ],
                ),
              );
              if (confirm == true) {
                await m.clearAllData();
                if (mounted) {
                  ScaffoldMessenger.of(context).showSnackBar(
                    const SnackBar(
                      content: Text("All tracking data has been cleared"),
                      behavior: SnackBarBehavior.floating,
                    ),
                  );
                }
              }
            },
          ),
        ),
      ],
    );
  }

  // ---------------------------------------------------------------------------
  // Shared Helpers & Dialogs
  // ---------------------------------------------------------------------------
  Widget _buildSectionCard({
    required bool isDark,
    required IconData icon,
    required Color iconColor,
    required String title,
    Widget? trailing,
    required List<Widget> children,
  }) {
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(22),
        border: Border.all(
            color: isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(icon, size: 18, color: iconColor),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  title,
                  style: const TextStyle(
                      fontWeight: FontWeight.w800,
                      fontSize: 15,
                      letterSpacing: -0.2),
                ),
              ),
              ?trailing,
            ],
          ),
          const SizedBox(height: 12),
          ...children,
        ],
      ),
    );
  }

  Widget _buildPresetChip({
    required String label,
    required bool isSelected,
    required Color accentColor,
    required bool isDark,
    required VoidCallback? onTap,
  }) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(12),
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 180),
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
        decoration: BoxDecoration(
          color: isSelected
              ? accentColor.withAlpha(36)
              : (isDark ? AppTheme.darkBackground : Colors.white),
          borderRadius: BorderRadius.circular(12),
          border: Border.all(
            color: isSelected
                ? accentColor
                : (isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
            width: isSelected ? 1.4 : 1,
          ),
        ),
        child: Text(
          label,
          style: TextStyle(
            fontSize: 11.5,
            fontWeight: FontWeight.w700,
            color: isSelected
                ? accentColor
                : (isDark
                    ? AppTheme.darkTextSecondary
                    : AppTheme.lightTextSecondary),
          ),
        ),
      ),
    );
  }

  Widget _buildPermissionTile({
    required String title,
    required String subtitle,
    required bool isGranted,
    required VoidCallback onTap,
  }) {
    return ListTile(
      contentPadding: EdgeInsets.zero,
      dense: true,
      title: Text(title,
          style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w700)),
      subtitle: Text(subtitle, style: const TextStyle(fontSize: 11)),
      trailing: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
        decoration: BoxDecoration(
          color: (isGranted ? AppTheme.emeraldGreen : AppTheme.roseDanger)
              .withAlpha(24),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(
              isGranted ? Icons.check_circle_rounded : Icons.build_rounded,
              size: 13,
              color: isGranted ? AppTheme.emeraldGreen : AppTheme.roseDanger,
            ),
            const SizedBox(width: 5),
            Text(
              isGranted ? "Granted" : "Fix",
              style: TextStyle(
                fontSize: 11,
                fontWeight: FontWeight.w800,
                color: isGranted ? AppTheme.emeraldGreen : AppTheme.roseDanger,
              ),
            ),
          ],
        ),
      ),
      onTap: onTap,
    );
  }

  void _showGoalEditDialog({
    required String title,
    required int initialValue,
    required ValueChanged<int> onSave,
  }) {
    final controller = TextEditingController(text: initialValue.toString());
    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title),
        content: TextField(
          controller: controller,
          keyboardType: TextInputType.number,
          decoration: const InputDecoration(border: OutlineInputBorder()),
        ),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(ctx), child: const Text("Cancel")),
          ElevatedButton(
            onPressed: () {
              final val = int.tryParse(controller.text.trim());
              if (val != null && val > 0) {
                onSave(val);
                if (mounted) setState(() {});
              }
              Navigator.pop(ctx);
            },
            child: const Text("Save"),
          ),
        ],
      ),
    );
  }

  Map<String, dynamic> _computeCycleProgress(int startHour, int startMinute) {
    final now = DateTime.now();
    var cycleStart =
        DateTime(now.year, now.month, now.day, startHour, startMinute);
    if (now.isBefore(cycleStart)) {
      cycleStart = cycleStart.subtract(const Duration(days: 1));
    }
    final totalMins = 24 * 60;
    final elapsedMins =
        now.difference(cycleStart).inMinutes.clamp(0, totalMins);
    final remainingMins = (totalMins - elapsedMins).clamp(0, totalMins);

    final remH = remainingMins ~/ 60;
    final remM = remainingMins % 60;
    final remainingLabel = remH > 0 ? "${remH}h ${remM}m" : "${remM}m";

    final startStr = _formatHourMinute(startHour, startMinute);
    final endStr = _formatCycleEnd(startHour, startMinute);

    return {
      'progress': (elapsedMins / totalMins).clamp(0.0, 1.0),
      'remainingLabel': remainingLabel,
      'windowLabel': "$startStr – $endStr",
    };
  }

  String _formatHourMinute(int hour, int minute) {
    final h12 = hour % 12 == 0 ? 12 : hour % 12;
    final minStr = minute.toString().padLeft(2, '0');
    final period = hour >= 12 ? "PM" : "AM";
    return "$h12:$minStr $period";
  }

  String _formatCycleEnd(int startHour, int startMinute) {
    final totalMin = ((startHour * 60 + startMinute) - 1 + 1440) % 1440;
    return _formatHourMinute(totalMin ~/ 60, totalMin % 60);
  }
}
