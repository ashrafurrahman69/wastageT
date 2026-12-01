# WastageT - Next-Gen Social Media Screen Time & Reels Tracker

> **Package ID:** `com.dhurbolab.wastageT`  
> **Platform:** Android (Flutter + Native Android Kotlin)  
> **Minimum Supported SDK:** Android 8.0 (API 26)  
> **Target SDK:** Android 14+ (API 34)  
> **Architecture:** Feature-Based Clean Architecture & Native Android System Services

---

## 1. Project Overview

**WastageT** is a production-grade digital wellbeing mobile application for Android. It monitors user social media screen time, provides an interactive floating timer bubble over active applications, counts short-form video consumption (such as Instagram Reels, YouTube Shorts, and Facebook Reels) via an accessibility-based detection engine, and displays granular daily, weekly, monthly, and yearly analytics.

### Core Capabilities
1. **Automatic Foreground Detection**: Event-driven tracking using Android's `UsageStatsManager` and `UsageEvents`.
2. **Real-Time Session Timer**: Monotonic clock measurement (`SystemClock.elapsedRealtime()`) ensuring drift-free and tamper-resistant duration accounting.
3. **Floating Overlay Bubble**: Native `WindowManager` overlay with `TYPE_APPLICATION_OVERLAY`, supporting drag gestures, compact pill mode, expanded card mode, and state memory.
4. **Short-Video Detection Engine**: Native Kotlin `AccessibilityService` observing UI state transitions and view containers with a multi-state machine, debounce timer (1200ms dwell threshold), and LRU duplicate suppression.
5. **Persistent SQLite Database**: Unified database (`wastaget.db`) shared between native Android and Flutter layers, storing sessions, video count events, and daily aggregates.
6. **Multi-Horizon Analytics**: Daily hourly distribution, 7-day trend, 30-day daily breakdown, and 12-month annual comparison with interactive charts.
7. **Privacy-First Processing**: 100% on-device processing. No text input, messages, credentials, or video content are ever accessed, recorded, or transmitted.
8. **Digital Wellbeing & Limits**: Daily cumulative goals, per-app time limits, short-video thresholds, and high-priority Android notification channels.
9. **Multi-Language Architecture**: Full support for English and Bengali (বাংলা).

---

## 2. System Architecture

```
WastageT/
├── android/app/src/main/
│   ├── AndroidManifest.xml                  # Service declarations, queries & permissions
│   ├── res/
│   │   ├── xml/accessibility_service_config.xml # Accessibility filters & flags
│   │   └── values/strings.xml               # Service descriptions & channel names
│   └── kotlin/com/dhurbolab/wastaget/
│       ├── MainActivity.kt                  # MethodChannel & EventChannel handlers
│       ├── accessibility/
│       │   ├── ShortVideoAccessibilityService.kt # Native Accessibility Service
│       │   ├── FeedDetector.kt              # Feed identification rules
│       │   ├── VideoTransitionDetector.kt   # Debounce, LRU cache & deduplication
│       │   ├── DetectionStateMachine.kt     # 6-state detection state machine
│       │   ├── AppDetectionRegistry.kt      # Capability registry
│       │   └── adapters/                    # Individual app adapters
│       │       ├── AppAdapter.kt
│       │       ├── InstagramAdapter.kt      # Instagram Reels
│       │       ├── YouTubeAdapter.kt        # YouTube Shorts
│       │       ├── FacebookAdapter.kt       # Facebook Reels
│       │       ├── TikTokAdapter.kt         # TikTok (Experimental)
│       │       ├── LikeeAdapter.kt          # Likee (Experimental)
│       │       └── SnapchatAdapter.kt       # Snapchat Spotlight (Experimental)
│       ├── overlay/
│       │   └── FloatingOverlayController.kt # WindowManager floating timer
│       └── tracking/
│           ├── UsageTrackingService.kt      # Foreground service
│           ├── ForegroundAppDetector.kt     # Screen state & foreground watcher
│           ├── SessionManager.kt            # Central session accounting
│           ├── UsageAccessManager.kt        # UsageStats API integration
│           ├── SessionDatabaseHelper.kt     # Native SQLite helper
│           ├── NotificationHelper.kt        # Channels & limit alerts
│           └── BootReceiver.kt              # Auto-start after reboot
│
└── lib/
    ├── main.dart                            # App entrypoint & theme bindings
    ├── core/
    │   ├── database/database_helper.dart    # SQLite persistence (sqflite)
    │   ├── models/                          # UsageSession, VideoCountEvent, etc.
    │   ├── services/                        # Native bridge, TrackingManager, Export
    │   ├── theme/app_theme.dart             # Dark Obsidian & Light themes
    │   └── localization/app_strings.dart    # English & Bangla localization
    └── features/
        ├── onboarding/                      # 4-step onboarding flow
        ├── dashboard/                       # Hero card, active tracking & breakdown
        ├── analytics/                       # Daily, Weekly, Monthly, Yearly charts
        ├── history/                         # Chronological session records
        ├── app_details/                     # Per-app deep-dive & exclusion toggle
        ├── settings/                        # Goals, permissions, export & diagnostics
        └── home/home_scaffold.dart          # Bottom navigation scaffold
```

