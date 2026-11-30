"""Integration checks against the connected ESP32; restore its original settings."""
import copy, gzip, json, sys, time, urllib.request, urllib.error
from pathlib import Path
BASE=sys.argv[1] if len(sys.argv)>1 else 'http://192.168.7.22'
ROOT=Path(__file__).resolve().parents[1]
def api(path,data=None):
 req=urllib.request.Request(BASE+path,data=None if data is None else json.dumps(data,ensure_ascii=False).encode(),headers={} if data is None else {'Content-Type':'application/json'})
 with urllib.request.urlopen(req,timeout=10) as r:return json.load(r)
def expect_error(data,status):
 try:api('/api/config',data)
 except urllib.error.HTTPError as e:
  assert e.code==status,(e.code,e.read());return
 raise AssertionError('Invalid configuration was accepted')

original=api('/api/config')
(ROOT/'backups'/'portal_config_before_test.json').write_text(json.dumps(original,ensure_ascii=False,indent=2),encoding='utf-8')
checks=[]
try:
 with urllib.request.urlopen(BASE+'/',timeout=10) as r:
  html=gzip.decompress(r.read()) if r.headers.get('Content-Encoding')=='gzip' else r.read()
  assert b'Manrope' in html and b'/api/config' in html
 for weight in [400,500,600,700]:
  with urllib.request.urlopen(BASE+f'/fonts/{weight}.woff2',timeout=10) as r:assert r.read()[:4]==b'wOF2'
 checks.append('HTML gzip and all four offline Manrope fonts served by ESP32')
 bad=copy.deepcopy(original)
 for screen in bad['screens']:screen['enabled']=False
 expect_error(bad,400)
 bad=copy.deepcopy(original);bad['latitude']=100;expect_error(bad,400)
 bad=copy.deepcopy(original);bad['screens']*=2;expect_error(bad,400)
 assert api('/api/config')['revision']==original['revision']
 checks.append('Rejected all-disabled screens, invalid coordinates and >16 screens without saving')
 test=copy.deepcopy(original)
 test['screens'].insert(1,{'kind':6,'hour':1,'enabled':True,'title':'Template test','line1':'PORTAL TEST','line2':'Saved from web'})
 test['screens'][2]['enabled']=False
 result=api('/api/config',test)['config'];assert result['revision']==original['revision']+1
 api('/api/action',{'action':'show','index':1})
 state=api('/api/state');assert state['lcd'][0].strip()=='PORTAL TEST',state['lcd']
 assert state['lcd'][1].strip()=='Saved from web'
 checks.append('Added custom template, reordered playlist and displayed both custom rows on actual LCD')
 api('/api/action',{'action':'next'})
 state=api('/api/state');assert state['activeIndex']==3,state['activeIndex']
 checks.append('Next-screen action skipped disabled screen')
 expect_error(test,409)
 checks.append('Rejected stale configuration revision')
 bad=copy.deepcopy(result);bad['screens'][1]['line1']='Chữ có dấu';expect_error(bad,400)
 checks.append('Rejected unsupported custom LCD characters')
 for _ in range(12):
  state=api('/api/state');assert state['sensor']['ok'];assert state['freeHeap']>50000
 assert state['network']['connected']
 checks.append('Repeated live reads succeeded while sensor and Wi-Fi remained active')
finally:
 current=api('/api/config');restore=copy.deepcopy(original);restore['revision']=current['revision']
 restored=api('/api/config',restore)['config']
 api('/api/action',{'action':'show','index':0})
 (ROOT/'backups'/'portal_config_expected.json').write_text(json.dumps(restored,ensure_ascii=False,indent=2),encoding='utf-8')
print('\n'.join('PASS: '+c for c in checks))
print('Original settings restored. Current revision:',restored['revision'])
(ROOT/'portal_validation.json').write_text(json.dumps({'base':BASE,'checks':checks,'restoredRevision':restored['revision']},ensure_ascii=False,indent=2),encoding='utf-8')
