from pathlib import Path
p=Path('environment_test/portal_config.h');s=p.read_text();s=s.replace('SENSOR_STATS, ALERT_STATUS };','SENSOR_STATS, ALERT_STATUS, NETWORK_IP };').replace('kind > ALERT_STATUS','kind > NETWORK_IP');p.write_text(s)
p=Path('environment_test/station_main.h');s=p.read_text();s=s.replace('else if(screen.kind==ALERT_STATUS)showAlertLines();','''else if(screen.kind==NETWORK_IP){
    if(WiFi.status()==WL_CONNECTED){printLine(0,"WiFi IP address");printLine(1,WiFi.localIP().toString().c_str());}
    else if(setupAP){printLine(0,"Setup IP address");printLine(1,WiFi.softAPIP().toString().c_str());}
    else{printLine(0,"WiFi: OFFLINE");printLine(1,"No IP assigned");}
  }
  else if(screen.kind==ALERT_STATUS)showAlertLines();''');s=s.replace('configJson=encodeConfig(deviceConfig);page=firstScreen();beginPro();','''bool hasIP=false;for(uint8_t i=0;i<deviceConfig.count;++i)if(deviceConfig.screens[i].kind==NETWORK_IP)hasIP=true;
  if(!hasIP&&deviceConfig.count<MAX_SCREENS){auto &screen=deviceConfig.screens[deviceConfig.count++];screen=ScreenConfig{};screen.kind=NETWORK_IP;strlcpy(screen.title,"Current IP address",sizeof(screen.title));++deviceConfig.revision;settings.putString("ui",encodeConfig(deviceConfig));}
  configJson=encodeConfig(deviceConfig);page=firstScreen();beginPro();''');p.write_text(s)
p=Path('environment_test/portal_web.h');s=p.read_text();needle='  portalServer.on("/api/wifi", HTTP_POST, []() {';s=s.replace(needle,'''  portalServer.on("/api/wifi/scan", HTTP_POST, []() {
    int result=WiFi.scanComplete();
    if(result!=WIFI_SCAN_RUNNING){WiFi.scanDelete();result=WiFi.scanNetworks(true);}
    if(result==WIFI_SCAN_FAILED){portalError(503,"Could not start Wi-Fi scan. Retry shortly.");return;}
    portalServer.sendHeader("Cache-Control","no-store");
    portalServer.send(202,"application/json","{\\"scanning\\":true}");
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
'''+needle);p.write_text(s)
p=Path('web/pro.js');s=p.read_text();s+='''
// Network tools use an asynchronous scan; credentials are never included in results.
templates.push({kind:9,name:'Current IP address',desc:'Live Wi-Fi IP, setup access-point IP, or offline status.',lines:['WiFi IP address','192.168.7.22']});
$('wifiForm').insertAdjacentHTML('beforebegin',`<div class="form-section"><button type="button" class="btn soft" id="scanWifi">${icon('wifi',true)}Scan nearby Wi-Fi</button><p class="hint" id="scanWifiStatus" role="status">Find nearby 2.4 GHz networks, then select a name below.</p><div id="wifiNetworks" class="detail-list"></div></div>`);
let wifiScanGeneration=0;
$('scanWifi').onclick=async()=>{
 const generation=++wifiScanGeneration,b=$('scanWifi');b.disabled=true;
 $('wifiNetworks').replaceChildren();$('scanWifiStatus').textContent='Scanning nearby networks…';
 try{
  await api('/api/wifi/scan',{});
  let result;
  for(let attempt=0;attempt<30;attempt++){
   await new Promise(resolve=>setTimeout(resolve,500));
   result=await api('/api/wifi/scan');if(!result.scanning)break;
  }
  if(generation!==wifiScanGeneration)return;
  if(result.scanning)throw new Error('Scan timed out. Please retry.');
  const unique=new Map();for(const n of result.networks||[])if(!unique.has(n.ssid)||unique.get(n.ssid).rssi<n.rssi)unique.set(n.ssid,n);
  const networks=[...unique.values()].sort((a,b)=>b.rssi-a.rssi);
  $('scanWifiStatus').textContent=networks.length?`${networks.length} networks found. Select one to fill its name.`:'No visible networks found. Retry or enter a name manually.';
  for(const n of networks){const row=document.createElement('button');row.type='button';row.className='btn wide-btn';row.style.marginBottom='8px';row.textContent=`${n.ssid} · ${n.rssi} dBm · ${n.open?'Open':'Secured'}`;row.onclick=()=>{$('wifiSsid').value=n.ssid;$('wifiPassword').value='';$('wifiPassword').focus();notify('Network selected. Enter its password, then save to connect.');};$('wifiNetworks').append(row);}
 }catch(err){$('scanWifiStatus').textContent=err.message;}finally{b.disabled=false;}
};
''';p.write_text(s)
p=Path('web/index.html');s=p.read_text().replace("'Dong thu nhat'","'First line'").replace("'Dong thu hai'","'Second line'").replace("'thermo','info'][t.kind]","'thermo','info','wifi'][t.kind]");p.write_text(s)
