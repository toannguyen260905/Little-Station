#pragma once
#include <Arduino.h>
#include <ArduinoJson.h>
#include <memory>
#include "portal_config.h"

constexpr uint16_t HISTORY_CAPACITY=1440, EVENT_CAPACITY=32;
struct HistorySample {uint32_t epoch=0, uptime=0;float temperature=NAN,humidity=NAN;};
struct AlertEvent {uint32_t epoch=0,uptime=0;uint8_t mask=0,previous=0,reason=0;};
struct AlertChannel {bool active=false,pending=false;uint32_t since=0;};
struct AlertEngine {
  AlertChannel channels[4];uint8_t badSamples=0;
  uint8_t update(float t,float h,bool valid,const DeviceConfig &c,uint32_t now){
    if(!c.alertsEnabled){for(auto &ch:channels)ch=AlertChannel{};badSamples=0;return 0;}
    if(valid)badSamples=0;else if(badSamples<255)++badSamples;
    bool qualify[]={valid&&t>=c.temperatureHigh,valid&&h<=c.humidityLow,valid&&h>=c.humidityHigh,badSamples>=3};
    bool recover[]={valid&&t<=c.temperatureHigh-1,valid&&h>=c.humidityLow+3,valid&&h<=c.humidityHigh-3,valid};
    uint8_t mask=0;
    for(int i=0;i<4;++i){auto &ch=channels[i];
      if(ch.active){if(recover[i])ch=AlertChannel{};}
      else if(qualify[i]){if(!ch.pending){ch.pending=true;ch.since=now;}
        if(now-ch.since>=c.alertHoldSeconds*1000UL){ch.active=true;ch.pending=false;}}
      else ch.pending=false;
      if(ch.active)mask|=1<<i;
    }
    return mask;
  }
};
static HistorySample historyRing[HISTORY_CAPACITY];
static AlertEvent eventRing[EVENT_CAPACITY];
static uint16_t historyHead=0,historyCount=0,eventHead=0,eventCount=0;
static uint32_t historyLastMs=0;
static SemaphoreHandle_t proMutex=nullptr;
static AlertEngine alertEngine;
static uint8_t activeAlerts=0;
static float runningTempMin=NAN,runningTempMax=NAN,runningHumMin=NAN,runningHumMax=NAN;
static uint32_t validReadings=0;

