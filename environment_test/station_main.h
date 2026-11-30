#pragma once
#include <Wire.h>
#include <DHT.h>
#include <LiquidCrystal_I2C.h>
#include <WiFi.h>
#include <Preferences.h>
#include <time.h>
#include "lunar_calendar.h"
#include "weather.h"
#include "portal_web.h"
#include "english_migration.h"

constexpr uint8_t DHT_PIN=4, SDA_PIN=8, SCL_PIN=9, TOUCH_PIN=6;
Preferences settings;
DeviceConfig deviceConfig;
DHT dht(DHT_PIN,DHT11);
LiquidCrystal_I2C *lcd=nullptr;
WeatherData currentWeather;
String configJson;
uint8_t page=0;
float humidity=NAN,temperature=NAN;
bool displayDirty=true,setupAP=false,wifiWasConnected=false,connectPending=false,longTouchHandled=false;
String pendingSsid,pendingPassword;
unsigned long connectRequestedAt=0,touchStartedAt=0,lastTouchAt=0,lastReadAt=0,lastDisplayAt=0,lastLcdRetryAt=0,lastStateAt=0,lastAdvanceAt=0,setupDisplayUntil=0;
unsigned long alertDisplayUntil=0;
bool actualBacklight=false,nightActive=false;
bool lastFireOverlay=false;
uint32_t lastFireSequence=0;
bool proChecksPassed=false,fireChecksPassed=false;
void applyBacklight();
portMUX_TYPE touchMux=portMUX_INITIALIZER_UNLOCKED;
volatile bool touchPending=false;
volatile uint32_t touchEdgeUs=0;
uint32_t lastAcceptedTouchUs=0;
char lcdShadow[2][16]={};
int lunarDateKey=-1;
LunarDate lunarToday{0,0,0,false};

