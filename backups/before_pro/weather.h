#pragma once
#include <WiFi.h>
#include <HTTPClient.h>
#include <WiFiClientSecure.h>
#include <ArduinoJson.h>
#include <time.h>
#include "weather_ca.h"

// Representative point near Ghenh Rang, Quy Nhon Nam, Gia Lai; not device GPS.
static const char WEATHER_QUERY[] =
  "&current=temperature_2m,relative_humidity_2m,weather_code,is_day"
  "&hourly=temperature_2m,precipitation_probability,weather_code,is_day"
  "&forecast_days=2&timeformat=unixtime&timezone=Asia%2FHo_Chi_Minh";

struct HourWeather {
  time_t at = 0;
  float temp = NAN;
  int code = -1;
  int rain = -1;
  bool day = true;
};
struct WeatherData {
  bool valid = false;
  bool lastAttemptOK = false;
  unsigned long receivedMs = 0;
  time_t observedAt = 0;
  float temp = NAN;
  int humidity = -1;
  int code = -1;
  bool day = true;
  int count = 0;
  HourWeather hours[48];
};
static WeatherData weatherData;
static SemaphoreHandle_t weatherMutex = nullptr;
static bool weatherTaskStarted = false;
struct WeatherSettings { double lat = 13.7564; double lon = 109.2122; uint8_t minutes = 15; uint32_t version = 1; };
static WeatherSettings weatherSettings;

inline void configureWeather(double latitude, double longitude, uint8_t minutes) {
  if (!weatherMutex) return;
  xSemaphoreTake(weatherMutex, portMAX_DELAY);
  if (weatherSettings.lat != latitude || weatherSettings.lon != longitude || weatherSettings.minutes != minutes) {
    if (weatherSettings.lat != latitude || weatherSettings.lon != longitude) weatherData.valid = false;
    weatherSettings.lat = latitude; weatherSettings.lon = longitude; weatherSettings.minutes = minutes;
    ++weatherSettings.version;
  }
  xSemaphoreGive(weatherMutex);
}

inline bool parseWeather(JsonDocument &doc, WeatherData &result) {
  JsonObjectConst current = doc["current"];
  JsonObjectConst hourly = doc["hourly"];
  if (current["time"].isNull() || current["temperature_2m"].isNull() ||
      current["weather_code"].isNull() || current["relative_humidity_2m"].isNull()) return false;
  result.observedAt = current["time"].as<time_t>();
  result.temp = current["temperature_2m"].as<float>();
  result.humidity = current["relative_humidity_2m"].as<int>();
  result.code = current["weather_code"].as<int>();
  result.day = current["is_day"].as<int>() == 1;
  JsonArrayConst times = hourly["time"];
  for (size_t i = 0; i < times.size() && result.count < 48; ++i) {
    if (times[i].isNull() || hourly["temperature_2m"][i].isNull() ||
        hourly["weather_code"][i].isNull()) continue;
    HourWeather &hour = result.hours[result.count++];
    hour.at = times[i].as<time_t>();
    hour.temp = hourly["temperature_2m"][i].as<float>();
    hour.code = hourly["weather_code"][i].as<int>();
    hour.rain = hourly["precipitation_probability"][i].isNull() ? -1 : hourly["precipitation_probability"][i].as<int>();
    hour.day = hourly["is_day"][i].as<int>() == 1;
  }
  result.valid = isfinite(result.temp) && result.count >= 6 && result.observedAt > 1704067200;
  return result.valid;
}

inline bool fetchWeather(WeatherData &result, const WeatherSettings &settings) {
  WiFiClientSecure client;
  client.setCACert(WEATHER_CA);
  client.setHandshakeTimeout(10);
  HTTPClient http;
  http.setConnectTimeout(7000);
  http.setTimeout(10000);
  // HTTP/1.0 avoids chunked transfer when parsing directly from the stream.
  http.useHTTP10(true);
  char base[150];
  snprintf(base, sizeof(base), "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f", settings.lat, settings.lon);
  String url = String(base) + WEATHER_QUERY;
  if (!http.begin(client, url)) return false;
  int status = http.GET();
  if (status != HTTP_CODE_OK) {
    Serial.printf("Weather HTTP failed: %d\n", status);
    http.end();
    return false;
  }
  JsonDocument doc;
  DeserializationError error = deserializeJson(doc, http.getStream());
  bool ok = !error && parseWeather(doc, result);
  if (error) Serial.printf("Weather JSON failed: %s\n", error.c_str());
  http.end();
  return ok;
}

inline void weatherWorker(void *) {
  bool attempted = false;
  unsigned long lastAttempt = 0;
  unsigned long interval = 0;
  uint32_t seenVersion = 0;
  for (;;) {
    unsigned long now = millis();
    WeatherSettings settings;
    xSemaphoreTake(weatherMutex, portMAX_DELAY); settings = weatherSettings; xSemaphoreGive(weatherMutex);
    if (WiFi.status() == WL_CONNECTED && time(nullptr) > 1704067200 &&
        (!attempted || settings.version != seenVersion || now - lastAttempt >= interval)) {
      attempted = true;
      seenVersion = settings.version;
      lastAttempt = now;
      WeatherData next;
      bool ok = fetchWeather(next, settings);
      xSemaphoreTake(weatherMutex, portMAX_DELAY);
      bool relevant = settings.version == weatherSettings.version;
      if (ok && relevant) {
        next.receivedMs = millis();
        next.lastAttemptOK = true;
        weatherData = next;
      } else if (relevant) {
        // Keep the last good data; the LCD marks it as old if needed.
        weatherData.lastAttemptOK = false;
      }
      xSemaphoreGive(weatherMutex);
      interval = ok ? settings.minutes * 60UL * 1000 : 60UL * 1000;
      if (ok) Serial.printf("Weather OK: Quy Nhon Nam %.1fC RH=%d%% WMO=%d hours=%d\n",
                            next.temp, next.humidity, next.code, next.count);
    }
    vTaskDelay(pdMS_TO_TICKS(1000));
  }
}

inline void beginWeather() {
  weatherMutex = xSemaphoreCreateMutex();
  if (weatherMutex) weatherTaskStarted =
    xTaskCreate(weatherWorker, "weather", 16384, nullptr, 1, nullptr) == pdPASS;
  if (!weatherTaskStarted) Serial.println("Weather task could not start.");
}

// Custom LCD slots: 1 sun, 2 cloud, 3 rain, 4 storm, 5 fog, 6 snow, 7 moon.
inline uint8_t weatherIcon(int code, bool day) {
  if (code == 0) return day ? 1 : 7;
  if (code >= 1 && code <= 3) return 2;
  if (code == 45 || code == 48) return 5;
  if ((code >= 71 && code <= 77) || code == 85 || code == 86) return 6;
  if (code >= 95) return 4;
  if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return 3;
  return 2;
}

inline const char *weatherLabel(int code, bool day) {
  switch (weatherIcon(code, day)) {
    case 1: return "Nang";
    case 2: return "May";
    case 3: return "Mua";
    case 4: return "Dong";
    case 5: return "Suong";
    case 6: return "Tuyet";
    case 7: return "Quang";
  }
  return "--";
}
