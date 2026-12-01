import 'package:flutter/material.dart';
import 'core/services/tracking_manager.dart';
import 'core/theme/app_theme.dart';
import 'features/home/home_scaffold.dart';
import 'features/onboarding/onboarding_flow.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final manager = TrackingManager.instance;
  await manager.init();

  runApp(WastageTApp(manager: manager));
}

class WastageTApp extends StatelessWidget {
  final TrackingManager manager;

  const WastageTApp({super.key, required this.manager});

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: manager,
      builder: (context, _) {
        return MaterialApp(
          title: 'WastageT',
          debugShowCheckedModeBanner: false,
          theme: AppTheme.lightTheme,
          darkTheme: AppTheme.darkTheme,
          themeMode: manager.themeMode,
          home: manager.isOnboardingCompleted
              ? HomeScaffold(manager: manager)
              : OnboardingFlow(
                  onOnboardingCompleted: () {
                    // Rebuilds into HomeScaffold because isOnboardingCompleted becomes true
                  },
                ),
        );
      },
    );
  }
}
