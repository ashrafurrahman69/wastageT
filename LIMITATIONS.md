# WastageT - Known Limitations & Technical Constraints

## 1. Third-Party App UI Changes
- Short-form video detection relies on native view identifiers, layout structures, and accessibility node hierarchies exposed by third-party applications (e.g., Instagram, YouTube, Facebook).
- If third-party developers heavily obfuscate or rename their internal view identifiers in future app updates, the corresponding adapter may enter the `TEMPORARILY_UNCERTAIN` state rather than inflating counts.
- **Fail-Safe Design:** WastageT will never invent or guess video counts when detection confidence is uncertain.

## 2. Experimental Video Counting Targets
The following applications are marked as **Experimental** in the capability registry:
- **TikTok & TikTok Lite** (`com.zhiliaoapp.musically`, `com.zhiliaoapp.musically.go`)
- **Likee** (`video.like`)
- **Snapchat Spotlight** (`com.snapchat.android`)
- **Facebook Lite & Instagram Lite**

*Reason:* These apps employ custom rendering engines (e.g. Flutter/Unity/custom SurfaceViews) in some versions which do not consistently populate standard Android accessibility subnodes for every video container.

## 3. OEM Battery Optimizations
- Certain Android device manufacturers (Xiaomi MIUI/HyperOS, Huawei EMUI, Samsung One UI, Oppo ColorOS, Vivo Funtouch) apply non-standard aggressive task termination to background services after extended standby.
- While WastageT requests `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and runs a sticky foreground service with a persistent notification, users on heavily customized ROMs should lock WastageT in their recent apps list and enable autostart in their system settings.

## 4. Google Play Store Policy Considerations
- **Accessibility API Policy:** Google Play requires explicit disclosures and declaration of accessibility usage. WastageT uses accessibility solely for user-requested digital wellbeing tracking (counting short videos). It includes in-app privacy explanations, filters package visibility to selected social apps only, and never collects keystrokes, personal messages, or payment data.
- **Special Use Foreground Service:** In Android 14+ (API 34), foreground services must declare a specific subtype. WastageT declares `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` as "Digital wellbeing screen time monitoring and floating timer overlay".

## 5. Non-Simulated Tracking Data
- In accordance with production specifications, WastageT never simulates or mocks tracking data in runtime mode. All dashboard statistics, session durations, and video counts originate exclusively from genuine device events recorded by the native Android services.

