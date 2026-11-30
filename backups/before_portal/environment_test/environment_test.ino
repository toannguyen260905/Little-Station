#include <Wire.h>
#include <DHT.h>
#include <LiquidCrystal_I2C.h>
#include <WiFi.h>
#include <WebServer.h>
#include <Preferences.h>
#include <time.h>
#include "lunar_calendar.h"
#include "weather.h"

WebServer setupServer(80);
Preferences settings;
bool setupAP = false, wifiWasConnected = false;
bool connectPending = false;
String pendingSsid, pendingPassword;
unsigned long connectRequestedAt = 0;
bool longTouchHandled = false;
unsigned long touchStartedAt = 0;
int lunarDateKey = -1;
LunarDate lunarToday{0, 0, 0, false};

void startSetupAP() {
  if (setupAP) return;
  WiFi.mode(WIFI_AP_STA);
  if (WiFi.softAP("IOT-CALENDAR", "lichviet123")) {
    setupAP = true;
    Serial.println("WiFi setup: IOT-CALENDAR / http://192.168.4.1");
  }
}

void beginNetwork() {
  settings.begin("calendar", false);
  WiFi.mode(WIFI_STA);
  WiFi.setAutoReconnect(true);
  String ssid = settings.getString("ssid", "");
  String password = settings.getString("password", "");
  if (ssid.length()) WiFi.begin(ssid.c_str(), password.c_str());
  else startSetupAP();
  setupServer.on("/", HTTP_GET, []() {
    setupServer.send(200, "text/html; charset=utf-8", R"HTML(
<!doctype html><html lang="vi"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Cài Wi-Fi đồng hồ</title><body style="font:18px sans-serif;max-width:440px;margin:40px auto;padding:20px">
<h2>Kết nối Wi-Fi cho đồng hồ</h2><p>Nhập mạng Wi-Fi 2,4 GHz có Internet.</p>
<form method="post" action="/save"><label>Tên Wi-Fi<br><input name="ssid" maxlength="32" required style="width:95%;padding:10px"></label><br><br>
<label>Mật khẩu<br><input type="password" name="password" maxlength="63" style="width:95%;padding:10px"></label><br><br>
<button style="padding:12px">Lưu và kết nối</button></form><p>Sau khi kết nối, đồng hồ sẽ tự lấy giờ Việt Nam.</p></body></html>
)HTML");
  });
  setupServer.on("/save", HTTP_POST, []() {
    String ssid = setupServer.arg("ssid");
    String password = setupServer.arg("password");
    if (ssid.length() == 0 || ssid.length() > 32 || password.length() > 63 ||
        (password.length() > 0 && password.length() < 8)) {
      setupServer.send(400, "text/plain; charset=utf-8", "Kiểm tra tên Wi-Fi và mật khẩu (8–63 ký tự, hoặc để trống nếu mạng mở).");
      return;
    }
    // Do not print credentials to Serial or return them in the response.
    settings.putString("ssid", ssid);
    settings.putString("password", password);
    pendingSsid = ssid;
    pendingPassword = password;
    connectPending = true;
    connectRequestedAt = millis();
    setupServer.send(200, "text/html; charset=utf-8", "<meta charset='utf-8'><p>Đã lưu. Chờ khoảng 30 giây và xem màn hình LCD. Nếu chưa có giờ, kết nối lại IOT-CALENDAR để kiểm tra tên mạng và mật khẩu.</p>");
  });
  setupServer.begin();
}

constexpr uint8_t DHT_PIN = 4;
constexpr uint8_t SDA_PIN = 8;
constexpr uint8_t SCL_PIN = 9;
constexpr uint8_t TOUCH_PIN = 6;
uint8_t page = 0;
unsigned long lastReadAt = 0, lastDisplayAt = 0;
portMUX_TYPE touchMux = portMUX_INITIALIZER_UNLOCKED;
volatile bool touchPending = false;
volatile uint32_t touchEdgeUs = 0;
uint32_t lastAcceptedTouchUs = 0;
unsigned long lastTouchAt = 0;
char lcdShadow[2][16] = {};
unsigned long lastLcdRetryAt = 0;
float humidity = NAN, temperature = NAN;
bool displayDirty = true;
// Blue sensor in the supplied photo appears to be a DHT11.
DHT dht(DHT_PIN, DHT11);
LiquidCrystal_I2C *lcd = nullptr;

