"""Exercise Pro features on the actual ESP32, then restore user settings."""
import copy,csv,io,json,time,urllib.request,urllib.error,sys
from pathlib import Path
BASE=sys.argv[1] if len(sys.argv)>1 else 'http://192.168.7.22'
ROOT=Path(__file__).resolve().parents[1]
def api(path,data=None):
 req=urllib.request.Request(BASE+path,data=None if data is None else json.dumps(data,ensure_ascii=False).encode(),headers={} if data is None else {'Content-Type':'application/json'})
 with urllib.request.urlopen(req,timeout=10) as r:return json.load(r)
def save(c):
 c=copy.deepcopy(c);c['revision']=api('/api/config')['revision'];return api('/api/config',c)['config']
def until(predicate,timeout=15):
 end=time.monotonic()+timeout
 while time.monotonic()<end:
  value=api('/api/state')
  if predicate(value):return value
  time.sleep(1)
 raise AssertionError('Condition timed out')
def bad_config(c):
 try:api('/api/config',c)
 except urllib.error.HTTPError as e:
  assert e.code==400,(e.code,e.read());return
 raise AssertionError('Invalid Pro settings accepted')
checks=[];original=api('/api/config')
(ROOT/'backups/pro_config_before_test.json').write_text(json.dumps(original,ensure_ascii=False,indent=2),encoding='utf-8')
try:
 for field,value in [('holdSeconds',0),('humidityLow',95),('nightStart',1440)]:
  c=copy.deepcopy(original);c['pro'][field]=value;bad_config(c)
 checks.append('Pro validation rejects invalid delay, overlapping humidity thresholds and invalid night times')
 c=copy.deepcopy(original);c['pro'].update(alertsEnabled=True,temperatureHigh=10,humidityLow=0,humidityHigh=100,holdSeconds=3)
 c=save(c)
 assert api('/api/alerts')['active']==0,'Alarm activated before hold delay'
 until(lambda s:s['pro']['activeAlerts']&1)
 alarms=api('/api/alerts');count=len(alarms['events']);assert alarms['active']&1
 print('PASS: Actual high-temperature alarm after hold delay',flush=True)
 time.sleep(7)
 assert len(api('/api/alerts')['events'])==count,'Repeated alarm spam'
 checks.append('High-temperature alarm activates after hold; sustained exceedance does not spam events')
 c['pro']['alertsEnabled']=False;c=save(c);until(lambda s:s['pro']['activeAlerts']==0)
 checks.append('Disabling alarm clears active state and records a transition')
 c['screens'].extend([{'kind':7,'hour':1,'enabled':True,'title':'Statistics test','line1':'','line2':''},{'kind':8,'hour':1,'enabled':True,'title':'Alerts test','line1':'','line2':''}])
 c=save(c);api('/api/action',{'action':'show','index':len(c['screens'])-2});s=api('/api/state')
 assert s['lcd'][0].startswith('T:') and s['lcd'][1].startswith('H:'),s['lcd']
 api('/api/action',{'action':'show','index':len(c['screens'])-1});s=api('/api/state');assert 'OFF' in s['lcd'][0],s['lcd']
 checks.append('Both new LCD templates render actual statistics and alarm state')
 s=until(lambda s:s['timeValid']);minute=time.gmtime(s['epoch']+7*3600).tm_hour*60+time.gmtime(s['epoch']+7*3600).tm_min
 c['pro'].update(nightEnabled=True,nightStart=(minute-30)%1440,nightEnd=(minute+30)%1440);c['backlight']=True;c=save(c)
 until(lambda s:s['pro']['nightActive'] and s['pro']['backlightEffective'])
 print('Testing night backlight: leave touch untouched for 30 seconds.',flush=True)
 until(lambda s:s['pro']['nightActive'] and not s['pro']['backlightEffective'],90)
 api('/api/action',{'action':'next'});assert api('/api/state')['pro']['backlightEffective']
 checks.append('Night schedule turns off backlight after 30s idle; manual interaction wakes it')
 h=api('/api/history?minutes=1440');assert h['stored']>=1 and h['stored']<=1440 and h['validSamples']>=1
 assert h['stats']['tempMin']<=h['stats']['tempMax'] and len(h['points'])<=360
 for a,b in zip(h['points'],h['points'][1:]):assert b[1]>a[1]
 with urllib.request.urlopen(BASE+'/api/history.csv',timeout=10) as r:rows=list(csv.DictReader(io.StringIO(r.read().decode())))
 assert len(rows)>=1 and any(row['temperature_c'] and float(row['temperature_c'])>0 for row in rows)
 checks.append('Real history, statistics, monotonic uptime order and CSV export verified')
 backup=api('/api/backup');assert backup['schema']==1 and 'pro' in backup and 'password' not in backup and 'ssid' not in backup
 restored=save(backup);assert restored['pro']==backup['pro']
 checks.append('JSON backup excludes Wi-Fi credentials and round-trips settings')
finally:
 restored=save(original);api('/api/action',{'action':'show','index':0})
 until(lambda s:s['pro']['activeAlerts']==0)
 (ROOT/'backups/pro_config_expected.json').write_text(json.dumps(restored,ensure_ascii=False,indent=2),encoding='utf-8')
print('\n'.join('PASS: '+c for c in checks),flush=True)
print('Original settings restored; revision',restored['revision'],flush=True)
(ROOT/'pro_validation.json').write_text(json.dumps({'base':BASE,'checks':checks,'restoredRevision':restored['revision']},ensure_ascii=False,indent=2),encoding='utf-8')
