/*
 * Smart LPG Monitor - Merged ESP32 Firmware
 *
 * Combines:
 * - Your hardware pinout (HX711: 32/33, MQ-6 AO: 34, MQ-6 DO: 27, Buzzer: 25,
 *   16x2 Parallel LCD: RS=23, E=22, D4=21, D5=19, D6=18, D7=5)
 * - WiFiManager captive portal ("LPG-Monitor-Setup" at 192.168.4.1)
 * - 60s MQ-6 startup warmup, ZERO_OFFSET_COUNTS, and Root CA TLS verification
 * - Automatic LCD Device-ID pairing (ID: LPG-XXXXXX -> enter in Android app)
 * - Supabase Edge Functions (`esp32-pairing-init`, `esp32-pairing-poll`,
 *   `get-device-config`, `ingest-sensor-reading`) + HTTPS OTA (`HTTPUpdate`)
 */

#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <HTTPClient.h>
#include <HTTPUpdate.h>
#include <ArduinoJson.h>
#include <HX711.h>
#include <LiquidCrystal.h>
#include <WiFiManager.h>
#include <Preferences.h>
#include <esp_system.h>
#include <math.h>

// ==================================================
// 1. PIN CONFIGURATION
// ==================================================

#define HX_DOUT        32
#define HX_SCK         33
#define MQ6_AO         34
#define MQ6_DO         27
#define BUZZER         25
#define PAIR_RESET_PIN 0   // Hold BOOT button 3s to clear pairing & show ID on LCD

// 16x2 Parallel LCD (HD44780 4-bit mode)
#define LCD_RS         23
#define LCD_E          22
#define LCD_D4         21
#define LCD_D5         19
#define LCD_D6         18
#define LCD_D7         5

// ==================================================
// 2. FIRMWARE VERSION (for Supabase OTA updates)
// ==================================================

constexpr const char* FIRMWARE_VERSION = "1.0.0";
constexpr int FIRMWARE_VERSION_CODE    = 1;

// ==================================================
// 3. WIFI MANAGER CONFIGURATION
// ==================================================

WiFiManager wifiManager;

const char* AP_NAME     = "LPG-Monitor-Setup";
const char* AP_PASSWORD = "12345678";

unsigned long wifiDisconnectedSince = 0;
const unsigned long WIFI_RETRY_TIME = 15000;

// ==================================================
// 4. SUPABASE CONFIGURATION
// ==================================================

const char* SUPABASE_URL =
  "https://janqkvfmspazwemoflxz.supabase.co";

const char* SUPABASE_ANON_KEY =
  "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImphbnFrdmZtc3BhendlbW9mbHh6Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTcwMDczMzEsImV4cCI6MjExMjU4MzMzMX0.xYUiCDQcmVqkQ3wnIjNp-gJODtjylb9XALK9LDXLMX4";

// Replace with your verified root CA certificate for strict TLS pinning.
// While left as placeholder, the sketch falls back to setInsecure() for initial setup.
const char* ROOT_CA = R"EOF(
-----BEGIN CERTIFICATE-----
PASTE_VERIFIED_ROOT_CA_HERE
-----END CERTIFICATE-----
)EOF";

// ==================================================
// 5. SENSOR CONFIGURATION
// ==================================================

HX711 scale;
LiquidCrystal lcd(LCD_RS, LCD_E, LCD_D4, LCD_D5, LCD_D6, LCD_D7);
Preferences prefs;

// Replace with your calibrated load-cell values.
float CALIBRATION_FACTOR = 15000.0;
long ZERO_OFFSET_COUNTS  = 0;

// Dynamic cylinder settings synced from Supabase.
float CYLINDER_TARE_KG     = 15.0;
float CYLINDER_CAPACITY_KG = 14.2;
float LOW_GAS_LIMIT        = 20.0;
float CRITICAL_GAS_LIMIT   = 10.0;

// Verify against your MQ-6 module comparator polarity.
const bool MQ6_DO_ACTIVE_LOW = true;
const int MQ6_FAULT_LOW_ADC  = 10;

// Startup stabilization period only (does not replace conditioning).
const unsigned long STARTUP_WAIT = 60000;

// ==================================================
// 6. TIMERS & STATE
// ==================================================

