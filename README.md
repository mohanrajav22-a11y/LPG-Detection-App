# Smart LPG Monitor

Production-structured native Android application (Kotlin + Jetpack Compose + Material 3 + MVVM) integrated with **Supabase** (Auth, PostgreSQL with RLS, Realtime, Edge Functions), **Firebase Cloud Messaging (FCM)**, and an **ESP32** IoT LPG monitoring unit.

---

## 1. Architecture & Project Structure

- `app/` — Native Android application (`com.smartlpg.monitor`)
  - `core/config/` — BuildConfig-backed configuration (`AppConfig.kt`)
  - `core/di/` — Dependency container (`AppContainer.kt`)
  - `core/network/` — Live connectivity observer (`NetworkMonitor.kt`)
  - `core/preferences/` — Non-sensitive DataStore preferences (`UserPreferencesDataStore.kt`)
  - `core/supabase/` — Supabase client initialization (`SupabaseClientProvider.kt`)
  - `core/util/` — `GasCalculations.kt`, `ConsumptionEstimator.kt`, `DateTimeUtils.kt`, `ValidationUtils.kt`
  - `data/model/` — Serializable Supabase table models
  - `data/repository/` — `AuthenticationRepository`, `DeviceRepository`, `SensorRepository`, `AlertRepository`, `SupportRepository`
  - `notifications/` — `SmartLpgMessagingService.kt`, `NotificationHelper.kt`
  - `ui/screens/` — Login, Registration, Home Dashboard, Cylinder Settings, Alerts, History Charts, Profile & Settings, Customer Support
- `supabase/`
  - `config.toml` — Supabase project settings (`enable_confirmations = false`)
  - `migrations/` — `20261211000001_initial_schema.sql` (core tables & RLS), `20261211000002_device_pairing.sql` (LCD Device ID pairing table), and `20261211000003_app_and_firmware_updates.sql` (Android `app_releases`, ESP32 `firmware_releases`, and Storage buckets)
  - `functions/` — Secure Edge Functions:
    - `esp32-pairing-init` & `esp32-pairing-poll` — ESP32 LCD Device-ID pairing session & one-time token handoff
    - `pair-device` — Pairs a user account with the ESP32 using the Device ID shown on its 16×2 LCD
    - `register-device` — Direct registration issuing a one-time device token and storing its SHA-256 hash
    - `rotate-device-token` — Revokes previous token and issues a new token
    - `get-device-config` — Authenticated ESP32 config endpoint
    - `update-device-config` — Owner-only cylinder/tare update + latest reading recalculation
    - `ingest-sensor-reading` — Validated ESP32 telemetry ingestion, deduplicated alerts, and FCM HTTP v1 push dispatch
    - `check-offline-devices` — Scheduled offline detector & FCM notifier
- `esp32/smart_lpg_monitor/smart_lpg_monitor.ino` — ESP32 firmware with MQ-6, 50 kg load cell + HX711, 16x2 I2C LCD, and independent local buzzer alarm

---

## 2. Supabase Backend Setup

1. Create a Supabase project and link the CLI:
   ```bash
   supabase login
   supabase link --project-ref YOUR_PROJECT_REF
   ```
2. Disable email confirmation in **Supabase Dashboard -> Authentication -> Providers -> Email -> Confirm email = OFF** (also reflected in `supabase/config.toml`).
3. Apply the database migration:
   ```bash
   supabase db push --remote --yes
   ```
4. Configure Edge Function secrets (server-side only):
   ```bash
   supabase secrets set FIREBASE_SERVICE_ACCOUNT_JSON='{"type":"service_account",...}'
   supabase secrets set CRON_SECRET='your-random-cron-secret'
   ```
5. Deploy all Edge Functions:
   ```bash
   supabase functions deploy pair-device --yes
   supabase functions deploy register-device --yes
   supabase functions deploy rotate-device-token --yes
   supabase functions deploy update-device-config --yes
   supabase functions deploy esp32-pairing-init --no-verify-jwt --yes
   supabase functions deploy esp32-pairing-poll --no-verify-jwt --yes
   supabase functions deploy get-device-config --no-verify-jwt --yes
   supabase functions deploy ingest-sensor-reading --no-verify-jwt --yes
   supabase functions deploy check-offline-devices --no-verify-jwt --yes
   ```
