import json,time,urllib.request
from pathlib import Path
base='http://192.168.7.17'
def api(path,data=None):
 req=urllib.request.Request(base+path,data=None if data is None else json.dumps(data).encode(),headers={} if data is None else {'Content-Type':'application/json'})
 with urllib.request.urlopen(req,timeout=8) as r:return json.load(r)
s=api('/api/state'); original=s['activeIndex']; c=api('/api/config');index=next(i for i,x in enumerate(c['screens']) if x['kind']==9)
api('/api/action',{'action':'show','index':index});time.sleep(1.1);s=api('/api/state');assert s['lcd'][0].strip()=='WiFi IP address',s['lcd'];assert s['lcd'][1].strip()==s['network']['ip'],s['lcd']
api('/api/wifi/scan',{});started=time.monotonic()
while True:
 result=api('/api/wifi/scan')
 if not result['scanning']:break
 assert time.monotonic()-started<20
 time.sleep(.5)
assert isinstance(result['networks'],list)
assert all(set(x)=={'ssid','rssi','open'} for x in result['networks'])
s=api('/api/state');assert s['network']['connected'];assert s['diagnostics']['fireChecks'] and s['diagnostics']['proChecks']
api('/api/action',{'action':'show','index':index})
report={'ip':s['network']['ip'],'checks':['New IP template preserved and available','LCD IP matches actual station IP','Asynchronous Wi-Fi scan completed','Wi-Fi remained connected after scan','Results expose SSID/signal/security only','Pro and flame self-checks passed'],'networkCount':len(result['networks']),'scanSeconds':round(time.monotonic()-started,2)}
Path('network_validation.json').write_text(json.dumps(report,indent=2));print(json.dumps(report,indent=2))