unsigned long lastUpload        = 0;
unsigned long lastConfig        = 0;
unsigned long lastPairingPoll   = 0;
unsigned long resetButtonDownMs = 0;
unsigned long startupTime       = 0;

const unsigned long UPLOAD_INTERVAL       = 10000;
const unsigned long CONFIG_INTERVAL       = 60000;
const unsigned long PAIRING_POLL_INTERVAL = 3000;
const unsigned long RESET_HOLD_MS         = 3000;

String deviceIdentifier;
String deviceToken;
String claimSecret;
bool pairingSessionInitialized = false;

float totalWeight   = 0.0f;
float remainingGas  = 0.0f;
float gasPercentage = 0.0f;
int mq6Analog       = 0;

bool leakage        = false;
bool lowGas         = false;
bool criticalGas    = false;
bool weightFault    = false;
bool sensorFault    = false;
bool cloudConnected = false;

String lastLcdLine1;
String lastLcdLine2;

// ==================================================
// 7. HELPERS & LCD
// ==================================================

void displayMessage(const String& line1, const String& line2) {
  String l1 = line1.substring(0, 16);
  String l2 = line2.substring(0, 16);
  if (l1 == lastLcdLine1 && l2 == lastLcdLine2) return;

  lastLcdLine1 = l1;
  lastLcdLine2 = l2;

  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print(l1);
  lcd.setCursor(0, 1);
  lcd.print(l2);
}

String buildHardwareDeviceId() {
  uint64_t mac = ESP.getEfuseMac();
  uint32_t suffix = (uint32_t)(mac & 0xFFFFFFULL);
  char buf[16];
  snprintf(buf, sizeof(buf), "LPG-%06X", suffix);
  return String(buf);
}

String generateClaimSecret() {
  char buf[33];
  for (int i = 0; i < 4; i++) {
    uint32_t r = esp_random();
    snprintf(&buf[i * 8], 9, "%08X", r);
  }
  buf[32] = '\0';
  return String(buf);
}

void enterPairingMode(bool clearStoredToken) {
  if (clearStoredToken) {
    prefs.remove("device_token");
  }
  deviceToken = "";
  claimSecret = generateClaimSecret();
  pairingSessionInitialized = false;
  lastPairingPoll = 0;
  Serial.println("Entered LCD pairing mode. Device ID: " + deviceIdentifier);
  displayMessage("ID: " + deviceIdentifier, "ENTER ID IN APP");
}

void checkResetButtonHold() {
  if (digitalRead(PAIR_RESET_PIN) == LOW) {
    if (resetButtonDownMs == 0) {
      resetButtonDownMs = millis();
    } else if (millis() - resetButtonDownMs >= RESET_HOLD_MS) {
      resetButtonDownMs = 0;
      enterPairingMode(true);
      delay(400);
    }
  } else {
    resetButtonDownMs = 0;
  }
}

void configureTls(WiFiClientSecure& client) {
  if (strstr(ROOT_CA, "PASTE_VERIFIED_ROOT_CA_HERE") == nullptr) {
    client.setCACert(ROOT_CA);
  } else {
    client.setInsecure();
  }
}

// ==================================================
// 8. WIFI MANAGER
// ==================================================

void connectWiFi() {
  WiFi.mode(WIFI_STA);

  wifiManager.setConfigPortalBlocking(false);
  wifiManager.setConfigPortalTimeout(0);
  wifiManager.setConnectTimeout(20);

  Serial.println("\nStarting WiFi Manager...");
  bool connected = wifiManager.autoConnect(AP_NAME, AP_PASSWORD);

  if (connected) {
    Serial.println("WiFi Connected! SSID: " + WiFi.SSID());
    Serial.print("IP Address: ");
    Serial.println(WiFi.localIP());
  } else {
    Serial.println("WiFi not connected. Setup hotspot active: " + String(AP_NAME));
    Serial.println("Open http://192.168.4.1");
  }

  cloudConnected = (WiFi.status() == WL_CONNECTED);
}

// ==================================================
// 9. SENSORS
// ==================================================