void ARDUINO_ISR_ATTR onTouchRise() {
  uint32_t at = micros();
  portENTER_CRITICAL_ISR(&touchMux);
  touchEdgeUs = at;
  touchPending = true;
  portEXIT_CRITICAL_ISR(&touchMux);
}

void loadWeatherIcons() {
  if (!lcd) return;
  memset(lcdShadow, 0, sizeof(lcdShadow));
  uint8_t icons[7][8] = {
    {4, 21, 14, 31, 14, 21, 4, 0},
    {0, 0, 6, 9, 17, 31, 0, 0},
    {0, 6, 9, 17, 31, 0, 10, 20},
    {6, 9, 17, 31, 4, 12, 6, 4},
    {0, 14, 0, 31, 0, 14, 0, 0},
    {4, 21, 14, 31, 14, 21, 4, 0},
    {6, 12, 24, 24, 25, 15, 6, 0}
  };
  for (uint8_t i = 0; i < 7; ++i) lcd->createChar(i + 1, icons[i]);
}

void printLine(uint8_t row, const char *text) {
  if (!lcd) return;
  char padded[17];
  snprintf(padded, sizeof(padded), "%-16.16s", text);
  // Write only changed contiguous spans; avoid blanking/redrawing the display.
  uint8_t col = 0;
  while (col < 16) {
    if (lcdShadow[row][col] == padded[col]) { ++col; continue; }
    lcd->setCursor(col, row);
    do {
      lcd->write((uint8_t)padded[col]);
      lcdShadow[row][col] = padded[col];
      ++col;
    } while (col < 16 && lcdShadow[row][col] != padded[col]);
  }
}

void showWeatherPage(int forecastIndex) {
  static WeatherData snapshot;
  if (weatherMutex && xSemaphoreTake(weatherMutex, pdMS_TO_TICKS(5)) == pdTRUE) {
    snapshot = weatherData;
    xSemaphoreGive(weatherMutex);
  }
  if (!snapshot.valid) {
    printLine(0, "Quy Nhon Nam");
    printLine(1, WiFi.status() != WL_CONNECTED ? "Cho WiFi..." :
                  (time(nullptr) < 1704067200 ? "Cho dong bo gio" : "Dang tai tiet..."));
    return;
  }
  bool old = !snapshot.lastAttemptOK || millis() - snapshot.receivedMs > 30UL * 60 * 1000 ||
             time(nullptr) - snapshot.observedAt > 2 * 3600;
  char line[32];
  int code = snapshot.code;
  bool day = snapshot.day;
  if (forecastIndex < 0) {
    snprintf(line, sizeof(line), "QN Nam %4.1fC%s", snapshot.temp, old ? " *" : "");
    printLine(0, line);
    snprintf(line, sizeof(line), "%c %-5s Am:%d%%", weatherIcon(code, day),
             weatherLabel(code, day), snapshot.humidity);
    printLine(1, line);
  } else {
    int first = 0;
    time_t now = time(nullptr);
    while (first < snapshot.count && snapshot.hours[first].at <= now) ++first;
    int index = first + forecastIndex;
    if (index >= snapshot.count) {
      printLine(0, "Du bao da cu");
      printLine(1, "Cho cap nhat...");
      return;
    }
    HourWeather &hour = snapshot.hours[index];
    struct tm local;
    localtime_r(&hour.at, &local);
    snprintf(line, sizeof(line), "%02d/%02d %02dh %4.1fC%s", local.tm_mday, local.tm_mon + 1,
             local.tm_hour, hour.temp, old ? "*" : "");
    printLine(0, line);
    char rain[8];
    if (hour.rain < 0) snprintf(rain, sizeof(rain), "--");
    else snprintf(rain, sizeof(rain), "%d%%", hour.rain);
    snprintf(line, sizeof(line), "%c %-5s Mua:%s", weatherIcon(hour.code, hour.day),
             weatherLabel(hour.code, hour.day), rain);
    printLine(1, line);
  }
}

