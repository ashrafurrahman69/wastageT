import 'package:flutter/material.dart';
import '../../core/services/tracking_manager.dart';
import '../../core/theme/app_theme.dart';
import 'welcome_screen.dart';
import 'app_selection_screen.dart';
import 'permissions_screen.dart';
import 'personalization_screen.dart';

class OnboardingFlow extends StatefulWidget {
  final VoidCallback onOnboardingCompleted;

  const OnboardingFlow({
    super.key,
    required this.onOnboardingCompleted,
  });

  @override
  State<OnboardingFlow> createState() => _OnboardingFlowState();
}

class _OnboardingFlowState extends State<OnboardingFlow> {
  final PageController _pageController = PageController();
  final TrackingManager _manager = TrackingManager.instance;
  int _currentPage = 0;

  void _nextPage() {
    if (_currentPage < 3) {
      _pageController.nextPage(
        duration: const Duration(milliseconds: 300),
        curve: Curves.easeInOut,
      );
    }
  }

  void _skipToPersonalization() {
    _pageController.animateToPage(
      3,
      duration: const Duration(milliseconds: 400),
      curve: Curves.easeInOut,
    );
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return Scaffold(
      body: SafeArea(
        child: Column(
          children: [
            // Top Step Progress Indicator
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 12.0),
              child: Row(
                children: List.generate(4, (index) {
                  final isActive = index <= _currentPage;
                  return Expanded(
                    child: Container(
                      margin: const EdgeInsets.symmetric(horizontal: 4),
                      height: 4,
                      decoration: BoxDecoration(
                        color: isActive
                            ? AppTheme.primaryBlue
                            : (isDark ? AppTheme.darkBorder : AppTheme.lightBorder),
                        borderRadius: BorderRadius.circular(2),
                      ),
                    ),
                  );
                }),
              ),
            ),

            Expanded(
              child: PageView(
                controller: _pageController,
                physics: const NeverScrollableScrollPhysics(),
                onPageChanged: (page) {
                  setState(() {
                    _currentPage = page;
                  });
                },
                children: [
                  WelcomeScreen(
                    onGetStarted: _nextPage,
                    onSkip: _skipToPersonalization,
                  ),
                  AppSelectionScreen(
                    apps: _manager.installedApps,
                    onContinue: _nextPage,
                    onToggle: (pkg, selected) {
                      _manager.toggleAppSelection(pkg, selected);
                    },
                    onSelectAll: (select) {
                      _manager.selectAllApps(select);
                    },
                  ),
                  PermissionsScreen(
                    hasUsageAccess: _manager.hasUsageAccess,
                    hasOverlay: _manager.hasOverlayPermission,
                    hasAccessibility: _manager.hasAccessibilityPermission,
                    hasNotifications: _manager.hasNotificationPermission,
                    hasBatteryOpt: _manager.isBatteryOptimizationIgnored,
                    onRefresh: () {
                      _manager.checkPermissions();
                    },
                    onContinue: _nextPage,
                  ),
                  PersonalizationScreen(
                    initialGoals: _manager.goals,
                    initialIsDark: _manager.themeMode == ThemeMode.dark,
                    initialIsBangla: _manager.isBangla,
                    onFinish: (goals, isDark, isBangla) async {
                      await _manager.setThemeMode(isDark ? ThemeMode.dark : ThemeMode.light);
                      await _manager.setBangla(isBangla);
                      await _manager.updateGoals(
                        dailyTimeGoalMinutes: goals.dailyTimeGoalMinutes,
                        dailyVideoGoal: goals.dailyVideoGoal,
                        perAppLimits: goals.perAppLimitsMinutes,
                      );
                      await _manager.completeOnboarding();
                      widget.onOnboardingCompleted();
                    },
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