6. Schedule `check-offline-devices` every 1 minute (using Supabase Scheduled Functions / `pg_cron` calling the function with header `x-cron-secret`).

---

## 3. Android Configuration & Build

1. Copy `local.properties.example` to `local.properties` and set:
   ```properties
   sdk.dir=C:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
   SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co
   SUPABASE_ANON_KEY=YOUR_SUPABASE_ANON_KEY
   SUPPORT_EMAIL=support@yourcompany.com
   SUPPORT_COMPANY_NAME=Smart LPG Monitor
   ```
   > Never place the Supabase `service_role` key in `local.properties` or anywhere in the Android app.
2. For Firebase Cloud Messaging push notifications, download `google-services.json` from Firebase Console (package `com.smartlpg.monitor`) and place it at `app/google-services.json` (see `app/google-services.json.template`).
3. Build Debug APK and run unit tests:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
   The compiled APK will be generated at:
   `app/build/outputs/apk/debug/app-debug.apk`

---

## 4. Publishing Future Android & ESP32 Updates via Supabase

### Android App Updates (`app_releases` + `app-updates` Storage Bucket)
1. Increment `versionCode` and `versionName` in `app/build.gradle.kts` and build your signed release APK (`./gradlew assembleRelease`).
2. Upload the APK to Supabase Storage bucket `app-updates` (e.g., `smart-lpg-v1.1.0.apk`).
3. Insert a new active row in `public.app_releases`:
   ```sql
   INSERT INTO public.app_releases (
     platform, latest_version_code, latest_version_name,
     min_supported_version_code, is_mandatory, release_notes, download_url
   ) VALUES (
     'android', 2, '1.1.0', 1, false,
     'Improved chart zoom and calibration diagnostics.',
     'https://YOUR_PROJECT_REF.supabase.co/storage/v1/object/public/app-updates/smart-lpg-v1.1.0.apk'
   );
   ```
   - Users are notified automatically on app launch or when tapping **Settings → App Updates → Check for Updates**.
   - Setting `is_mandatory = true` or bumping `min_supported_version_code` above an older app's `versionCode` enforces a mandatory update dialog.

### ESP32 Firmware OTA Updates (`firmware_releases` + `firmware-updates` Storage Bucket)
1. Increment `FIRMWARE_VERSION` and `FIRMWARE_VERSION_CODE` in `esp32/smart_lpg_monitor/smart_lpg_monitor.ino` and export the compiled `.bin` from Arduino IDE (`Sketch → Export Compiled Binary`).
2. Upload the `.bin` to Supabase Storage bucket `firmware-updates`.
3. Insert a new active row in `public.firmware_releases`:
   ```sql
   INSERT INTO public.firmware_releases (version_code, version_name, download_url, release_notes)
   VALUES (
     2, '1.1.0',
     'https://YOUR_PROJECT_REF.supabase.co/storage/v1/object/public/firmware-updates/smart_lpg_v1.1.0.bin',
     'Improved HX711 noise filtering.'
   );
   ```
   - On its next config sync (`get-device-config`), the ESP32 automatically downloads and flashes the `.bin` over HTTPS and reboots.

---

## 5. ESP32 Hardware Component Connections

All pins below match `esp32/smart_lpg_monitor/smart_lpg_monitor.ino`.

### ESP32 Pin Mapping

