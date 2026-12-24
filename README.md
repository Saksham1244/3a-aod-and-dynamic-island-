# GlyphPulse 3a

**Nothing Phone (3a) Companion App — 36-LED Glyph Battery Controller, Custom AMOLED Always-On Display, Dynamic Island, Nothing/CMF Buds Widget & Charge Planner.**

Built in Kotlin & Jetpack Compose by **Saksham Bhushan Asthana**.

---

## Features

### 1. Nothing Phone (3a) 36-LED Glyph Controller & Studio
- Maps all **36 LEDs** across Phone (3a) zones (**Zone C** 20-LED arc, **Zone A** 11-LED upper arc, **Zone B** 5-LED alert bar) via `app/libs/glyph-matrix-sdk-2.0.aar` (`Glyph.DEVICE_24111`).
- **Triggers:** Plug-in charging animation, shake-to-pulse, flip-to-glyph, continuous rear battery gauge, Quick Settings Tile, and Zone B essential unread reminder pulses.
- **Phone (3a) Hardware Utilities:**
  - **Pocket Guard** (proximity sensor blocks accidental shake/screen wake inside pockets).
  - **Stepless 36-LED Soft Torch** + **Emergency Stuck-LED Reset**.
  - **Zone C Focus Timer** (countdown progress directly along the 20-LED C arc).
  - **Thermal Guard** (overheating alert notification + Glyph pulse above configurable threshold).

### 2. Custom AMOLED Always-On Display (AOD)
- **6 Clock Styles:** `Glyph Orbit Ring`, `Stacked N-OS`, `Dot Horizon`, `Dot-Matrix Digital`, `Dot-Matrix Analog`, and `Minimal Sans`, with 5 accent themes.
- **Display & Battery Protection:** Drops to the panel's lowest supported refresh mode (e.g., **30 Hz** on Phone 3a), AMOLED burn-in pixel shift, proximity pocket blackout, and customizable **Quiet Hours Auto-Off** schedule.
- **Unlock & Power Button Handling:** Optical fingerprint ring handoff (`handoffToFingerprintUnlock()`) and clean power-button sleep dismissal.
- **Distraction-Free Notifications:** `NotificationFilterEngine` filters AOD to **Main Messages Only** (WhatsApp, SMS/Messages, Dialer/Phone, Telegram, Signal, Discord, Slack, Teams, Gmail, Outlook, Calendar, plus custom pinned packages).
- **Charging Telemetry:** Real-time wattage/current classification (`Charging Slowly`, `Fast Charging`, `Charging Rapidly`, `Superfast Charging >= 40W`).

### 3. Nothing Dynamic Island (`DynamicIslandOverlayManager`)
- Uses `DisplayCutout.cutoutPath` to align directly around the Phone (3a) selfie punch-hole lens (`TYPE_ACCESSIBILITY_OVERLAY` with `canRetrieveWindowContent="false"`, plus an automatic `TYPE_APPLICATION_OVERLAY` fallback right below the cutout).
- **Music Controls:** Live track metadata, album art, interactive progress seek bar, Previous / Play-Pause / Next (`MediaController` + `AudioManager` media-key fallback), player app launch, and Media Volume `-` / `+` / Mute.
- **Quick Hardware Hub:** One-tap **Glyph %**, **36-LED Torch**, **25m Focus Timer**, **AOD Now**, **Bluetooth Buds Sync**, and **Notification Peek Banners** for incoming messages.
- Automatically hides on the Lock Screen, during screen-off / custom AOD, and in Landscape mode.

### 4. Phone (3a) + Nothing/CMF Buds Home Widget
- Single `AppWidgetProvider` showing Phone (3a) battery %, dot-matrix bar, charging speed/watts/ETA, and connected Bluetooth devices.
- **Nothing & CMF Buds Split Readout:** Queries Nothing's NT Link RFCOMM SPP protocol (`aeac4a03-dff5-498f-843a-34487cf133eb`, `0x55 0x60` CRC-16/MODBUS framing) to display separate **Left (`L`)**, **Right (`R`)**, and **Charging Case (`CASE`)** battery percentages and charging state directly on the widget, Dashboard, and AOD.

### 5. Smart Charge Planner
- Configure a **70% / 80% / 90%** charge limit cap alert (vibration + Glyph alert) and a target ready time (e.g., 07:00 AM) to schedule plug-in reminders based on remaining capacity and charging rate.

---

## Tech Stack & Project Structure

- **Language & UI:** Kotlin, Jetpack Compose, Material 3, Android AppWidget RemoteViews
- **SDK Targets:** `minSdk = 33`, `targetSdk = 35`, `compileSdk = 36`, Java 17
- **Core Packages:**
  - `com.glyph3a.aod.glyph` — 36-LED layout mapping & Nothing Glyph SDK controller
  - `com.glyph3a.aod.aod` — Fullscreen AMOLED AOD activity, DreamService & refresh-rate helper
  - `com.glyph3a.aod.island` — Dynamic Island state engine & WindowManager overlay controller
  - `com.glyph3a.aod.data` — Battery telemetry, Nothing SPP protocol, notification filter, charge planner & DataStore settings
  - `com.glyph3a.aod.widget` — Phone + Bluetooth & CMF/Nothing buds widget
  - `com.glyph3a.aod.service` — Foreground sensor monitor service, notification/media listener, schedule & reminder receivers

---

## Build & Run

1. Open in Android Studio or build from CLI with JDK 17:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
2. Install onto a connected Nothing Phone (3a):
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. Grant runtime permissions in the **Setup** tab:
   - Display over other apps (for AOD & fallback Dynamic Island)
   - Selfie Camera Island Accessibility Service (optional — wraps the pill directly around the punch-hole above the status bar; reads zero screen content)
   - Notification Access (for Music controls & Main Messages filter)
   - Nearby Devices / Bluetooth (for BT & CMF/Nothing buds battery levels)
   - Battery Optimization Unrestricted (for background sensors & schedule accuracy)

---

## Privacy & Permissions

All processing runs **100% locally on-device** with zero analytics, zero telemetry, and zero network calls (`INTERNET` permission is not even requested in `AndroidManifest.xml`).
