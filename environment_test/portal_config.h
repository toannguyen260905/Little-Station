#pragma once
#include <ArduinoJson.h>

constexpr uint8_t MAX_SCREENS = 16;
enum ScreenKind : uint8_t { CALENDAR, CLOCK_SECONDS, WEATHER_NOW, FORECAST, ENVIRONMENT, DEVICE_STATUS, CUSTOM_TEXT, SENSOR_STATS, ALERT_STATUS, NETWORK_IP };
struct ScreenConfig {
  uint8_t kind = CALENDAR;
  uint8_t hour = 1;
  bool enabled = true;
  char title[80] = "";
  char line1[17] = "";
  char line2[17] = "";
};
struct DeviceConfig {
  uint32_t revision = 1;
  char name[64] = "My environment station";
  char location[80] = "Quy Nhon Nam, Gia Lai";
  double latitude = 13.7564;
  double longitude = 109.2122;
  uint8_t weatherMinutes = 15;
  bool backlight = true;
  uint16_t autoSeconds = 0;
  uint16_t homeSeconds = 0;
  bool alertsEnabled = true;
  float temperatureHigh = 35;
  float humidityLow = 30;
  float humidityHigh = 80;
  uint16_t alertHoldSeconds = 30;
  bool nightEnabled = false;
  uint16_t nightStart = 22*60;
  uint16_t nightEnd = 6*60;
  bool flameEnabled = true;
  bool flameActiveLow = true;
  uint8_t count = 10;
  ScreenConfig screens[MAX_SCREENS];
};
inline void defaultConfig(DeviceConfig &c) {
  c = DeviceConfig{};
  c.screens[0].kind = CALENDAR; strlcpy(c.screens[0].title, "Vietnamese calendar", 80);
  c.screens[1].kind = WEATHER_NOW; strlcpy(c.screens[1].title, "Current weather", 80);
  for (int i = 2; i <= 7; ++i) {
    c.screens[i].kind = FORECAST; c.screens[i].hour = i - 1;
    snprintf(c.screens[i].title, 80, "Forecast hour +%d", i - 1);
  }
  c.screens[8].kind = ENVIRONMENT; strlcpy(c.screens[8].title, "Indoor environment", 80);
  c.screens[9].kind = DEVICE_STATUS; strlcpy(c.screens[9].title, "Device status", 80);
}
inline String encodeConfig(const DeviceConfig &c) {
  JsonDocument d;
  d["schema"] = 1; d["revision"] = c.revision;
  d["name"] = c.name; d["location"] = c.location;
  d["latitude"] = c.latitude; d["longitude"] = c.longitude;
  d["weatherMinutes"] = c.weatherMinutes; d["backlight"] = c.backlight;
  d["autoSeconds"] = c.autoSeconds; d["homeSeconds"] = c.homeSeconds;
  auto pro = d["pro"].to<JsonObject>();
  pro["alertsEnabled"] = c.alertsEnabled; pro["temperatureHigh"] = c.temperatureHigh;
  pro["humidityLow"] = c.humidityLow; pro["humidityHigh"] = c.humidityHigh;
  pro["holdSeconds"] = c.alertHoldSeconds; pro["nightEnabled"] = c.nightEnabled;
  pro["nightStart"] = c.nightStart; pro["nightEnd"] = c.nightEnd;
  pro["flameEnabled"] = c.flameEnabled; pro["flameActiveLow"] = c.flameActiveLow;
  JsonArray screens = d["screens"].to<JsonArray>();
  for (int i = 0; i < c.count; ++i) {
    JsonObject s = screens.add<JsonObject>();
    s["kind"] = c.screens[i].kind; s["hour"] = c.screens[i].hour;
    s["enabled"] = c.screens[i].enabled; s["title"] = c.screens[i].title;
    s["line1"] = c.screens[i].line1; s["line2"] = c.screens[i].line2;
  }
  String out; serializeJson(d, out); return out;
}
inline bool safeText(JsonVariantConst value, char *dest, size_t size, bool ascii = false) {
  if (!value.is<const char *>()) return false;
  const char *text = value.as<const char *>();
  if (strlen(text) >= size) return false;
  for (const unsigned char *p = (const unsigned char *)text; *p; ++p)
    if (*p < 32 || (ascii && *p > 126)) return false;
  strlcpy(dest, text, size); return true;
}
inline bool decodeConfig(JsonVariantConst d, DeviceConfig &c, String &error) {
  if (!safeText(d["name"], c.name, sizeof(c.name)) || !strlen(c.name) ||
      !safeText(d["location"], c.location, sizeof(c.location)) || !strlen(c.location)) {
    error = "Device or location name is empty or too long."; return false;
  }
  if (!d["latitude"].is<double>() || !d["longitude"].is<double>()) {
    error = "Coordinates must be numeric."; return false;
  }
  c.latitude = d["latitude"]; c.longitude = d["longitude"];
  if (!isfinite(c.latitude) || !isfinite(c.longitude) || abs(c.latitude) > 90 || abs(c.longitude) > 180) {
    error = "Invalid coordinates."; return false;
  }
  int minutes = d["weatherMinutes"] | -1;
  int autoSec = d["autoSeconds"] | -1;
  int homeSec = d["homeSeconds"] | -1;
  if (minutes < 10 || minutes > 60 || (autoSec != 0 && (autoSec < 5 || autoSec > 120)) ||
      (homeSec != 0 && (homeSec < 10 || homeSec > 600)) || !d["backlight"].is<bool>()) {
    error = "Invalid refresh or display interval."; return false;
  }
  c.weatherMinutes = minutes; c.autoSeconds = autoSec; c.homeSeconds = homeSec;
  c.backlight = d["backlight"];
  if (!d["pro"].isNull()) {
    auto pro = d["pro"];
    if (!pro["alertsEnabled"].is<bool>() || !pro["nightEnabled"].is<bool>() ||
        !pro["temperatureHigh"].is<double>() || !pro["humidityLow"].is<double>() || !pro["humidityHigh"].is<double>()) {
      error = "Invalid advanced settings."; return false;
    }
    c.alertsEnabled = pro["alertsEnabled"]; c.nightEnabled = pro["nightEnabled"];
    c.temperatureHigh = pro["temperatureHigh"]; c.humidityLow = pro["humidityLow"]; c.humidityHigh = pro["humidityHigh"];
    int hold = pro["holdSeconds"] | -1, start = pro["nightStart"] | -1, end = pro["nightEnd"] | -1;
    if (!isfinite(c.temperatureHigh) || c.temperatureHigh < 0 || c.temperatureHigh > 60 ||
        !isfinite(c.humidityLow) || !isfinite(c.humidityHigh) || c.humidityLow < 0 || c.humidityHigh > 100 ||
        c.humidityHigh-c.humidityLow < 10 || hold < 3 || hold > 600 || start < 0 || start >= 1440 ||
        end < 0 || end >= 1440 || (c.nightEnabled && start == end)) {
      error = "Check alert limits, hold time (3–600 seconds) and quiet hours."; return false;
    }
    c.alertHoldSeconds = hold; c.nightStart = start; c.nightEnd = end;
    if ((!pro["flameEnabled"].isNull()&&!pro["flameEnabled"].is<bool>()) ||
        (!pro["flameActiveLow"].isNull()&&!pro["flameActiveLow"].is<bool>())) {
      error="Invalid flame input settings.";return false;
    }
    c.flameEnabled=pro["flameEnabled"]|true;c.flameActiveLow=pro["flameActiveLow"]|true;
  }
  JsonArrayConst screens = d["screens"];
  if (screens.size() < 1 || screens.size() > MAX_SCREENS) {
    error = "Use between 1 and 16 screens."; return false;
  }
  c.count = screens.size(); int enabled = 0;
  for (int i = 0; i < c.count; ++i) {
    auto s = screens[i]; int kind = s["kind"] | -1; int hour = s["hour"] | 1;
    if (kind < CALENDAR || kind > NETWORK_IP || hour < 1 || hour > 6 || !s["enabled"].is<bool>() ||
        !safeText(s["title"], c.screens[i].title, 80) || !strlen(c.screens[i].title) ||
        !safeText(s["line1"], c.screens[i].line1, 17, true) ||
        !safeText(s["line2"], c.screens[i].line2, 17, true)) {
      error = "Invalid screen. LCD messages allow 16 ASCII characters per line."; return false;
    }
    c.screens[i].kind = kind; c.screens[i].hour = hour;
    c.screens[i].enabled = s["enabled"]; enabled += c.screens[i].enabled;
  }
  if (!enabled) { error = "Enable at least one screen."; return false; }
  c.revision = d["revision"] | 1U;
  return true;
}