void readWeight() {
  if (!scale.wait_ready_timeout(250)) {
    weightFault = true;
    return;
  }

  float measured = scale.get_units(5);
  if (!isfinite(measured) || measured < -1.0f || measured > 55.0f) {
    weightFault = true;
    return;
  }

  weightFault = false;
  totalWeight = max(0.0f, measured);

  remainingGas = totalWeight - CYLINDER_TARE_KG;
  if (remainingGas < 0.0f) remainingGas = 0.0f;
  if (remainingGas > CYLINDER_CAPACITY_KG) remainingGas = CYLINDER_CAPACITY_KG;

  gasPercentage = (CYLINDER_CAPACITY_KG > 0.0f)
    ? constrain((remainingGas / CYLINDER_CAPACITY_KG) * 100.0f, 0.0f, 100.0f)
    : 0.0f;

  lowGas = (gasPercentage <= LOW_GAS_LIMIT);
  criticalGas = (gasPercentage <= CRITICAL_GAS_LIMIT);
}

void readMQ6() {
  long sum = 0;
  for (int i = 0; i < 10; i++) {
    sum += analogRead(MQ6_AO);
    delay(2);
  }
  mq6Analog = sum / 10;

  bool warmingUp = (millis() - startupTime < STARTUP_WAIT);
  bool mq6Fault = (mq6Analog <= MQ6_FAULT_LOW_ADC);
  sensorFault = weightFault || mq6Fault;

  if (warmingUp || mq6Fault) {
    leakage = false;
    return;
  }

  int digitalValue = digitalRead(MQ6_DO);
  leakage = MQ6_DO_ACTIVE_LOW ? (digitalValue == LOW) : (digitalValue == HIGH);
}

// ==================================================
// 10. LOCAL ALERT & LCD DISPLAY
// ==================================================

void handleLocalAlerts(bool isPairingMode) {
  if (leakage) {
    digitalWrite(BUZZER, HIGH);
    displayMessage("GAS LEAK ALERT!", "LEAVE AREA");
    return;
  }

  digitalWrite(BUZZER, LOW);

  if (isPairingMode) {
    if (WiFi.status() != WL_CONNECTED) {
      displayMessage("ID: " + deviceIdentifier, "WIFI:192.168.4.1");
    } else {
      displayMessage("ID: " + deviceIdentifier, "ENTER ID IN APP");
    }
    return;
  }

  if (millis() - startupTime < STARTUP_WAIT) {
    displayMessage("MQ6 STARTUP", "WARMING UP");
    return;
  }

  if (weightFault) {
    displayMessage("WEIGHT SENSOR", "CHECK SENSOR");
  } else if (mq6Analog <= MQ6_FAULT_LOW_ADC) {
    displayMessage("MQ6 SENSOR", "CHECK SENSOR");
  } else if (criticalGas) {
    displayMessage("CRITICAL GAS!", String(gasPercentage, 1) + "% LEFT");
  } else if (lowGas) {
    displayMessage("LOW GAS WARNING", String(gasPercentage, 1) + "% LEFT");
  } else {
    displayMessage("LPG REMAINING", String(gasPercentage, 1) + "% LEFT");
  }
}

// ==================================================
// 11. CLOUD REQUEST HELPER
// ==================================================

bool beginCloudRequest(
  HTTPClient& http,
  WiFiClientSecure& client,
  const String& path,
  bool includeDeviceAuth
) {
  if (WiFi.status() != WL_CONNECTED) return false;

  configureTls(client);
  http.setConnectTimeout(3000);
  http.setTimeout(4000);

  String url = String(SUPABASE_URL) + "/functions/v1" + path;
  if (!http.begin(client, url)) return false;

  http.addHeader("Content-Type", "application/json");
  if (strstr(SUPABASE_ANON_KEY, "YOUR_SUPABASE") == nullptr) {
    http.addHeader("apikey", SUPABASE_ANON_KEY);
  }

  if (includeDeviceAuth) {
    http.addHeader("x-device-token", deviceToken);
    http.addHeader("x-device-id", deviceIdentifier);
  }

  return true;
}

// ==================================================
// 12. LCD PAIRING SESSION
// ==================================================

bool initPairingSession() {
  WiFiClientSecure client;
  HTTPClient http;

  if (!beginCloudRequest(http, client, "/esp32-pairing-init", false)) {
    return false;
  }

  JsonDocument doc;
  doc["device_identifier"] = deviceIdentifier;
  doc["claim_secret"] = claimSecret;

  String payload;
  serializeJson(doc, payload);

  int code = http.POST(payload);
  http.end();
  return (code == 200 || code == 201);
}