| Component | Module Pin | ESP32 Pin | Notes |
|---|---|---|---|
| **HX711 Amplifier** | `VCC` | `3.3V` | Keep `DOUT`/`SCK` at 3.3V logic |
| | `GND` | `GND` | Common ground |
| | `DT` (`DOUT`) | `GPIO 32` | `HX_DOUT` |
| | `SCK` | `GPIO 33` | `HX_SCK` |
| **MQ-6 LPG Sensor** | `VCC` | `5V` (`VIN`) | Heater requires 5V |
| | `GND` | `GND` | Common ground |
| | `AO` (Analog) | `GPIO 34` | `MQ6_AO` — use `10kΩ` + `20kΩ` voltage divider (≤ 3.3V) |
| | `DO` (Digital) | `GPIO 27` | `MQ6_DO` — use `10kΩ` + `20kΩ` voltage divider (≤ 3.3V) |
| **16×2 Parallel LCD (HD44780)** | `VSS` | `GND` | Ground |
| | `VDD` | `VIN` (`5V`) | 5V LCD power |
| | `VO` | `10kΩ` pot wiper *(or `1kΩ–2kΩ` to `GND`)* | Contrast adjustment |
| | `RS` | `D23` (`GPIO 23`) | `LCD_RS` |
| | `RW` | `GND` | Write mode |
| | `E` | `D22` (`GPIO 22`) | `LCD_E` |
| | `D0`–`D3` | *Unconnected* | Unused in 4-bit mode |
| | `D4` | `D21` (`GPIO 21`) | `LCD_D4` |
| | `D5` | `D19` (`GPIO 19`) | `LCD_D5` |
| | `D6` | `D18` (`GPIO 18`) | `LCD_D6` |
| | `D7` | `D5` (`GPIO 5`) | `LCD_D7` |
| | `A` | `VIN` (`5V` via `220Ω` resistor) | Backlight `+` |
| | `K` | `GND` | Backlight `-` |
| **Active Buzzer** | `+` (Positive) | `GPIO 25` | `BUZZER` (3.3V buzzer, or NPN transistor if 5V) |
| | `-` (Negative) | `GND` | Common ground |
| **Pairing Reset** | Onboard `BOOT` | `GPIO 0` | Hold 3s to clear pairing token & re-enter LCD pairing |

### 50 kg Load Cell → HX711 Wiring

- **Single 4-wire 50 kg Load Cell:** Red → `E+`, Black → `E-`, White → `A-`, Green → `A+`.
- **Four 3-wire 50 kg Half-Bridge Load Cells (Wheatstone Bridge):**
  - Top-Left Red → `E+`, Bottom-Right Red → `E-`
  - Top-Right Red → `A+`, Bottom-Left Red → `A-`
  - Join Top-Left Black ↔ Top-Right Black, Top-Left White ↔ Bottom-Left White, Bottom-Left Black ↔ Bottom-Right Black, Top-Right White ↔ Bottom-Right White.

### Hardware Safety & Setup Notes

- **5V → 3.3V Protection:** ESP32 GPIOs are **not 5V tolerant**. Add a resistive divider (`MQ6 pin → 10 kΩ → GPIO → 20 kΩ → GND`) on `MQ6_AO` (`GPIO 34`) and `MQ6_DO` (`GPIO 27`).
- **Power Supply:** Use a stable **5V / 2A** supply to support MQ-6 heating (`~150 mA`), LCD backlight, and ESP32 Wi-Fi peaks (`~400–500 mA`).
- **Wi-Fi Setup Portal:** On first power-up (or after 15s offline), connect to hotspot **`LPG-Monitor-Setup`** (password `ChangeThis123`) and open `http://192.168.4.1` to configure Wi-Fi.
- **LCD Pairing:** Once Wi-Fi connects, read the `ID: LPG-XXXXXX` shown on the LCD and enter that exact ID in the Android app under **Pair ESP32 Device**.
provide update guide
step 1 : increase the version code and  Version name in the build_gradle.kts
step 2 : upload the release apk to supabase storage bucket app-updates
step 3 : update the app_releases table with the new version code for that INSERT INTO public.app_releases (
  platform,
  latest_version_code,
  latest_version_name,
  min_supported_version_code,
  is_mandatory,
  release_notes,
  download_url,
  is_active
) VALUES (
  'android',
  2,
  '1.1.0',
  1,
  false,
  'Describe your changes here',
  'PASTE_PUBLIC_APK_URL_FROM_APP_UPDATES_BUCKET',
  true
);