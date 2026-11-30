"""Verify the explicitly labelled TEST alert, event stream and five-second LCD window."""
import json,queue,threading,time,urllib.request,sys
from pathlib import Path
BASE=sys.argv[1] if len(sys.argv)>1 else 'http://192.168.7.22'
EVENT_BASE=BASE+':81' if BASE.count(':')==1 else BASE.rsplit(':',1)[0]+':81'
frames=queue.Queue();ready=threading.Event();stop=threading.Event()
def api(path,data=None):
 req=urllib.request.Request(BASE+path,data=None if data is None else json.dumps(data).encode(),headers={} if data is None else {'Content-Type':'application/json'})
 with urllib.request.urlopen(req,timeout=8) as r:return json.load(r)
def listen():
 try:
  with urllib.request.urlopen(EVENT_BASE+'/events',timeout=12) as stream:
   ready.set()
   while not stop.is_set():
    line=stream.readline().decode().strip()
    if line.startswith('data: '):frames.put((time.monotonic(),json.loads(line[6:])))
 except Exception as error:frames.put((time.monotonic(),{'error':str(error)}));ready.set()
original=api('/api/fire');s=api('/api/state');original_index=s['activeIndex']
assert s['diagnostics']['proChecks'] and s['diagnostics']['fireChecks']
if original['active']:raise RuntimeError('Flame input is active. Check module/polarity before running a display test.')
thread=threading.Thread(target=listen,daemon=True);thread.start();assert ready.wait(4)
start=time.monotonic();api('/api/action',{'action':'test-fire'})
event=None
while time.monotonic()-start<3:
 stamp,frame=frames.get(timeout=3)
 if 'error' in frame:raise RuntimeError(frame['error'])
 if frame['sequence']>original['sequence'] and frame['remainingMs']>0:event=(stamp,frame);break
assert event,'No fire event received'
latency=event[0]-start;assert latency<1.0,latency
assert event[1]['source']=='test' and event[1]['remainingMs']>=4000,event[1]
state=api('/api/state');assert 'FIRE ALERT TEST' in state['lcd'][0],state['lcd']
api('/api/action',{'action':'next'})
assert 'FIRE ALERT TEST' in api('/api/state')['lcd'][0],'A screen switch interrupted the priority alert'
time.sleep(5.3)
assert api('/api/fire')['remainingMs']==0
state=api('/api/state');assert 'FIRE' not in state['lcd'][0],state['lcd']
api('/api/action',{'action':'show','index':original_index})
stop.set()
report={'checks':['Firmware Pro and fire timer self-checks passed','Realtime fire event received over SSE','Explicit TEST source rendered on actual LCD','Overlay expired after five seconds and normal LCD returned','Manual screen changes did not interrupt the fire overlay'], 'streamLatencyMs':round(latency*1000,1),'physicalFlameNotTested':True}
Path(__file__).resolve().parents[1].joinpath('fire_validation.json').write_text(json.dumps(report,indent=2))
print(json.dumps(report,indent=2),flush=True)
