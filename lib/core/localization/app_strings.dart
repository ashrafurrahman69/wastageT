class AppStrings {
  static const bool isBangla = false;

  static String get appName => "WastageT";
  static String get takeControl => "Take Control of Your Screen Time";
  static String get welcomeSubtitle => 
      "Understand your digital habits, track every supported scrolling session, and build a healthier relationship with social media.";
  static String get getStarted => "Get Started";
  static String get skipIntro => "Skip Introduction";
  static String get privacyPledge => 
      "Privacy-first: All usage stats and video detection stay strictly local on your device. No personal content or passwords are ever accessed.";

  static String get selectAppsTitle => "Select Social Media Apps";
  static String get selectAppsSubtitle => 
      "Choose which installed applications WastageT should monitor. Reels/Shorts counting capability is indicated.";
  static String get selectAll => "Select All Supported";
  static String get deselectAll => "Deselect All";
  static String get searchApps => "Search applications...";
  static String get continueBtn => "Continue";

  static String get permissionsTitle => "Required Permissions";
  static String get permissionsSubtitle => 
      "Grant the following Android permissions to enable reliable background tracking and floating timer.";
  static String get usageAccess => "Usage Access";
  static String get usageAccessDesc => 
      "Required to identify active foreground apps and accurately measure social media session duration.";
  static String get displayOverlay => "Display Over Other Apps";
  static String get displayOverlayDesc => 
      "Required to display the draggable floating timer bubble directly over your social applications.";
  static String get accessibilityService => "Accessibility Service";
  static String get accessibilityDesc => 
      "Used strictly to identify and count short-form video transitions (Reels & Shorts). Never inspects messages, typing, or personal data.";
  static String get notifications => "Notifications";
  static String get notificationsDesc => 
      "Used to alert you when daily limits are reached and maintain stable foreground tracking.";
  static String get batteryOpt => "Battery Optimization";
  static String get batteryOptDesc => 
      "Prevents Android OEM task killers from prematurely terminating background session tracking.";

  static String get grantPermission => "Grant Permission";
  static String get granted => "Granted";
  static String get notGranted => "Not Granted";

  static String get personalizationTitle => "Personalization & Goals";
  static String get dailyTimeGoal => "Daily Social Media Goal";
  static String get dailyVideoGoal => "Daily Short-Video Goal";
  static String get minutes => "minutes";
  static String get videos => "videos";

  // Dashboard
  static String get todaySocialTime => "TODAY'S SOCIAL TIME";
  static String get remainingTime => "Remaining Time";
  static String get goalUsed => "of daily goal used";
  static String get activeTracking => "Currently Active";
  static String get noActiveApp => "No tracked social media app is currently active.";
  static String get appBreakdown => "App Usage Breakdown";
  static String get shortVideosCounted => "Short Videos Counted";

  // Nav
  static String get navHome => "Home";
  static String get navInsights => "Insights";
  static String get navHistory => "History";
  static String get navSettings => "Settings";
}
