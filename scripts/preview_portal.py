"""Local UI preview only. All preview readings are explicitly simulated."""
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from pathlib import Path
import json, time

ROOT=Path(__file__).resolve().parents[1]
config={"schema":1,"revision":1,"name":"Preview · simulated readings","location":"Quy Nhon Nam, Gia Lai","latitude":13.7564,"longitude":109.2122,"weatherMinutes":15,"backlight":True,"autoSeconds":0,"homeSeconds":0,
"screens":[{"kind":kind,"hour":hour,"enabled":True,"title":title,"line1":"","line2":""} for kind,hour,title in [(0,1,"Vietnamese calendar"),(2,1,"Current weather"),(3,1,"Dự báo hours +1"),(3,2,"Dự báo hours +2"),(4,1,"Indoor environment"),(5,1,"Device status")]]}
active=0
config['pro']={'alertsEnabled':True,'temperatureHigh':35,'humidityLow':30,'humidityHigh':80,'holdSeconds':30,'nightEnabled':False,'nightStart':1320,'nightEnd':360}
class Handler(SimpleHTTPRequestHandler):
 def __init__(self,*args,**kwargs): super().__init__(*args,directory=str(ROOT/'web'),**kwargs)
 def log_message(self,*args): pass
 def reply(self,obj,status=200):
  body=json.dumps(obj,ensure_ascii=False).encode();self.send_response(status);self.send_header('Content-Type','application/json; charset=utf-8');self.send_header('Content-Length',str(len(body)));self.end_headers();self.wfile.write(body)
 def do_GET(self):
  if self.path=='/' or self.path.startswith('/#'):
   source=(ROOT/'web/index.html').read_text(encoding='utf-8')
   if (ROOT/'web/pro.css').exists():source=source.replace('</head>','<style>'+(ROOT/'web/pro.css').read_text(encoding='utf-8')+'</style></head>')
   if (ROOT/'web/pro.js').exists():source=source.replace('</body>','<script>'+(ROOT/'web/pro.js').read_text(encoding='utf-8')+'</script></body>')
   body=source.encode();self.send_response(200);self.send_header('Content-Type','text/html; charset=utf-8');self.send_header('Content-Length',str(len(body)));self.end_headers();self.wfile.write(body);return
  if self.path.startswith('/api/history?'):
   now=int(time.time());points=[[now-(23-i)*60,1000+i*60,30+(i%7)*.2,60+i%5] for i in range(24)]
   return self.reply({'capacity':1440,'stored':24,'samplesInRange':24,'validSamples':24,'points':points,'stats':{'tempMin':30,'tempMax':31.2,'tempAvg':30.6,'humMin':60,'humMax':64,'humAvg':62}})
  if self.path=='/api/alerts':return self.reply({'active':0,'events':[]})
  if self.path=='/api/config': return self.reply(config)
  if self.path=='/api/state':
   now=int(time.time());return self.reply({'mock':True,'config':config,'uptime':12345,'freeHeap':170000,'timeValid':True,'epoch':now,'activeIndex':active,'activeTitle':config['screens'][active]['title'],'lcdOnline':True,'lcd':['08:30 18/11/26','L:10/10/2026'],'sensor':{'ok':True,'temperature':32.4,'humidity':64},'network':{'connected':True,'ssid':'Preview network','ip':'127.0.0.1:8765','rssi':-51,'ap':False,'apIp':'192.168.4.1'},'weather':{'valid':True,'temperature':24.3,'humidity':93,'code':2,'day':False,'stale':False,'observedAt':now,'hours':[{'at':now+3600*i,'temperature':24-i*.2,'rain':20+i*7,'code':2 if i<4 else 61,'day':False} for i in range(1,7)]}})
  if self.path.startswith('/fonts/'):
   self.path=self.path.replace('/fonts/','/fonts/manrope-')
  return super().do_GET()
 def do_POST(self):
  global config,active
  d=json.loads(self.rfile.read(int(self.headers.get('Content-Length',0))))
  if self.path=='/api/config':
   d['revision']=config['revision']+1;config=d;active=min(active,len(config['screens'])-1);return self.reply({'ok':True,'config':config})
  if self.path=='/api/action':active=(active+1)%len(config['screens']) if d['action']=='next' else d['index']
  return self.reply({'ok':True})
if __name__=='__main__':
 print('SIMULATED preview: http://127.0.0.1:8765',flush=True)
 ThreadingHTTPServer(('127.0.0.1',8765),Handler).serve_forever()