void pollPairingStatus() {
  if (WiFi.status() != WL_CONNECTED) return;

  if (!pairingSessionInitialized) {
    pairingSessionInitialized = initPairingSession();
    if (!pairingSessionInitialized) return;
  }

  WiFiClientSecure client;
  HTTPClient http;
  if (!beginCloudRequest(http, client, "/esp32-pairing-poll", false)) {
    return;
  }

  JsonDocument doc;
  doc["device_identifier"] = deviceIdentifier;
  doc["claim_secret"] = claimSecret;

  String payload;
  serializeJson(doc, payload);

  int code = http.POST(payload);
  if (code == 200) {
    JsonDocument resp;
    if (!deserializeJson(resp, http.getString())) {
      const char* status = resp["status"] | "";
      const char* token  = resp["device_token"] | "";
      if (String(status) == "paired" && String(token).length() >= 16) {
        deviceToken = String(token);
        prefs.putString("device_token", deviceToken);
        pairingSessionInitialized = false;
        displayMessage("PAIRED!", "SYNCING CONFIG..");
        http.end();
        syncSettings();
        return;
      }
    }
  } else if (code == 410 || code == 404) {
    claimSecret = generateClaimSecret();
    pairingSessionInitialized = false;
  }
  http.end();
}

// ==================================================
// 13. OTA FIRMWARE UPDATE (SUPABASE STORAGE)
// ==================================================

void performOtaUpdate(const String& downloadUrl, const String& newVersionName) {
  if (WiFi.status() != WL_CONNECTED || downloadUrl.isEmpty()) return;

  displayMessage("OTA UPDATE...", "v" + newVersionName);
  digitalWrite(BUZZER, LOW);

  WiFiClientSecure otaClient;
  configureTls(otaClient);
  httpUpdate.rebootOnUpdate(true);

  t_httpUpdate_return ret = httpUpdate.update(otaClient, downloadUrl);
  if (ret == HTTP_UPDATE_FAILED) {
    Serial.printf("OTA failed (%d): %s\n",
                  httpUpdate.getLastError(),
                  httpUpdate.getLastErrorString().c_str());
    displayMessage("OTA FAILED", "CONTINUING...");
    delay(1500);
  }
}

// ==================================================
// 14. GET CYLINDER SETTINGS & CHECK OTA
// ==================================================

void syncSettings() {
  if (WiFi.status() != WL_CONNECTED || deviceToken.isEmpty()) return;

  WiFiClientSecure client;
  HTTPClient http;
  if (!beginCloudRequest(http, client, "/get-device-config", true)) {
    return;
  }

  http.addHeader("x-firmware-version", FIRMWARE_VERSION);
  http.addHeader("x-firmware-code", String(FIRMWARE_VERSION_CODE));

  int code = http.GET();
  if (code == 200) {
    JsonDocument doc;
    if (!deserializeJson(doc, http.getString())) {
      float capacity = doc["cylinder_capacity_kg"] | 0.0f;
      float tare     = doc["tare_weight_kg"] | -1.0f;
      float lowPct   = doc["low_gas_threshold"] | LOW_GAS_LIMIT;
      float critPct  = doc["critical_gas_threshold"] | CRITICAL_GAS_LIMIT;

      if (capacity > 0.0f && capacity <= 250.0f && tare >= 0.0f && tare <= 150.0f) {
        CYLINDER_CAPACITY_KG = capacity;
        CYLINDER_TARE_KG     = tare;
        LOW_GAS_LIMIT        = lowPct;
        CRITICAL_GAS_LIMIT   = critPct;
        Serial.println("Settings synchronized from Supabase");
      }

      JsonObject fw = doc["firmware_update"];
      if (!fw.isNull()) {
        int newFwCode     = fw["version_code"] | 0;
        String newFwName  = fw["version_name"] | "";
        String newFwUrl   = fw["download_url"] | "";
        if (newFwCode > FIRMWARE_VERSION_CODE && newFwUrl.startsWith("https://")) {
          http.end();
          performOtaUpdate(newFwUrl, newFwName);
          return;
        }
      }
    }
  } else if (code == 401) {
    http.end();
    enterPairingMode(true);
    return;
  } else {
    Serial.printf("Configuration sync error: %d\n", code);
  }

  http.end();
}