inline void beginPro(){proMutex=xSemaphoreCreateMutex();}
inline void recordEnvironment(float t,float h,const DeviceConfig &c,uint32_t now){
  bool valid=isfinite(t)&&isfinite(h);
  if(valid){
    if(!validReadings){runningTempMin=runningTempMax=t;runningHumMin=runningHumMax=h;}
    else{runningTempMin=fminf(runningTempMin,t);runningTempMax=fmaxf(runningTempMax,t);runningHumMin=fminf(runningHumMin,h);runningHumMax=fmaxf(runningHumMax,h);}
    ++validReadings;
  }
  uint8_t mask=alertEngine.update(t,h,valid,c,now);
  uint32_t epoch=time(nullptr)>1704067200?(uint32_t)time(nullptr):0;
  if(!proMutex)return;
  xSemaphoreTake(proMutex,portMAX_DELAY);
  if(mask!=activeAlerts){eventRing[eventHead]={epoch,now/1000,mask,activeAlerts,uint8_t(!c.alertsEnabled?1:0)};eventHead=(eventHead+1)%EVENT_CAPACITY;if(eventCount<EVENT_CAPACITY)++eventCount;activeAlerts=mask;}
  if(!historyCount||now-historyLastMs>=60000){
    historyRing[historyHead]={epoch,now/1000,valid?t:NAN,valid?h:NAN};historyHead=(historyHead+1)%HISTORY_CAPACITY;
    if(historyCount<HISTORY_CAPACITY)++historyCount;historyLastMs=now;
  }
  xSemaphoreGive(proMutex);
}
inline std::unique_ptr<HistorySample[]> snapshotHistory(uint16_t &count){
  // Allocate before locking so the main sensor/touch loop never waits for heap allocation.
  auto data=std::unique_ptr<HistorySample[]>(new(std::nothrow) HistorySample[HISTORY_CAPACITY]);
  count=0;if(!data||!proMutex)return data;
  xSemaphoreTake(proMutex,portMAX_DELAY);count=historyCount;
  for(uint16_t i=0;i<count;++i)data[i]=historyRing[(historyHead+HISTORY_CAPACITY-historyCount+i)%HISTORY_CAPACITY];
  xSemaphoreGive(proMutex);return data;
}
inline String historyJson(uint16_t minutes){
  uint16_t count;auto samples=snapshotHistory(count);if(!samples)return "";
  JsonDocument d;d["capacity"]=HISTORY_CAPACITY;d["stored"]=count;d["intervalSeconds"]=60;d["volatile"]=true;
  JsonArray points=d["points"].to<JsonArray>();
  int first=0;if(count)while(first<count&&samples[count-1].uptime-samples[first].uptime>minutes*60UL)++first;
  float tmin=NAN,tmax=NAN,hmin=NAN,hmax=NAN,tsum=0,hsum=0;int valid=0;
  for(int i=first;i<count;++i){const auto &s=samples[i];if(isfinite(s.temperature)&&isfinite(s.humidity)){
    if(!valid){tmin=tmax=s.temperature;hmin=hmax=s.humidity;}else{tmin=fminf(tmin,s.temperature);tmax=fmaxf(tmax,s.temperature);hmin=fminf(hmin,s.humidity);hmax=fmaxf(hmax,s.humidity);}tsum+=s.temperature;hsum+=s.humidity;++valid;}}
  // Bound browser JSON to about 360 points while preserving missing-sensor gaps.
  int stride=max(1,(int)ceil((count-first)/360.0));
  for(int start=first;start<count;start+=stride){int end=min(start+stride,(int)count);bool good=true;float t=0,h=0;
    for(int i=start;i<end;++i){good&=isfinite(samples[i].temperature)&&isfinite(samples[i].humidity);t+=samples[i].temperature;h+=samples[i].humidity;}
    const auto &s=samples[end-1];auto p=points.add<JsonArray>();p.add(s.epoch);p.add(s.uptime);
    if(good){p.add(t/(end-start));p.add(h/(end-start));}else{p.add(nullptr);p.add(nullptr);}}
  d["samplesInRange"]=count-first;d["validSamples"]=valid;
  if(valid){d["stats"]["tempMin"]=tmin;d["stats"]["tempMax"]=tmax;d["stats"]["tempAvg"]=tsum/valid;d["stats"]["humMin"]=hmin;d["stats"]["humMax"]=hmax;d["stats"]["humAvg"]=hsum/valid;}
  String out;serializeJson(d,out);return out;
}
inline String alertJson(){
  AlertEvent events[EVENT_CAPACITY];uint16_t count=0;uint8_t mask=0;
  if(proMutex){xSemaphoreTake(proMutex,portMAX_DELAY);count=eventCount;mask=activeAlerts;
    for(int i=0;i<count;++i)events[i]=eventRing[(eventHead+EVENT_CAPACITY-eventCount+i)%EVENT_CAPACITY];xSemaphoreGive(proMutex);}
  JsonDocument d;d["active"]=mask;d["volatile"]=true;auto list=d["events"].to<JsonArray>();
  for(int i=count-1;i>=0;--i){auto e=list.add<JsonObject>();e["epoch"]=events[i].epoch;e["uptime"]=events[i].uptime;e["mask"]=events[i].mask;e["previous"]=events[i].previous;e["reason"]=events[i].reason;}
  String out;serializeJson(d,out);return out;
}
inline bool proSelfTest(){
  DeviceConfig c;c.alertHoldSeconds=3;c.temperatureHigh=35;c.humidityLow=30;c.humidityHigh=80;
  AlertEngine e;
  if(e.update(36,60,true,c,0)!=0||e.update(36,60,true,c,2999)!=0||e.update(36,60,true,c,3000)!=1)return false;
  if(e.update(34.5,60,true,c,4000)!=1||e.update(34,60,true,c,5000)!=0)return false;
  e=AlertEngine{};e.update(30,85,true,c,0);if(e.update(30,85,true,c,3000)!=4||e.update(30,78,true,c,4000)!=4||e.update(30,77,true,c,5000)!=0)return false;
  e=AlertEngine{};e.update(NAN,NAN,false,c,0);e.update(NAN,NAN,false,c,1000);e.update(NAN,NAN,false,c,2000);
  if(e.update(NAN,NAN,false,c,5000)!=8||e.update(30,60,true,c,6000)!=0)return false;
  c.alertsEnabled=false;return e.update(60,99,true,c,7000)==0;
}
