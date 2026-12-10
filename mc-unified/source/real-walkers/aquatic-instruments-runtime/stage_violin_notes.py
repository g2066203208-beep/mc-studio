#!/usr/bin/env python3
"""Stage verified Iowa violin string-specific recordings, not pitch-substituted notes."""
import hashlib,json,subprocess,sys,zipfile
from pathlib import Path
import numpy as np
src,out=map(Path,sys.argv[1:]);dest=out/'assets/aquaticorchestra'
events=dest/'sounds.json'; db=json.loads(events.read_text())
bank=dest/'sounds/live/violin';bank.mkdir(parents=True,exist_ok=True)
bases=dict(zip('GDAE',(55,62,69,76)))
rows=json.loads((src/'source-audit.json').read_text())['recordings']
seen=set()
for r in rows:
 s='GDAE'.index(r['string']);n=r['midi'];f=n-bases[r['string']]
 mode=r['mode']
 if not 0<=f<=7 or not r['verified'] or (s==1 and f==4):continue
 seen.add((mode,s,f))
 with zipfile.ZipFile(src/r['zip']) as z:raw=z.read(r['file'])
 assert hashlib.sha256(raw).hexdigest()==r['sha256']
 sr=24000
 a=np.frombuffer(subprocess.check_output(['ffmpeg','-nostdin','-v','error','-threads','1','-i','pipe:0','-ac','1','-ar',str(sr),'-f','f32le','-'],
      input=raw),'<f4')
 error=r['median_cents']
 if mode=='arco':
    p=440*2**((n-69)/12);f0=p*2**(error/1200)
    start=int(.32*sr);endat=int(.94*sr);period=round(sr/f0);l=max(150,period*9)
    head=a[start:start+l]
    def seam(i):
     b=a[i:i+l];return np.dot(head,b)/(np.linalg.norm(head)*np.linalg.norm(b)+1e-12)
    end=max(range(endat-period*3,endat+period*3+1),key=seam)
    mix=np.linspace(0,1,l)
    x=np.concatenate([a[start+l:end],a[end:end+l]*(1-mix)+head*mix])
 else:
    first=np.flatnonzero(abs(a)>max(.006,.065*max(abs(a))))
    assert len(first)
    i=max(0,first[0]-int(.014*sr));x=a[i:i+int(.70*sr)].copy()
    if len(x)>600:x[-480:]*=np.linspace(1,0,480)
 x=x-x.mean()
 peak=max(abs(x));assert peak>.005
 x=np.asarray(x*min(7,.62/peak),dtype='<f4')
 name=f'{mode}_{s}_{f}'
 subprocess.run(['ffmpeg','-nostdin','-y','-v','error','-f','f32le','-ar',str(sr),'-ac','1','-i','pipe:0',
      '-c:a','libvorbis','-q:a','3',str(bank/(name+'.ogg'))],input=x.tobytes(),check=True)
 db[f'violin.{mode}.{s}.{f}']={'sounds':[{'name':f'aquaticorchestra:live/violin/{name}',
      'stream':False,'pitch':round(2**(-error/1200),8),'attenuation_distance':15}]}
 print(f'Violin {mode} string={s} stop={f} midi={n} calibration {-error:+.2f} cents.')
assert len([i for i in seen if i[0]=='arco'])==31
assert len([i for i in seen if i[0]=='pizz'])==24
assert all((m,s,0) in seen for m in ('arco','pizz') for s in range(4))
events.write_text(json.dumps(db,indent=2)+'\n')
print('Violin 31 bow and 24 pluck takes verified, four independent strings per articulation.')