void showPage() {
  char line[32];
  if (page == 0) {
    time_t epoch = time(nullptr);
    struct tm local;
    if (epoch < 1704067200 || !localtime_r(&epoch, &local)) {
      if (setupAP) {
        printLine(0, "AP:IOT-CALENDAR");
        printLine(1, "192.168.4.1");
      } else {
        printLine(0, "Dang lay gio...");
        printLine(1, WiFi.status() == WL_CONNECTED ? "Cho Internet/NTP" : "Dang noi WiFi");
      }
      return;
    }
    int key = (local.tm_year + 1900) * 10000 + (local.tm_mon + 1) * 100 + local.tm_mday;
    if (key != lunarDateKey) {
      lunarToday = convertSolar2Lunar(local.tm_mday, local.tm_mon + 1, local.tm_year + 1900, 7.0);
      lunarDateKey = key;
      Serial.printf("Calendar: %02d/%02d/%04d | Lunar: %02d/%02d/%04d%s\n", local.tm_mday,
                    local.tm_mon + 1, local.tm_year + 1900, lunarToday.day,
                    lunarToday.month, lunarToday.year, lunarToday.leap ? " leap" : "");
    }
    snprintf(line, sizeof(line), "%02d:%02d %02d/%02d/%02d", local.tm_hour, local.tm_min,
             local.tm_mday, local.tm_mon + 1, (local.tm_year + 1900) % 100);
    printLine(0, line);
    snprintf(line, sizeof(line), "Am:%02d/%02d/%04d%s", lunarToday.day,
             lunarToday.month, lunarToday.year, lunarToday.leap ? " N" : "");
    printLine(1, line);
  } else if (page >= 1 && page <= 7) {
    showWeatherPage(page == 1 ? -1 : page - 2);
  } else if (page == 8) {
    if (isnan(temperature) || isnan(humidity)) {
      printLine(0, "DHT11: LOI");
      printLine(1, "Kiem tra day");
    } else {
      snprintf(line, sizeof(line), "Nhiet: %5.1f C", temperature);
      printLine(0, line);
      snprintf(line, sizeof(line), "Do am: %5.1f %%", humidity);
      printLine(1, line);
    }
  } else {
    String networkLine = WiFi.status() == WL_CONNECTED ? "WiFi:" + WiFi.SSID() :
                         (setupAP ? "AP:IOT-CALENDAR" : "WiFi: MAT MANG");
    printLine(0, networkLine.c_str());
    snprintf(line, sizeof(line), "DHT:%s %lus",
             (isnan(temperature) || isnan(humidity)) ? "LOI" : "OK",
             millis() / 1000);
    printLine(1, line);
  }
}

void setup() {
  Serial.begin(115200);
  delay(2000);
  Serial.println("\nENV TEST: SDA=8 SCL=9 DHT11=4");
  const int calendarChecks[][7] = {
    {10, 2, 2024, 1, 1, 2024, 0},
    {29, 1, 2025, 1, 1, 2025, 0},
    {17, 2, 2026, 1, 1, 2026, 0},
    {22, 3, 2023, 1, 2, 2023, 1}
  };
  bool calendarOK = true;
  for (const auto &test : calendarChecks) {
    LunarDate result = convertSolar2Lunar(test[0], test[1], test[2], 7.0);
    calendarOK &= result.day == test[3] && result.month == test[4] &&
                  result.year == test[5] && result.leap == bool(test[6]);
  }
  Serial.println(calendarOK ? "Lunar checks: PASS (Tet 2024/25/26 and leap month 2023)" : "Lunar checks: FAILED");
  Wire.begin(SDA_PIN, SCL_PIN);
  Wire.setClock(100000);
  Wire.setTimeOut(50);
  uint8_t lcdAddress = 0;
  for (uint8_t address = 1; address < 127; ++address) {
    Wire.beginTransmission(address);
    if (Wire.endTransmission() == 0) {
      Serial.printf("I2C found: 0x%02X\n", address);
      // Only select addresses belonging to common PCF8574 LCD backpacks.
      if (!lcdAddress && ((address >= 0x20 && address <= 0x27) ||
                          (address >= 0x38 && address <= 0x3F))) {
        lcdAddress = address;
      }
    }
  }
  if (lcdAddress) {
    lcd = new LiquidCrystal_I2C(lcdAddress, 16, 2);
    lcd->init();
    lcd->backlight();
    loadWeatherIcons();
    lcd->setCursor(0, 0);
    lcd->print("ESP32-S3 READY");
    lcd->setCursor(0, 1);
    lcd->print("Reading DHT11...");
    Serial.printf("LCD candidate: 0x%02X (16x2 assumed)\n", lcdAddress);
  } else {
    Serial.println("LCD NOT FOUND: check power, GND, SDA/SCL and level shifter.");
  }
  dht.begin();
  delay(2500);
  pinMode(TOUCH_PIN, INPUT_PULLDOWN);
  attachInterrupt(digitalPinToInterrupt(TOUCH_PIN), onTouchRise, RISING);
  lastReadAt = millis() - 3000;
  Serial.println("TOUCH READY: SIG=GPIO6, active HIGH; tap to switch pages.");
  beginNetwork();
  beginWeather();
  Serial.println("Calendar ready: Vietnam UTC+7. Hold touch 5s to configure WiFi.");
}