void ARDUINO_ISR_ATTR onTouchRise(){
  uint32_t at=micros(); portENTER_CRITICAL_ISR(&touchMux);
  touchEdgeUs=at;touchPending=true;portEXIT_CRITICAL_ISR(&touchMux);
}
uint8_t firstScreen(){for(uint8_t i=0;i<deviceConfig.count;++i)if(deviceConfig.screens[i].enabled)return i;return 0;}
void advanceScreen(){
  for(int i=0;i<deviceConfig.count;++i){page=(page+1)%deviceConfig.count;if(deviceConfig.screens[page].enabled)break;}
  lastAdvanceAt=millis();displayDirty=true;
}
void manualInteraction(){lastTouchAt=lastAdvanceAt=millis();setupDisplayUntil=0;alertDisplayUntil=0;applyBacklight();}
void loadWeatherIcons(){
  if(!lcd)return;memset(lcdShadow,0,sizeof(lcdShadow));
  uint8_t icons[7][8]={{4,21,14,31,14,21,4,0},{0,0,6,9,17,31,0,0},{0,6,9,17,31,0,10,20},
    {6,9,17,31,4,12,6,4},{0,14,0,31,0,14,0,0},{4,21,14,4,14,21,4,0},{6,12,24,24,25,15,6,0}};
  for(uint8_t i=0;i<7;++i)lcd->createChar(i+1,icons[i]);
}
void printLine(uint8_t row,const char *text){
  if(!lcd)return;char padded[17];snprintf(padded,sizeof(padded),"%-16.16s",text);uint8_t col=0;
  while(col<16){if(lcdShadow[row][col]==padded[col]){++col;continue;}lcd->setCursor(col,row);
    do{lcd->write((uint8_t)padded[col]);lcdShadow[row][col]=padded[col];++col;}
    while(col<16&&lcdShadow[row][col]!=padded[col]);}
}
void applyBacklight(){
  nightActive=false;time_t epoch=time(nullptr);struct tm local;
  if(deviceConfig.nightEnabled&&epoch>1704067200&&localtime_r(&epoch,&local)){
    int minute=local.tm_hour*60+local.tm_min;int start=deviceConfig.nightStart,end=deviceConfig.nightEnd;
    nightActive=start<end?(minute>=start&&minute<end):(minute>=start||minute<end);
  }
  bool wake=millis()-lastTouchAt<30000;
  bool desired=flameTimer.remaining(millis())>0||(deviceConfig.backlight&&(!nightActive||wake));
  if(lcd&&desired!=actualBacklight){if(desired)lcd->backlight();else lcd->noBacklight();actualBacklight=desired;}
}
void connectLCD(uint8_t address){
  lcd=new LiquidCrystal_I2C(address,16,2);lcd->init();loadWeatherIcons();actualBacklight=false;applyBacklight();displayDirty=true;
  Serial.printf("LCD connected: 0x%02X\n",address);
}
bool weatherOld(){return currentWeather.valid&&(!currentWeather.lastAttemptOK||millis()-currentWeather.receivedMs>30UL*60*1000||time(nullptr)-currentWeather.observedAt>7200);}
int firstForecast(){int i=0;time_t now=time(nullptr);while(i<currentWeather.count&&currentWeather.hours[i].at<=now)++i;return i;}
void showWeatherPage(int forecastIndex){
  if(!currentWeather.valid){printLine(0,"Outdoor weather");printLine(1,WiFi.status()!=WL_CONNECTED?"Waiting for WiFi":(time(nullptr)<1704067200?"Waiting for time":"Loading weather"));return;}
  char line[40];bool old=weatherOld();
  if(forecastIndex<0){
    snprintf(line,sizeof(line),"Outdoor: %4.1fC%s",currentWeather.temp,old?" *":"");printLine(0,line);
    snprintf(line,sizeof(line),"%c %-5s RH:%d%%",weatherIcon(currentWeather.code,currentWeather.day),weatherLabel(currentWeather.code,currentWeather.day),currentWeather.humidity);printLine(1,line);
  }else{
    int index=firstForecast()+forecastIndex;if(index>=currentWeather.count){printLine(0,"Forecast expired");printLine(1,"Waiting for data");return;}
    const HourWeather &hour=currentWeather.hours[index];struct tm local;localtime_r(&hour.at,&local);
    snprintf(line,sizeof(line),"%02d/%02d %02dh %4.1fC%s",local.tm_mday,local.tm_mon+1,local.tm_hour,hour.temp,old?"*":"");printLine(0,line);
    char rain[8];if(hour.rain<0)strlcpy(rain,"--",sizeof(rain));else snprintf(rain,sizeof(rain),"%d%%",hour.rain);
    snprintf(line,sizeof(line),"%c %-5s R:%s",weatherIcon(hour.code,hour.day),weatherLabel(hour.code,hour.day),rain);printLine(1,line);
  }
}
void showAlertLines(){
  if(!deviceConfig.alertsEnabled){printLine(0,"Alerts: OFF");printLine(1,"Set up on web");}
  else if(activeAlerts){
    printLine(0,"! ALERT");printLine(1,(activeAlerts&8)?"Sensor error":(activeAlerts&1)?"High temperature":(activeAlerts&4)?"High humidity":"Low humidity");
  }else{printLine(0,"No active alerts");printLine(1,"Monitoring...");}
}
void showPage(){
  if(flameTimer.remaining(millis())){
    printLine(0,flameTimer.test?"FIRE ALERT TEST":"FIRE DETECTED");
    printLine(1,flameTimer.test?"5-second test":"Check area now");return;
  }
  if(setupDisplayUntil&&(int32_t)(setupDisplayUntil-millis())>0){printLine(0,"AP:IOT-CALENDAR");printLine(1,"192.168.4.1");return;}
  if(alertDisplayUntil&&(int32_t)(alertDisplayUntil-millis())>0&&activeAlerts){showAlertLines();return;}
  const ScreenConfig &screen=deviceConfig.screens[page];char line[40];
  if(screen.kind==CALENDAR||screen.kind==CLOCK_SECONDS){
    time_t epoch=time(nullptr);struct tm local;
    if(epoch<1704067200||!localtime_r(&epoch,&local)){printLine(0,setupAP?"AP:IOT-CALENDAR":"Syncing time...");printLine(1,setupAP?"192.168.4.1":"Waiting for NTP");return;}
    if(screen.kind==CLOCK_SECONDS){
      const char *days[]={"Sun","Mon","Tue","Wed","Thu","Fri","Sat"};
      snprintf(line,sizeof(line),"%s %02d/%02d/%02d",days[local.tm_wday],local.tm_mday,local.tm_mon+1,(local.tm_year+1900)%100);printLine(0,line);
      snprintf(line,sizeof(line),"    %02d:%02d:%02d",local.tm_hour,local.tm_min,local.tm_sec);printLine(1,line);return;
    }
    int key=(local.tm_year+1900)*10000+(local.tm_mon+1)*100+local.tm_mday;
    if(key!=lunarDateKey){lunarToday=convertSolar2Lunar(local.tm_mday,local.tm_mon+1,local.tm_year+1900,7.0);lunarDateKey=key;
      Serial.printf("Calendar: %02d/%02d/%04d | Lunar: %02d/%02d/%04d\n",local.tm_mday,local.tm_mon+1,local.tm_year+1900,lunarToday.day,lunarToday.month,lunarToday.year);}
    snprintf(line,sizeof(line),"%02d:%02d %02d/%02d/%02d",local.tm_hour,local.tm_min,local.tm_mday,local.tm_mon+1,(local.tm_year+1900)%100);printLine(0,line);
    snprintf(line,sizeof(line),"L:%02d/%02d/%04d%s",lunarToday.day,lunarToday.month,lunarToday.year,lunarToday.leap?" N":"");printLine(1,line);
  }else if(screen.kind==WEATHER_NOW||screen.kind==FORECAST)showWeatherPage(screen.kind==WEATHER_NOW?-1:screen.hour-1);
  else if(screen.kind==ENVIRONMENT){
    if(isnan(temperature)||isnan(humidity)){printLine(0,"DHT11: ERROR");printLine(1,"Check wiring");}
    else{snprintf(line,sizeof(line),"Temp: %5.1f C",temperature);printLine(0,line);snprintf(line,sizeof(line),"RH: %5.1f %%",humidity);printLine(1,line);}
  }else if(screen.kind==CUSTOM_TEXT){printLine(0,screen.line1);printLine(1,screen.line2);}
  else if(screen.kind==NETWORK_IP){
    if(WiFi.status()==WL_CONNECTED){printLine(0,"WiFi IP address");printLine(1,WiFi.localIP().toString().c_str());}
    else if(setupAP){printLine(0,"Setup IP address");printLine(1,WiFi.softAPIP().toString().c_str());}
    else{printLine(0,"WiFi: OFFLINE");printLine(1,"No IP assigned");}
  }
  else if(screen.kind==ALERT_STATUS)showAlertLines();
  else if(screen.kind==SENSOR_STATS){
    if(!validReadings){printLine(0,"No readings yet");printLine(1,"Waiting sensor");}
    else{snprintf(line,sizeof(line),"T:%.1f-%.1fC",runningTempMin,runningTempMax);printLine(0,line);
      snprintf(line,sizeof(line),"H:%.0f-%.0f%%",runningHumMin,runningHumMax);printLine(1,line);}
  }
  else{
    if(setupAP&&WiFi.status()!=WL_CONNECTED){printLine(0,"AP:IOT-CALENDAR");printLine(1,"192.168.4.1");}
    else{String network=WiFi.status()==WL_CONNECTED?"WiFi:"+WiFi.SSID():"WiFi: OFFLINE";printLine(0,network.c_str());
      snprintf(line,sizeof(line),"DHT:%s %lus",(isnan(temperature)||isnan(humidity))?"ERR":"OK",millis()/1000);printLine(1,line);}
  }
}
String readableLcd(uint8_t row){
  String out;const char *glyphs[]={" ","☀","☁","☂","ϟ","≋","❄","☾"};
  for(int i=0;i<16;++i){uint8_t c=lcdShadow[row][i];if(c<8)out+=glyphs[c];else out+=(char)c;}return out;
}
void publishPortalState(){
  if(!portalReady)return;JsonDocument d;
  d["uptime"]=millis()/1000;d["freeHeap"]=ESP.getFreeHeap();d["timeValid"]=time(nullptr)>1704067200;d["epoch"]=(int64_t)time(nullptr);
  d["activeIndex"]=page;d["activeTitle"]=deviceConfig.screens[page].title;d["lcdOnline"]=lcd!=nullptr;
  d["pro"]["activeAlerts"]=activeAlerts;d["pro"]["historyCount"]=historyCount;
  d["pro"]["nightActive"]=nightActive;d["pro"]["backlightEffective"]=actualBacklight;
  uint32_t idleMs=millis()-lastTouchAt;
  d["pro"]["touchIdleSeconds"]=idleMs/1000;
  d["pro"]["wakeSeconds"]=(nightActive&&deviceConfig.backlight&&idleMs<30000)?(30000-idleMs+999)/1000:0;
  d["pro"]["readings"]=validReadings;
  d["diagnostics"]["proChecks"]=proChecksPassed;d["diagnostics"]["fireChecks"]=fireChecksPassed;
  JsonDocument fireDoc;deserializeJson(fireDoc,fireJson(readFireSnapshot()));d["fire"].set(fireDoc.as<JsonVariantConst>());
  if(validReadings){d["pro"]["tempMin"]=runningTempMin;d["pro"]["tempMax"]=runningTempMax;d["pro"]["humMin"]=runningHumMin;d["pro"]["humMax"]=runningHumMax;}
  JsonArray lines=d["lcd"].to<JsonArray>();lines.add(readableLcd(0));lines.add(readableLcd(1));
  d["sensor"]["ok"]=isfinite(temperature)&&isfinite(humidity);
  if(isfinite(temperature)&&isfinite(humidity)){d["sensor"]["temperature"]=temperature;d["sensor"]["humidity"]=humidity;}
  bool connected=WiFi.status()==WL_CONNECTED;auto net=d["network"].to<JsonObject>();net["connected"]=connected;
  net["ssid"]=connected?WiFi.SSID():"";net["ip"]=connected?WiFi.localIP().toString():"";net["rssi"]=connected?WiFi.RSSI():0;net["ap"]=setupAP;net["apIp"]="192.168.4.1";
  auto w=d["weather"].to<JsonObject>();w["valid"]=currentWeather.valid;
  if(currentWeather.valid){
    w["temperature"]=currentWeather.temp;w["humidity"]=currentWeather.humidity;w["code"]=currentWeather.code;w["day"]=currentWeather.day;w["stale"]=weatherOld();w["observedAt"]=(int64_t)currentWeather.observedAt;
    auto hours=w["hours"].to<JsonArray>();int first=firstForecast();
    for(int i=first;i<currentWeather.count&&i<first+6;++i){const HourWeather &h=currentWeather.hours[i];auto hour=hours.add<JsonObject>();
      hour["at"]=(int64_t)h.at;hour["temperature"]=h.temp;hour["code"]=h.code;hour["day"]=h.day;if(h.rain>=0)hour["rain"]=h.rain;else hour["rain"]=nullptr;}
  }
  JsonDocument configDoc;deserializeJson(configDoc,configJson);d["config"].set(configDoc.as<JsonVariantConst>());
  String json;serializeJson(d,json);cachePortal(json,configJson);lastStateAt=millis();
}
void startSetupAP(){
  if(!setupAP){WiFi.mode(WIFI_AP_STA);setupAP=WiFi.softAP("IOT-CALENDAR","lichviet123");if(setupAP)Serial.println("Setup portal: http://192.168.4.1 (IOT-CALENDAR)");}
}
void serviceFlame(){
  flameTriggerLevel=deviceConfig.flameActiveLow?LOW:HIGH;
  bool pulse;uint32_t edge;
  portENTER_CRITICAL(&flameMux);pulse=flamePulse;edge=flameEdgeUs;flamePulse=false;portEXIT_CRITICAL(&flameMux);
  flameTimer.update(digitalRead(FLAME_PIN)==flameTriggerLevel,pulse,deviceConfig.flameEnabled,millis());
  publishFireSnapshot(deviceConfig.flameEnabled,deviceConfig.flameActiveLow);
  bool overlay=flameTimer.remaining(millis())>0;
  bool newEvent=flameTimer.sequence!=lastFireSequence;
  if(newEvent||overlay!=lastFireOverlay){
    uint32_t renderStart=micros();applyBacklight();showPage();lastDisplayAt=millis();displayDirty=false;
    if(newEvent)Serial.printf("FIRE %s seq=%lu dispatch=%lu us LCD=%lu us\n",flameTimer.test?"TEST":"SENSOR",(unsigned long)flameTimer.sequence,
      (unsigned long)(pulse?renderStart-edge:0),(unsigned long)(micros()-renderStart));
    lastFireSequence=flameTimer.sequence;lastFireOverlay=overlay;publishPortalState();
  }
}
void beginNetwork(){
  WiFi.mode(WIFI_STA);WiFi.setAutoReconnect(true);String ssid=settings.getString("ssid",""),password=settings.getString("password","");
  if(ssid.length())WiFi.begin(ssid.c_str(),password.c_str());else startSetupAP();
}
void processPortalCommand(){
  static PortalCommand command;if(!portalQueue||xQueueReceive(portalQueue,&command,0)!=pdTRUE)return;
  int status=200;String error;
  if(command.kind==SAVE_SETTINGS){
    if(command.config.revision!=deviceConfig.revision){status=409;error="Settings changed elsewhere. Reload before saving.";}
    else{
      command.config.revision=deviceConfig.revision+1;migrateEnglish(command.config);String next=encodeConfig(command.config);
      if(settings.putString("ui",next)!=next.length()){status=500;error="Could not save to station memory. Please retry.";}
      else{
        bool alarmChanged=deviceConfig.alertsEnabled!=command.config.alertsEnabled||deviceConfig.temperatureHigh!=command.config.temperatureHigh||
          deviceConfig.humidityLow!=command.config.humidityLow||deviceConfig.humidityHigh!=command.config.humidityHigh||deviceConfig.alertHoldSeconds!=command.config.alertHoldSeconds;
        deviceConfig=command.config;if(alarmChanged)alertEngine=AlertEngine{};
        configJson=next;if(page>=deviceConfig.count||!deviceConfig.screens[page].enabled)page=firstScreen();
        configureWeather(deviceConfig.latitude,deviceConfig.longitude,deviceConfig.weatherMinutes);
        if(weatherMutex&&xSemaphoreTake(weatherMutex,0)==pdTRUE){currentWeather=weatherData;xSemaphoreGive(weatherMutex);}
        applyBacklight();manualInteraction();displayDirty=true;Serial.printf("Portal config saved, revision %lu\n",(unsigned long)deviceConfig.revision);}
    }
  }else if(command.kind==SET_WIFI){
    size_t ssidSaved=settings.putString("ssid",command.ssid);
    size_t passwordSaved=settings.putString("password",command.password);
    if(ssidSaved!=strlen(command.ssid)||passwordSaved!=strlen(command.password)){status=500;error="Could not save Wi-Fi settings.";}
    else{pendingSsid=command.ssid;pendingPassword=command.password;connectPending=true;connectRequestedAt=millis();memset(command.password,0,sizeof(command.password));}
  }else if(command.kind==NEXT_SCREEN){manualInteraction();advanceScreen();}
  else if(command.kind==TEST_FIRE){
    flameTimer.trigger(millis(),!flameTimer.active);publishFireSnapshot(deviceConfig.flameEnabled,deviceConfig.flameActiveLow);
    applyBacklight();displayDirty=true;
  }
  else if(command.kind==SHOW_SCREEN){
    if(command.index<0||command.index>=deviceConfig.count||!deviceConfig.screens[command.index].enabled){status=400;error="The requested screen is missing or disabled.";}
    else{page=command.index;manualInteraction();displayDirty=true;}
  }
  if(displayDirty){showPage();displayDirty=false;lastDisplayAt=millis();}publishPortalState();finishPortalCommand(command.id,status,error.c_str());
}
void setup(){
  Serial.begin(115200);Serial.setTxTimeoutMs(1);delay(1500);Serial.println("\nIOT station: local Manrope portal, SDA=8 SCL=9 DHT=4 TOUCH=6 FLAME=7");
  settings.begin("calendar",false);defaultConfig(deviceConfig);String saved=settings.getString("ui","");
  if(saved.length()){JsonDocument d;DeviceConfig loaded;String error;if(!deserializeJson(d,saved)&&decodeConfig(d.as<JsonVariantConst>(),loaded,error))deviceConfig=loaded;else Serial.println("Stored config invalid; defaults loaded.");}
  if(migrateEnglish(deviceConfig)){++deviceConfig.revision;settings.putString("ui",encodeConfig(deviceConfig));}
  bool hasIP=false;for(uint8_t i=0;i<deviceConfig.count;++i)if(deviceConfig.screens[i].kind==NETWORK_IP)hasIP=true;
  if(!hasIP&&deviceConfig.count<MAX_SCREENS){auto &screen=deviceConfig.screens[deviceConfig.count++];screen=ScreenConfig{};screen.kind=NETWORK_IP;strlcpy(screen.title,"Current IP address",sizeof(screen.title));++deviceConfig.revision;settings.putString("ui",encodeConfig(deviceConfig));}
  configJson=encodeConfig(deviceConfig);page=firstScreen();beginPro();
  proChecksPassed=proSelfTest();fireChecksPassed=fireSelfTest();
  Serial.println(proChecksPassed?"Pro checks: PASS (hold, hysteresis, sensor fault, disable)":"Pro checks: FAILED");
  Serial.println(fireChecksPassed?"Fire checks: PASS (5 seconds, rearm, test source)":"Fire checks: FAILED");
  Wire.begin(SDA_PIN,SCL_PIN);Wire.setClock(100000);Wire.setTimeOut(50);
  for(uint8_t a=1;a<127;++a){Wire.beginTransmission(a);if(Wire.endTransmission()==0&&((a>=0x20&&a<=0x27)||(a>=0x38&&a<=0x3F))){connectLCD(a);break;}}
  dht.begin();delay(2000);pinMode(TOUCH_PIN,INPUT_PULLDOWN);attachInterrupt(digitalPinToInterrupt(TOUCH_PIN),onTouchRise,RISING);
  pinMode(FLAME_PIN,INPUT_PULLUP);flameTriggerLevel=deviceConfig.flameActiveLow?LOW:HIGH;
  attachInterrupt(digitalPinToInterrupt(FLAME_PIN),onFlameEdge,CHANGE);
  lastReadAt=millis()-3000;lastTouchAt=lastAdvanceAt=millis();beginNetwork();beginWeather();configureWeather(deviceConfig.latitude,deviceConfig.longitude,deviceConfig.weatherMinutes);
  beginPortal();beginFireEvents();showPage();publishPortalState();
}
void loop(){
  serviceFlame();
  unsigned long now=millis();bool pressed;uint32_t edgeUs;
  portENTER_CRITICAL(&touchMux);pressed=touchPending;edgeUs=touchEdgeUs;touchPending=false;portEXIT_CRITICAL(&touchMux);
  if(pressed&&(!lastAcceptedTouchUs||uint32_t(edgeUs-lastAcceptedTouchUs)>=120000)){
    lastAcceptedTouchUs=edgeUs;touchStartedAt=now;longTouchHandled=false;manualInteraction();advanceScreen();uint32_t start=micros();showPage();lastDisplayAt=millis();displayDirty=false;
    Serial.printf("TOUCH page %u: dispatch=%lu us, LCD=%lu us\n",page+1,(unsigned long)(start-edgeUs),(unsigned long)(micros()-start));return;
  }
  if(digitalRead(TOUCH_PIN)&&lastAcceptedTouchUs&&!longTouchHandled&&now-touchStartedAt>=5000){startSetupAP();setupDisplayUntil=millis()+15000;longTouchHandled=true;displayDirty=true;}
  processPortalCommand();
  now=millis();
  if(!lcd&&now-lastLcdRetryAt>=5000){lastLcdRetryAt=now;Wire.beginTransmission(0x27);if(Wire.endTransmission()==0)connectLCD(0x27);}
  if(connectPending&&now-connectRequestedAt>=1200){WiFi.begin(pendingSsid.c_str(),pendingPassword.c_str());pendingPassword="";connectPending=false;}
  bool connected=WiFi.status()==WL_CONNECTED;
  if(connected&&!wifiWasConnected){configTime(7*3600,0,"pool.ntp.org","time.google.com","time.cloudflare.com");Serial.printf("Configuration portal: http://%s\n",WiFi.localIP().toString().c_str());
    if(setupAP){WiFi.softAPdisconnect(true);WiFi.mode(WIFI_STA);setupAP=false;}displayDirty=true;}
  wifiWasConnected=connected;if(!connected&&!setupAP&&now>30000)startSetupAP();
  if(now-lastReadAt>=3000&&now-lastTouchAt>=250){lastReadAt=now;humidity=dht.readHumidity();temperature=dht.readTemperature();
    uint8_t before=activeAlerts;recordEnvironment(temperature,humidity,deviceConfig,millis());
    if(activeAlerts&~before)alertDisplayUntil=millis()+5000;
    Serial.printf("DHT: %.1fC %.1f%% | uptime %lus\n",temperature,humidity,millis()/1000);displayDirty=true;}
  if(now-lastStateAt>=1000){if(weatherMutex&&xSemaphoreTake(weatherMutex,0)==pdTRUE){currentWeather=weatherData;xSemaphoreGive(weatherMutex);}publishPortalState();}
  now=millis();
  bool homeDue=deviceConfig.homeSeconds&&now-lastTouchAt>=deviceConfig.homeSeconds*1000UL;
  if(homeDue){if(page!=firstScreen()){page=firstScreen();displayDirty=true;}}
  else if(deviceConfig.autoSeconds&&now-lastAdvanceAt>=deviceConfig.autoSeconds*1000UL)advanceScreen();
  if(displayDirty||now-lastDisplayAt>=1000){applyBacklight();showPage();lastDisplayAt=now;displayDirty=false;}
  delay(1);
}
