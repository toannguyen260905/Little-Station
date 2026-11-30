#pragma once
#include <WiFi.h>
#include <ArduinoJson.h>

constexpr uint8_t FLAME_PIN=7;
constexpr uint32_t FIRE_ALERT_MS=5000;
struct FireTimer {
  bool armed=true,clearing=false,active=false,hasEvent=false,test=false;
  uint32_t clearSince=0,startedAt=0,sequence=0;
  void trigger(uint32_t now,bool isTest){startedAt=now;hasEvent=true;test=isTest;++sequence;}
  void update(bool signal,bool pulse,bool enabled,uint32_t now){
    active=enabled&&signal;
    if(!enabled){armed=true;clearing=false;return;}
    if(armed&&(signal||pulse)){trigger(now,false);armed=false;}
    if(!signal){if(!clearing){clearing=true;clearSince=now;}if(now-clearSince>=250)armed=true;}
    else clearing=false;
  }
  uint32_t remaining(uint32_t now)const{return hasEvent&&now-startedAt<FIRE_ALERT_MS?FIRE_ALERT_MS-(now-startedAt):0;}
};
static FireTimer flameTimer;
static portMUX_TYPE flameMux=portMUX_INITIALIZER_UNLOCKED;
static volatile bool flamePulse=false;
static volatile uint32_t flameEdgeUs=0;
static volatile uint8_t flameTriggerLevel=LOW;
struct FireSnapshot {bool active=false,enabled=true,activeLow=true,test=false,hasEvent=false;uint32_t startedAt=0,sequence=0;};
static FireSnapshot fireSnapshot;
static WiFiServer fireEventServer(81);
static bool fireEventServerReady=false;
void ARDUINO_ISR_ATTR onFlameEdge(){
  if(digitalRead(FLAME_PIN)==flameTriggerLevel){
    uint32_t at=micros();portENTER_CRITICAL_ISR(&flameMux);flamePulse=true;flameEdgeUs=at;portEXIT_CRITICAL_ISR(&flameMux);
  }
}
inline void publishFireSnapshot(bool enabled,bool activeLow){
  portENTER_CRITICAL(&flameMux);
  fireSnapshot={flameTimer.active,enabled,activeLow,flameTimer.test,flameTimer.hasEvent,flameTimer.startedAt,flameTimer.sequence};
  portEXIT_CRITICAL(&flameMux);
}
inline FireSnapshot readFireSnapshot(){
  FireSnapshot value;portENTER_CRITICAL(&flameMux);value=fireSnapshot;portEXIT_CRITICAL(&flameMux);return value;
}
inline String fireJson(const FireSnapshot &s){
  uint32_t now=millis();uint32_t remaining=s.hasEvent&&now-s.startedAt<FIRE_ALERT_MS?FIRE_ALERT_MS-(now-s.startedAt):0;
  JsonDocument d;d["enabled"]=s.enabled;d["activeLow"]=s.activeLow;d["active"]=s.active;d["sequence"]=s.sequence;
  d["remainingMs"]=remaining;d["source"]=s.test?"test":"sensor";d["pin"]=FLAME_PIN;
  String out;serializeJson(d,out);return out;
}
inline void fireEventWorker(void *){
  WiFiClient clients[3];uint64_t sentKey[3]={UINT64_MAX,UINT64_MAX,UINT64_MAX};uint32_t heartbeat[3]={};
  for(;;){
    WiFiClient incoming=fireEventServer.accept();
    if(incoming){
      incoming.setTimeout(100);String request=incoming.readStringUntil('\n');
      int slot=-1;for(int i=0;i<3;++i)if(!clients[i]||!clients[i].connected()){clients[i].stop();slot=i;break;}
      if(slot>=0&&request.startsWith("GET /events ")){
        incoming.print("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-cache\r\nConnection: keep-alive\r\nAccess-Control-Allow-Origin: *\r\n\r\nretry: 1000\n\n");
        clients[slot]=incoming;clients[slot].setNoDelay(true);sentKey[slot]=UINT64_MAX;heartbeat[slot]=millis();
      }else incoming.stop();
    }
    FireSnapshot s=readFireSnapshot();uint32_t now=millis();bool overlay=s.hasEvent&&now-s.startedAt<FIRE_ALERT_MS;
    uint64_t key=(uint64_t(s.sequence)<<4)|(s.active?1:0)|(overlay?2:0)|(s.enabled?4:0);
    for(int i=0;i<3;++i)if(clients[i]&&clients[i].connected()){
      if(sentKey[i]!=key){String event="event: fire\ndata: "+fireJson(s)+"\n\n";clients[i].print(event);sentKey[i]=key;heartbeat[i]=now;}
      else if(now-heartbeat[i]>=10000){clients[i].print(": heartbeat\n\n");heartbeat[i]=now;}
    }
    vTaskDelay(pdMS_TO_TICKS(5));
  }
}
inline void beginFireEvents(){
  fireEventServer.begin();
  fireEventServerReady=xTaskCreatePinnedToCore(fireEventWorker,"fire-events",8192,nullptr,1,nullptr,0)==pdPASS;
}
inline bool fireSelfTest(){
  FireTimer t;t.update(true,true,true,100);
  if(t.sequence!=1||t.remaining(100)!=5000||t.remaining(5099)!=1||t.remaining(5100)!=0)return false;
  t.update(true,true,true,6000);if(t.sequence!=1)return false;
  t.update(false,false,true,6100);t.update(false,false,true,6350);t.update(true,true,true,6400);
  if(t.sequence!=2)return false;
  t.trigger(7000,true);return t.test&&t.remaining(7000)==5000;
}
