#pragma once
#include <WebServer.h>
#include "portal_config.h"
#include "pro_features.h"
#include "flame_alert.h"
#include "portal_assets.h"

enum PortalCommandKind : uint8_t { SAVE_SETTINGS, SET_WIFI, NEXT_SCREEN, SHOW_SCREEN, TEST_FIRE };
struct PortalCommand {
  uint32_t id = 0;
  PortalCommandKind kind = NEXT_SCREEN;
  DeviceConfig config;
  int index = 0;
  char ssid[33] = "";
  char password[64] = "";
};
struct PortalResult { uint32_t id = 0; int status = 200; char message[200] = ""; };
static WebServer portalServer(80);
static QueueHandle_t portalQueue = nullptr;
static SemaphoreHandle_t portalMutex = nullptr;
static String portalStateJson = "{}", portalConfigJson = "{}";
static PortalResult portalResult;
static uint32_t portalCommandId = 0;
static bool portalReady = false;

inline void cachePortal(const String &state, const String &config) {
  if (!portalMutex) return;
  xSemaphoreTake(portalMutex, portMAX_DELAY);
  portalStateJson = state; portalConfigJson = config;
  xSemaphoreGive(portalMutex);
}
inline String readPortalCache(bool state) {
  xSemaphoreTake(portalMutex, portMAX_DELAY);
  String out = state ? portalStateJson : portalConfigJson;
  xSemaphoreGive(portalMutex); return out;
}
inline void finishPortalCommand(uint32_t id, int status, const char *message = "") {
  xSemaphoreTake(portalMutex, portMAX_DELAY);
  portalResult.id = id; portalResult.status = status;
  strlcpy(portalResult.message, message, sizeof(portalResult.message));
  xSemaphoreGive(portalMutex);
}
inline void portalError(int status, const String &message) {
  JsonDocument d; d["error"] = message; String out; serializeJson(d, out);
  portalServer.send(status, "application/json; charset=utf-8", out);
}
inline bool requestJson(JsonDocument &d) {
  String body = portalServer.arg("plain");
  if (body.length() > 7000) { portalError(413, "Request is too large."); return false; }
  if (!body.length() || deserializeJson(d, body)) { portalError(400, "Invalid request data."); return false; }
  return true;
}
inline void submitPortal(PortalCommand &command, bool returnConfig = false) {
  command.id = ++portalCommandId;
  if (xQueueSend(portalQueue, &command, 0) != pdTRUE) {
    portalError(503, "The station is busy. Please retry."); return;
  }
  unsigned long start = millis();
  while (millis() - start < 4000) {
    PortalResult result;
    xSemaphoreTake(portalMutex, portMAX_DELAY); result = portalResult; xSemaphoreGive(portalMutex);
    if (result.id == command.id) {
      if (result.status != 200) { portalError(result.status, result.message); return; }
      portalServer.send(200, "application/json; charset=utf-8", returnConfig ?
                        "{\"ok\":true,\"config\":" + readPortalCache(false) + "}" : "{\"ok\":true}");
      return;
    }
    vTaskDelay(pdMS_TO_TICKS(10));
  }
  portalError(504, "No confirmation received. Reload settings before retrying.");
}
inline void portalWorker(void *) {
  for (;;) { portalServer.handleClient(); vTaskDelay(pdMS_TO_TICKS(5)); }
}
inline void beginPortal() {
  portalMutex = xSemaphoreCreateMutex();
  portalQueue = xQueueCreate(2, sizeof(PortalCommand));
  if (!portalMutex || !portalQueue) { Serial.println("Portal memory allocation failed."); return; }
  portalServer.on("/", HTTP_GET, []() {
    portalServer.sendHeader("Content-Encoding", "gzip");
    portalServer.sendHeader("Cache-Control", "no-store");
    portalServer.send_P(200, "text/html; charset=utf-8", (const char *)PORTAL_HTML, sizeof(PORTAL_HTML));
  });
  portalServer.on("/fonts/400.woff2", HTTP_GET, []() {
    portalServer.sendHeader("Cache-Control", "public, max-age=31536000");
    portalServer.send_P(200, "font/woff2", (const char *)MANROPE_400, sizeof(MANROPE_400));
  });
  portalServer.on("/fonts/500.woff2", HTTP_GET, []() {
    portalServer.sendHeader("Cache-Control", "public, max-age=31536000");
    portalServer.send_P(200, "font/woff2", (const char *)MANROPE_500, sizeof(MANROPE_500));
  });
  portalServer.on("/fonts/600.woff2", HTTP_GET, []() {
    portalServer.sendHeader("Cache-Control", "public, max-age=31536000");
    portalServer.send_P(200, "font/woff2", (const char *)MANROPE_600, sizeof(MANROPE_600));
  });
  portalServer.on("/fonts/700.woff2", HTTP_GET, []() {
    portalServer.sendHeader("Cache-Control", "public, max-age=31536000");
    portalServer.send_P(200, "font/woff2", (const char *)MANROPE_700, sizeof(MANROPE_700));
  });
  portalServer.on("/api/config", HTTP_GET, []() {
    portalServer.sendHeader("Cache-Control", "no-store");
    portalServer.send(200, "application/json; charset=utf-8", readPortalCache(false));
  });
  portalServer.on("/api/state", HTTP_GET, []() {
    portalServer.sendHeader("Cache-Control", "no-store");
    portalServer.send(200, "application/json; charset=utf-8", readPortalCache(true));
  });
  portalServer.on("/api/fire",HTTP_GET,[](){
    portalServer.sendHeader("Cache-Control","no-store");
    portalServer.send(200,"application/json; charset=utf-8",fireJson(readFireSnapshot()));
  });
  portalServer.on("/api/history", HTTP_GET, []() {
    int minutes=portalServer.arg("minutes").toInt();
    if(minutes!=60&&minutes!=360&&minutes!=1440)minutes=360;
    String out=historyJson(minutes);
    if(!out.length()){portalError(503,"Not enough memory to read history. Please retry.");return;}
    portalServer.sendHeader("Cache-Control","no-store");
    portalServer.send(200,"application/json; charset=utf-8",out);
  });
  portalServer.on("/api/alerts", HTTP_GET, []() {
    portalServer.sendHeader("Cache-Control","no-store");
    portalServer.send(200,"application/json; charset=utf-8",alertJson());
  });
  portalServer.on("/api/backup", HTTP_GET, []() {
    portalServer.sendHeader("Cache-Control","no-store");
    portalServer.sendHeader("Content-Disposition","attachment; filename=tram-nho-config.json");
    portalServer.send(200,"application/json; charset=utf-8",readPortalCache(false));
  });
  portalServer.on("/api/history.csv", HTTP_GET, []() {
    uint16_t count;auto samples=snapshotHistory(count);
    if(!samples){portalError(503,"Not enough memory to export data.");return;}
    portalServer.sendHeader("Content-Disposition","attachment; filename=tram-nho-history.csv");
    portalServer.sendHeader("Cache-Control","no-store");
    portalServer.setContentLength(CONTENT_LENGTH_UNKNOWN);
    portalServer.send(200,"text/csv; charset=utf-8","");
    String chunk="timestamp_vietnam,uptime_seconds,temperature_c,humidity_pct\r\n";chunk.reserve(1200);
    for(uint16_t i=0;i<count;++i){char row[100],date[30]="unsynced";const auto &s=samples[i];
      if(s.epoch){time_t at=s.epoch;struct tm local;localtime_r(&at,&local);strftime(date,sizeof(date),"%Y-%m-%dT%H:%M:%S+07:00",&local);}
      if(isfinite(s.temperature)&&isfinite(s.humidity))snprintf(row,sizeof(row),"%s,%lu,%.2f,%.2f\r\n",date,(unsigned long)s.uptime,s.temperature,s.humidity);
      else snprintf(row,sizeof(row),"%s,%lu,,\r\n",date,(unsigned long)s.uptime);
      chunk+=row;if(chunk.length()>900){portalServer.sendContent(chunk);chunk="";}
    }
    if(chunk.length())portalServer.sendContent(chunk);portalServer.sendContent("");
  });
  portalServer.on("/api/config", HTTP_POST, []() {
    JsonDocument d; if (!requestJson(d)) return;
    PortalCommand command; command.kind = SAVE_SETTINGS; String error;
    if (!decodeConfig(d.as<JsonVariantConst>(), command.config, error)) { portalError(400, error); return; }
    submitPortal(command, true);
  });
  portalServer.on("/api/wifi/scan", HTTP_POST, []() {
    int result=WiFi.scanComplete();
    if(result!=WIFI_SCAN_RUNNING){WiFi.scanDelete();result=WiFi.scanNetworks(true);}
    if(result==WIFI_SCAN_FAILED){portalError(503,"Could not start Wi-Fi scan. Retry shortly.");return;}
    portalServer.sendHeader("Cache-Control","no-store");
    portalServer.send(202,"application/json","{\"scanning\":true}");
  });
  portalServer.on("/api/wifi/scan", HTTP_GET, []() {
    int count=WiFi.scanComplete();JsonDocument d;
    d["scanning"]=count==WIFI_SCAN_RUNNING;
    if(count==WIFI_SCAN_FAILED){portalError(409,"Start a new Wi-Fi scan.");return;}
    auto networks=d["networks"].to<JsonArray>();
    for(int i=0;i<count&&i<40;++i){String ssid=WiFi.SSID(i);if(!ssid.length())continue;
      auto n=networks.add<JsonObject>();n["ssid"]=ssid;n["rssi"]=WiFi.RSSI(i);n["open"]=WiFi.encryptionType(i)==WIFI_AUTH_OPEN;
    }
    String out;serializeJson(d,out);portalServer.sendHeader("Cache-Control","no-store");
    portalServer.send(200,"application/json; charset=utf-8",out);
  });
  portalServer.on("/api/wifi", HTTP_POST, []() {
    JsonDocument d; if (!requestJson(d)) return;
    PortalCommand command; command.kind = SET_WIFI;
    if (!safeText(d["ssid"], command.ssid, sizeof(command.ssid)) || !strlen(command.ssid) ||
        !safeText(d["password"], command.password, sizeof(command.password)) ||
        (strlen(command.password) > 0 && strlen(command.password) < 8)) {
      portalError(400, "Check Wi-Fi name and password (8–63 characters, or blank)."); return;
    }
    submitPortal(command);
  });
  portalServer.on("/api/action", HTTP_POST, []() {
    JsonDocument d; if (!requestJson(d)) return;
    PortalCommand command;
    String action = d["action"] | "";
    if (action == "next") command.kind = NEXT_SCREEN;
    else if (action == "test-fire") command.kind = TEST_FIRE;
    else if (action == "show" && d["index"].is<int>()) { command.kind = SHOW_SCREEN; command.index = d["index"]; }
    else { portalError(400, "Invalid action."); return; }
    submitPortal(command);
  });
  portalServer.onNotFound([]() { portalError(404, "Page not found."); });
  portalServer.begin();
  portalReady = xTaskCreatePinnedToCore(portalWorker, "config-web", 16384, nullptr, 1, nullptr, 0) == pdPASS;
  Serial.println(portalReady ? "Portal ready on HTTP port 80." : "Portal task could not start.");
}
