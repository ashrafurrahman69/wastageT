import 'package:flutter/material.dart';
import '../../core/localization/app_strings.dart';
import '../../core/services/native_bridge_service.dart';
import '../../core/theme/app_theme.dart';

class PermissionsScreen extends StatefulWidget {
  final bool hasUsageAccess;
  final bool hasOverlay;
  final bool hasAccessibility;
  final bool hasNotifications;
  final bool hasBatteryOpt;
  final VoidCallback onRefresh;
  final VoidCallback onContinue;

  const PermissionsScreen({
    super.key,
    required this.hasUsageAccess,
    required this.hasOverlay,
    required this.hasAccessibility,
    required this.hasNotifications,
    required this.hasBatteryOpt,
    required this.onRefresh,
    required this.onContinue,
  });

  @override
  State<PermissionsScreen> createState() => _PermissionsScreenState();
}

class _PermissionsScreenState extends State<PermissionsScreen> with WidgetsBindingObserver {
  final NativeBridgeService _native = NativeBridgeService.instance;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      widget.onRefresh();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 20.0, vertical: 12.0),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            AppStrings.permissionsTitle,
            style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.5,
                ),
          ),
          const SizedBox(height: 6),
          Text(
            AppStrings.permissionsSubtitle,
            style: TextStyle(
              fontSize: 13,
              color: isDark ? AppTheme.darkTextSecondary : AppTheme.lightTextSecondary,
            ),
          ),
          const SizedBox(height: 16),

          Expanded(
            child: ListView(
              children: [
                _buildPermissionCard(
                  title: AppStrings.usageAccess,
                  description: AppStrings.usageAccessDesc,
                  isGranted: widget.hasUsageAccess,
                  icon: Icons.data_usage_rounded,
                  iconColor: AppTheme.primaryBlue,
                  isRequired: true,
                  onGrant: () async {
                    await _native.requestUsageAccess();
                  },
                  isDark: isDark,
                ),
                const SizedBox(height: 12),

                _buildPermissionCard(
                  title: AppStrings.displayOverlay,
                  description: AppStrings.displayOverlayDesc,
                  isGranted: widget.hasOverlay,
                  icon: Icons.picture_in_picture_alt_rounded,
                  iconColor: AppTheme.primaryPurple,
                  isRequired: true,
                  onGrant: () async {
                    await _native.requestOverlayPermission();
                  },
                  isDark: isDark,
                ),
                const SizedBox(height: 12),

                _buildPermissionCard(
                  title: AppStrings.accessibilityService,
                  description: AppStrings.accessibilityDesc,
                  isGranted: widget.hasAccessibility,
                  icon: Icons.accessibility_new_rounded,
                  iconColor: AppTheme.reelsPink,
                  isRequired: false,
                  badgeText: "Reels & Shorts Counter",
                  onGrant: () async {
                    await _native.requestAccessibilityPermission();
                  },
                  isDark: isDark,
                ),
                const SizedBox(height: 12),

                _buildPermissionCard(
                  title: AppStrings.notifications,
                  description: AppStrings.notificationsDesc,
                  isGranted: widget.hasNotifications,
                  icon: Icons.notifications_active_rounded,
                  iconColor: AppTheme.amberWarning,
                  isRequired: false,
                  onGrant: () async {
                    await _native.requestNotificationPermission();
                  },
                  isDark: isDark,
                ),
                const SizedBox(height: 12),

                _buildPermissionCard(
                  title: AppStrings.batteryOpt,
                  description: AppStrings.batteryOptDesc,
                  isGranted: widget.hasBatteryOpt,
                  icon: Icons.battery_charging_full_rounded,
                  iconColor: AppTheme.emeraldGreen,
                  isRequired: false,
                  onGrant: () async {
                    await _native.requestBatteryOptimization();
                  },
                  isDark: isDark,
                ),
              ],
            ),
          ),

          const SizedBox(height: 12),
          SizedBox(
            width: double.infinity,
            height: 52,
            child: ElevatedButton(
              onPressed: widget.onContinue,
              style: ElevatedButton.styleFrom(
                backgroundColor: AppTheme.primaryBlue,
                foregroundColor: Colors.white,
                elevation: 0,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(16),
                ),
              ),
              child: Text(
                AppStrings.continueBtn,
                style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildPermissionCard({
    required String title,
    required String description,
    required bool isGranted,
    required IconData icon,
    required Color iconColor,
    required bool isRequired,
    required VoidCallback onGrant,
    required bool isDark,
    String? badgeText,
  }) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: isDark ? AppTheme.darkSurfaceCard : AppTheme.lightSurfaceCard,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(
          color: isGranted
              ? AppTheme.emeraldGreen.withAlpha(80)
              : (isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.all(8),
                decoration: BoxDecoration(
                  color: iconColor.withAlpha(35),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Icon(icon, color: iconColor, size: 22),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Flexible(
                          child: Text(
                            title,
                            style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 14),
                          ),
                        ),
                        if (isRequired) ...[
                          const SizedBox(width: 6),
                          Container(
                            padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
                            decoration: BoxDecoration(
                              color: AppTheme.amberWarning.withAlpha(30),
                              borderRadius: BorderRadius.circular(4),
                            ),
                            child: const Text(
                              "Required",
                              style: TextStyle(
                                fontSize: 9,
                                fontWeight: FontWeight.w700,
                                color: AppTheme.amberWarning,
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                    if (badgeText != null) ...[
                      const SizedBox(height: 2),
                      Text(
                        badgeText,
                        style: const TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w600,
                          color: AppTheme.reelsPink,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
              // Status Pill
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                decoration: BoxDecoration(
                  color: isGranted
                      ? AppTheme.emeraldGreen.withAlpha(35)
                      : (isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
                  borderRadius: BorderRadius.circular(20),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      isGranted ? Icons.check_circle_rounded : Icons.radio_button_unchecked,
                      size: 14,
                      color: isGranted ? AppTheme.emeraldGreen : AppTheme.darkTextMuted,
                    ),
                    const SizedBox(width: 4),
                    Text(
                      isGranted ? AppStrings.granted : AppStrings.notGranted,
                      style: TextStyle(
                        fontSize: 11,
                        fontWeight: FontWeight.w600,
                        color: isGranted ? AppTheme.emeraldGreen : AppTheme.darkTextMuted,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          Text(
            description,
            style: TextStyle(
              fontSize: 12,
              color: isDark ? AppTheme.darkTextSecondary : AppTheme.lightTextSecondary,
              height: 1.4,
            ),
          ),
          if (!isGranted) ...[
            const SizedBox(height: 12),
            SizedBox(
              width: double.infinity,
              height: 38,
              child: OutlinedButton(
                onPressed: onGrant,
                style: OutlinedButton.styleFrom(
                  foregroundColor: iconColor,
                  side: BorderSide(color: iconColor.withAlpha(120)),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
                child: Text(
                  AppStrings.grantPermission,
                  style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600),
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