// ==================================================
// 15. UPLOAD SENSOR READINGS
// ==================================================

void uploadReadings() {
  if (WiFi.status() != WL_CONNECTED || deviceToken.isEmpty()) return;

  WiFiClientSecure client;
  HTTPClient http;
  if (!beginCloudRequest(http, client, "/ingest-sensor-reading", true)) {
    return;
  }

  JsonDocument doc;
  doc["total_weight_kg"]  = totalWeight;
  doc["mq6_adc"]          = mq6Analog;
  doc["leakage_detected"] = leakage;
  doc["sensor_fault"]     = sensorFault;

  String payload;
  serializeJson(doc, payload);

  int code = http.POST(payload);
  if (code == 201) {
    JsonDocument resp;
    if (!deserializeJson(resp, http.getString())) {
      JsonObject cfg = resp["config"];
      if (!cfg.isNull()) {
        CYLINDER_CAPACITY_KG = cfg["cylinder_capacity_kg"] | CYLINDER_CAPACITY_KG;
        CYLINDER_TARE_KG     = cfg["tare_weight_kg"] | CYLINDER_TARE_KG;
        LOW_GAS_LIMIT        = cfg["low_gas_threshold"] | LOW_GAS_LIMIT;
        CRITICAL_GAS_LIMIT   = cfg["critical_gas_threshold"] | CRITICAL_GAS_LIMIT;
      }
    }
  } else if (code == 401) {
    http.end();
    enterPairingMode(true);
    return;
  } else {
    Serial.printf("Upload error response: %d\n", code);
  }

  http.end();
}

// ==================================================
// 16. SETUP
// ==================================================

void setup() {
  Serial.begin(115200);

  pinMode(BUZZER, OUTPUT);
  pinMode(MQ6_DO, INPUT);
  pinMode(PAIR_RESET_PIN, INPUT_PULLUP);
  digitalWrite(BUZZER, LOW);

  analogReadResolution(12);
  analogSetPinAttenuation(MQ6_AO, ADC_11db);

  lcd.begin(16, 2);

  deviceIdentifier = buildHardwareDeviceId();
  prefs.begin("smart_lpg", false);
  deviceToken = prefs.getString("device_token", "");

  if (deviceToken.isEmpty()) {
    enterPairingMode(false);
  } else {
    displayMessage("SMART LPG", "ID: " + deviceIdentifier);
  }

  scale.begin(HX_DOUT, HX_SCK);
  scale.set_scale(CALIBRATION_FACTOR);
  scale.set_offset(ZERO_OFFSET_COUNTS);

  startupTime = millis();
  connectWiFi();

  if (cloudConnected && !deviceToken.isEmpty()) {
    syncSettings();
  }
}

// ==================================================
// 17. MAIN LOOP
// ==================================================

void loop() {
  unsigned long now = millis();

  checkResetButtonHold();
  wifiManager.process();

  bool isPairingMode = deviceToken.isEmpty();

  readWeight();
  readMQ6();
  handleLocalAlerts(isPairingMode);

  cloudConnected = (WiFi.status() == WL_CONNECTED);

  if (cloudConnected) {
    wifiDisconnectedSince = 0;
  } else {
    if (wifiDisconnectedSince == 0) {
      wifiDisconnectedSince = now;
    }
    if (!wifiManager.getConfigPortalActive() &&
        now - wifiDisconnectedSince >= WIFI_RETRY_TIME) {
      Serial.println("WiFi lost. Starting setup portal: " + String(AP_NAME));
      wifiManager.startConfigPortal(AP_NAME, AP_PASSWORD);
    }
  }

  if (isPairingMode) {
    if (cloudConnected && now - lastPairingPoll >= PAIRING_POLL_INTERVAL) {
      lastPairingPoll = now;
      pollPairingStatus();
    }
    delay(200);
    return;
  }

  if (cloudConnected && now - lastConfig >= CONFIG_INTERVAL) {
    lastConfig = now;
    syncSettings();
  }

  if (cloudConnected && (leakage || (now - lastUpload >= UPLOAD_INTERVAL))) {
    lastUpload = now;
    uploadReadings();
  }

  delay(200);
}
