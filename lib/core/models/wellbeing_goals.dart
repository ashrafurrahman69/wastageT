class WellbeingGoals {
  final int dailyTimeGoalMinutes; // default 120
  final int dailyVideoGoal; // default 100
  final Map<String, int> perAppLimitsMinutes; // packageName -> minutes
  final bool showTotalTimeOnOverlay;
  final bool showVideoCountOnOverlay;
  final bool compactOverlayByDefault;
  final bool breakRemindersEnabled;
  final int breakReminderIntervalMinutes; // e.g., 30 mins

  WellbeingGoals({
    this.dailyTimeGoalMinutes = 120,
    this.dailyVideoGoal = 100,
    Map<String, int>? perAppLimitsMinutes,
    this.showTotalTimeOnOverlay = true,
    this.showVideoCountOnOverlay = true,
    this.compactOverlayByDefault = true,
    this.breakRemindersEnabled = true,
    this.breakReminderIntervalMinutes = 30,
  }) : perAppLimitsMinutes = perAppLimitsMinutes ?? {};

  WellbeingGoals copyWith({
    int? dailyTimeGoalMinutes,
    int? dailyVideoGoal,
    Map<String, int>? perAppLimitsMinutes,
    bool? showTotalTimeOnOverlay,
    bool? showVideoCountOnOverlay,
    bool? compactOverlayByDefault,
    bool? breakRemindersEnabled,
    int? breakReminderIntervalMinutes,
  }) {
    return WellbeingGoals(
      dailyTimeGoalMinutes: dailyTimeGoalMinutes ?? this.dailyTimeGoalMinutes,
      dailyVideoGoal: dailyVideoGoal ?? this.dailyVideoGoal,
      perAppLimitsMinutes: perAppLimitsMinutes ?? Map.from(this.perAppLimitsMinutes),
      showTotalTimeOnOverlay: showTotalTimeOnOverlay ?? this.showTotalTimeOnOverlay,
      showVideoCountOnOverlay: showVideoCountOnOverlay ?? this.showVideoCountOnOverlay,
      compactOverlayByDefault: compactOverlayByDefault ?? this.compactOverlayByDefault,
      breakRemindersEnabled: breakRemindersEnabled ?? this.breakRemindersEnabled,
      breakReminderIntervalMinutes: breakReminderIntervalMinutes ?? this.breakReminderIntervalMinutes,
    );
  }
}

