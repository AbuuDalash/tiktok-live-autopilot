# Saudi Live Autopilot (Android / Kotlin)

Standalone Android (Kotlin + Jetpack Compose) app designed to run directly on-device (no PC, no server, no root) to orchestrate daily Saudi Arabic TikTok Live broadcasts, autonomous content strategy, Google Play Store app tutorials with live Arabic TTS commentary, and a built-in interactive Saudi Arabic Live Stage fallback.

## Architecture
- **AccessibilityService (`accessibility/AutopilotAccessibilityService.kt`)**: Bilingual (Arabic/English) UI control driven by `app/src/main/assets/ui_selectors.json` with randomized delays and safety guardrails (aborts immediately on login, 2FA, CAPTCHA, or account restriction screens).
- **Content Engine (`ai/ContentStrategist.kt`, `ai/VlmHostAgent.kt`, `ai/LlmClient.kt`)**: OpenAI-compatible LLM/VLM client with offline Saudi Arabic title fallback and Room DB title history (`data/AppDatabase.kt`) so titles are never reused back-to-back.
- **Arabic TTS (`audio/ArabicTtsManager.kt`)**: Uses Android `TextToSpeech` configured for `ar-SA`.
- **Foreground Orchestration & Safety (`service/LiveSessionForegroundService.kt`, `service/DeviceHealthMonitor.kt`, `service/DailyScheduler.kt`, `service/AlertNotifier.kt`)**: Persistent `ForegroundService` + partial `WakeLock`, `Asia/Riyadh` (UTC+3) daily peak scheduler with randomized ±25 min offset, thermal (`>= 42°C`) and low-battery (`<= 15%` unplugged) safety stops, and local + Telegram alerts.
- **UI (`ui/MainActivity.kt`, `ui/LiveStageActivity.kt`)**: Setup checklist, Start Now / Daily Auto-Schedule / Stop Live Now controls, Settings screen, live status card, activity log viewer, and full-screen Saudi Arabic trivia/poll/goal stage (`FLAG_KEEP_SCREEN_ON`).

## Web Version (No Android Restricted Settings)

The `web/` directory is a standalone Arabic RTL web app version of the live stage and control dashboard. It does **not** use Android Accessibility, overlay, battery, or install permissions, because browsers cannot control the TikTok Android app. It provides the interactive Saudi live stage, rotating questions/polls/goals, Arabic browser text-to-speech, offline/AI title generation, local activity logs, Riyadh scheduling, optional browser notifications, optional Telegram alerts, and PWA installation/offline caching.

Run locally with any static file server:

```bash
cd web
python3 -m http.server 8080
```

Then open `http://localhost:8080`. To use it on a phone, host the `web/` directory on any static host (GitHub Pages, Netlify, Cloudflare Pages, or your own HTTPS server) and open that HTTPS URL in the phone browser. The GitHub Actions **Build web app** workflow packages the same files as the `saudi-live-web` artifact.

### حدود نسخة الويب

نسخة الويب لا تستطيع الضغط داخل تطبيق تيك توك أو تشغيل/إيقاف البث نيابة عنك لأن هذا يتطلب Accessibility في أندرويد. هي نسخة كاملة للمسرح والتفاعل والتعليق الصوتي والجدولة والإعدادات والسجلات، وتعمل بجانب البث بدون مشكلة `Controlled by Restricted Setting`.

## Build the APK

### Option 1: GitHub Actions (Recommended — Download `app-debug.apk` Directly)
1. Create a new empty repository on GitHub.
2. Push this project from `C:\Users\Administrator\repos\tiktok-live-autopilot`:
   ```bash
   cd /c/Users/Administrator/repos/tiktok-live-autopilot
   git remote add origin https://github.com/<YOUR_USERNAME>/<YOUR_REPO>.git
   git push -u origin main
   ```
3. Open your GitHub repository → **Actions** → **Build debug APK** → **Artifacts** → download **`app-debug-apk`** and extract `app-debug.apk` on your phone.

### Option 2: Local Gradle Build
Requires JDK 17 and Android SDK (API 35):
```bash
./gradlew assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## User Setup Guide (On Your Android Phone)
1. **Sideload the APK**: Tap `app-debug.apk` and allow installing from your browser/file manager.
2. **Android 13+ "Allow restricted settings"**:
   - Open **Settings → Apps → Saudi Live Autopilot → ⋮ (top-right) → Allow restricted settings**.
3. **Grant Permissions** (via the app's Setup Checklist):
   - **AccessibilityService**: Enable *Saudi Live Autopilot Service*.
   - **Display over other apps**: Enable.
   - **Battery Optimization**: Set to *Unrestricted* / exempt from battery optimization.
   - **Notifications**: Allow.
4. **Configure TTS Audio**:
   - Install/enable **Speech Recognition & Synthesis from Google** and download the **Arabic (Saudi Arabia)** voice pack in Android TTS settings.
5. **First Run**:
   - Log into TikTok manually and ensure your account has TikTok LIVE access enabled.
   - Open **Saudi Live Autopilot → Settings**, enter your LLM API key (optional — offline Saudi Arabic titles and fallback stage work without one), choose your content mode, and tap **Save Settings**.
   - Tap **Start Now** or toggle **Daily Auto-Schedule**.

## Verified Android Capabilities vs. OS/Vendor Limitations
- **Verified Android capabilities**: `AccessibilityService` UI traversal/clicks, `ForegroundService` + partial `WakeLock`, `FLAG_KEEP_SCREEN_ON`, `AlarmManager` scheduling in `Asia/Riyadh`, Room DB history/logs, `TextToSpeech` (`ar-SA`), battery temperature/level monitoring, and Telegram Bot API alerts.
- **OS & vendor limitations**:
  - **`MediaProjection` consent prompt**: Android requires explicit user confirmation for screen capture; newer Android versions reset this per session and block unattended bypasses.
  - **Silent app installation**: Android blocks silent installs without root/device-owner; Play Store installs may still prompt for Play Protect or manual confirmation, in which case the app alerts you and falls back to the built-in Live Stage.
  - **Internal audio routing**: Android restricts internal audio capture of other apps during screen-share; TTS output plays over the media/speaker stream (external mic pickup or supported device audio routing may be needed depending on OEM).
  - **Aggressive OEM background-kill**: Samsung, Xiaomi, Oppo, and Huawei devices may still kill background services unless you also lock the app in Recents and disable OEM-specific battery savers.
