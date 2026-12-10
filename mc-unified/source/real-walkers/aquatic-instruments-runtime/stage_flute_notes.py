#!/usr/bin/env python3
"""Build mono phase-aligned flute sustains, each from its own decoded Iowa take."""
import hashlib,json,subprocess,sys,zipfile
from pathlib import Path
import numpy as np
src,out=map(Path,sys.argv[1:])
asset=out/'assets/aquaticorchestra'
events=asset/'sounds.json'
db=json.loads(events.read_text())
bank=asset/'sounds/live/flute'
bank.mkdir(parents=True,exist_ok=True)
data=json.loads((src/'source-audit.json').read_text())['recordings']
rows={r['midi']:r for r in data if r['articulation']=='nonvib' and r['verified']}
assert set(rows)==set(range(59,98)), 'Inconsistent concert flute range'
with zipfile.ZipFile(src/'Flute.nonvib.ff.stereo.zip') as archive:
 for note,r in sorted(rows.items()):
    raw=archive.read(r['file'])
    if hashlib.sha256(raw).hexdigest()!=r['sha256']:raise ValueError(r['file'])
    sr=24000
    x=np.frombuffer(subprocess.check_output(['ffmpeg','-nostdin','-v','error','-i','pipe:0','-ac','1','-ar',str(sr),'-f','f32le','-'],
                    input=raw),'<f4')
    p=440*2**((note-69)/12)
    freq=p*2**(r['median_cents']/1200)
    start=int(sr*.32);cycles=max(1,round(sr/freq));mixsize=max(130,9*cycles)
    tail=int(sr*.89);blend=np.linspace(0,1,mixsize)
    def corr(j):
        a=x[start:start+mixsize];b=x[j:j+mixsize]
        return np.dot(a,b)/(np.linalg.norm(a)*np.linalg.norm(b)+1e-12)
    end=max(range(tail-2*cycles,tail+2*cycles+1),key=corr)
    a=x[start:start+mixsize];b=x[end:end+mixsize]
    loop=np.concatenate([x[start+mixsize:end],b*(1-blend)+a*blend])
    loop=loop-loop.mean()
    peak=float(np.max(abs(loop)));assert peak>.008,r['file']
    loop=np.asarray(loop*min(.62/peak,5),dtype='<f4')
    subprocess.run(['ffmpeg','-nostdin','-y','-v','error','-f','f32le','-ar',str(sr),'-ac','1','-i','pipe:0',
                    '-c:a','libvorbis','-q:a','3',str(bank/(str(note)+'.ogg'))],input=loop.tobytes(),check=True)
    db[f'flute.live.{note}']={'sounds':[{'name':f'aquaticorchestra:live/flute/{note}','stream':False,
                 'pitch':round(p/freq,9),'attenuation_distance':15}]}
    print(f'Flute {note} {r["median_cents"]:+.2f} cents; loop seam r={corr(end):.3f}')
events.write_text(json.dumps(db,indent=2)+'\n')
print('Flute 39/39 independently recorded chromatic notes, all non-vibrato.')