---

## 3. Short-Video Detection Engine & State Machine

The detection engine uses a 6-state state machine:
```
[UNKNOWN] ──> [OUTSIDE_SUPPORTED_FEED]
     │
     └──> [FEED_ACTIVE] ──> [VIDEO_CANDIDATE] (Start dwell timer)
                                 │
           ┌─────────────────────┴─────────────────────┐
           ▼                                           ▼
[TEMPORARILY_UNCERTAIN]                     [VIDEO_CONFIRMED]
(Dwell cancelled or signature changed)     (Dwell >= 1.2s -> Emit event)
```

### Feed Identification & Protection
- **Target Filtering**: Accessibility events from unrelated packages are rejected immediately without traversal.
- **Feed Isolation**:
  - Instagram: DMs (`direct_thread`), comments sheet, explore grid, and profile are explicitly excluded.
  - YouTube: Standard horizontal player (`watch_panel`) is excluded; only Shorts containers (`shorts_player`, `reel_recycler`) activate tracking.
  - Facebook: News feed and marketplace are excluded; only full-screen Reels containers activate tracking.
- **Anti-Inflation & Duplicate Suppression**:
  - Minimum dwell time threshold of **1200ms** to prevent counting fast vertical swipes.
  - LRU cache of the last 30 video item signatures with a **45-second lock window**.
  - No incrementing when video is paused or re-rendered.

---

## 4. Setup, Build & Release Instructions

### Prerequisites
- Flutter SDK 3.41+ (Dart 3.11+)
- Java JDK 21+ (`C:\Users\ashra\.jdks\jbr-21.0.11`)
- Android SDK Platform 34, Build-Tools 37.0.0
- Android NDK 28.2.13676358

### Build Steps

1. **Install Dependencies:**
   ```bash
   flutter pub get
   ```

2. **Run Analysis & Code Verification:**
   ```bash
   flutter analyze
   ```

3. **Run Unit & Integration Tests:**
   ```bash
   flutter test
   ```

4. **Build Debug APK:**
   ```bash
   $env:JAVA_HOME = "C:\Users\ashra\.jdks\jbr-21.0.11"
   flutter build apk --debug
   ```
   **Output Location:**
   `build\app\outputs\flutter-apk\app-debug.apk`

5. **Build Release APK:**
   ```bash
   flutter build apk --release
   ```

---

## 5. Required Android Permissions & User Guidance

| Permission | Purpose | Why Required |
|------------|---------|--------------|
| `PACKAGE_USAGE_STATS` | Foreground app detection | Identifies which social app is currently active and calculates session duration. |
| `SYSTEM_ALERT_WINDOW` | Floating timer overlay | Displays the draggable timer bubble above tracked apps. |
| `BIND_ACCESSIBILITY_SERVICE` | Reels & Shorts Counter | Detects transitions between short-form video items without reading sensitive content. |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE` | Continuous monitoring | Keeps the tracking engine and overlay responsive in the background. |
| `POST_NOTIFICATIONS` (API 33+) | Wellbeing limits & service status | Alerts the user when daily screen time or video limits are exceeded. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Background reliability | Prevents aggressive OEM task killers from terminating tracking. |
| `RECEIVE_BOOT_COMPLETED` | Reboot recovery | Restores tracking automatically after device restarts. |

---

## 6. License
Copyright © 2026 DhurboLab. All rights reserved.