void loop() {
  unsigned long now = millis();
  bool pressed;
  uint32_t edgeUs;
  portENTER_CRITICAL(&touchMux);
  pressed = touchPending;
  edgeUs = touchEdgeUs;
  touchPending = false;
  portEXIT_CRITICAL(&touchMux);
  if (pressed && (!lastAcceptedTouchUs || uint32_t(edgeUs - lastAcceptedTouchUs) >= 120000)) {
    lastAcceptedTouchUs = edgeUs;
    lastTouchAt = now;
    touchStartedAt = now;
    longTouchHandled = false;
    page = (page + 1) % 10;
    uint32_t renderStart = micros();
    showPage();
    lastDisplayAt = millis();
    displayDirty = false;
    Serial.printf("TOUCH: page %u, GPIO->render %lu us, LCD write %lu us\n", page + 1,
                  (unsigned long)(renderStart - edgeUs), (unsigned long)(micros() - renderStart));
    // Defer sensor/network maintenance until the next loop after visible feedback.
    return;
  }
  if (digitalRead(TOUCH_PIN) && lastAcceptedTouchUs && !longTouchHandled && now - touchStartedAt >= 5000) {
    startSetupAP();
    page = 9;
    longTouchHandled = true;
    displayDirty = true;
    Serial.println("WiFi setup requested by long touch.");
  }
  if (!lcd && now - lastLcdRetryAt >= 5000) {
    lastLcdRetryAt = now;
    Wire.beginTransmission(0x27);
    if (Wire.endTransmission() == 0) {
      lcd = new LiquidCrystal_I2C(0x27, 16, 2);
      lcd->init();
      lcd->backlight();
      loadWeatherIcons();
      displayDirty = true;
      Serial.println("LCD reconnected: 0x27");
    }
  }
  // The configuration server only needs polling while its setup AP is active.
  if (setupAP) setupServer.handleClient();
  if (connectPending && now - connectRequestedAt >= 500) {
    WiFi.begin(pendingSsid.c_str(), pendingPassword.c_str());
    pendingPassword = "";
    connectPending = false;
  }
  bool connected = WiFi.status() == WL_CONNECTED;
  if (connected && !wifiWasConnected) {
    configTime(7 * 3600, 0, "pool.ntp.org", "time.google.com", "time.cloudflare.com");
    Serial.println("WiFi connected. Requesting Vietnam time via NTP.");
    // Provisioning portal is only reachable while setup AP is enabled.
    if (setupAP) {
      WiFi.softAPdisconnect(true);
      WiFi.mode(WIFI_STA);
      setupAP = false;
    }
    displayDirty = true;
  }
  wifiWasConnected = connected;
  if (!connected && !setupAP && now > 30000) startSetupAP();
  if (now - lastReadAt >= 3000 && now - lastTouchAt >= 250) {
  lastReadAt = now;
  humidity = dht.readHumidity();
  temperature = dht.readTemperature();
  if (isnan(humidity) || isnan(temperature)) {
    Serial.println("DHT ERROR: check 3V3, GND, DATA=GPIO4 and sensor type.");
  } else {
    Serial.printf("Nhiet do: %.1f C | Do am: %.1f %% | Uptime: %lu s\n",
                  temperature, humidity, millis() / 1000);
  }
  displayDirty = true;
  }
  if (displayDirty || now - lastDisplayAt >= 1000) {
    showPage();
    lastDisplayAt = now;
    displayDirty = false;
  }
}
