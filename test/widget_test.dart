import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:wastaget/features/onboarding/welcome_screen.dart';

void main() {
  testWidgets('WelcomeScreen renders title and actions', (WidgetTester tester) async {
    bool started = false;
    bool skipped = false;

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: WelcomeScreen(
            onGetStarted: () => started = true,
            onSkip: () => skipped = true,
          ),
        ),
      ),
    );

    expect(find.text("Take Control of Your Screen Time"), findsOneWidget);
    expect(find.text("Get Started"), findsOneWidget);
    expect(find.text("Skip Introduction"), findsOneWidget);

    await tester.tap(find.text("Get Started"));
    expect(started, isTrue);

    await tester.tap(find.text("Skip Introduction"));
    expect(skipped, isTrue);
  });
}
