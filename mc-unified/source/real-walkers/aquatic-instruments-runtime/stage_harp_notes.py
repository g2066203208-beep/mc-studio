#!/usr/bin/env python3
"""Map only individually recorded FreePats concert harp pitches; check and tune each take."""
import json,re,sys,subprocess
from pathlib import Path
import numpy as np

src,out=map(Path,sys.argv[1:3])
asset=out/'assets/aquaticorchestra'
dbfile=asset/'sounds.json'
db=json.loads(dbfile.read_text())
fd=src/'assets/aquaticorchestra/sounds/notes/harp'
rows={}
pitchclass=dict(zip('cdefgab',(0,2,4,5,7,9,11)))
sampled={28,31,35,38,41,45,48,52,55,59,62,65,72,76,79,83,86,89,93,95,98,101}
double={35,45,48,52,55,59,65,76,79,83,86,89,93,95}
for f in sorted(fd.glob('*.ogg')):
    m=re.fullmatch(r'\d+_samples_([a-g])(\d)_(f|mf)\d\.ogg',f.name)
    if not m:continue
    note=(int(m[2])+1)*12+pitchclass[m[1]]
    kind=m[3]
    if (note,kind) in rows:raise ValueError(f'duplicate {note} {kind}')
    rows[note,kind]=f
if set(n for n,k in rows)!=sampled or len(rows)!=36:raise ValueError('wrong harp source bank')
for note in sorted(sampled):
    modes=[('strong','f' if (note,'f') in rows else 'mf')]
    if note in double:modes.append(('soft','mf'))
    for articulation,kind in modes:
        f=rows[note,kind]
        sr=24000; size=1<<18
        d=subprocess.check_output(['ffmpeg','-nostdin','-v','error','-i',str(f),'-ac','1','-ar',str(sr),'-f','f32le','-'])
        x=np.frombuffer(d,'<f4')
        if len(x)<sr*.26:raise ValueError(f'too short: {f}')
        x=x[sr//20:min(len(x),int(sr*1.8))];x=x-x.mean()
        a=np.abs(np.fft.rfft(x*np.hanning(len(x)),size))
        ideal=440*2**((note-69)/12)
        grid=ideal*2**(np.linspace(-50,50,1001)/1200)
        # Low harp fundamentals can be weaker than several harmonics. Check their common frequency.
        terms=[]
        for h in range(1,min(10,int((sr*.42)/ideal))+1):
            mag=np.interp(grid*h*size/sr,np.arange(len(a)),a)
            weight=h**(-.72)
            if np.max(mag)>.015*np.max(a):
                terms.append(weight*mag/(max(np.max(mag),.07*np.max(a))))
        if not terms:raise ValueError(f'silent or non-musical {f}')
        k=int(np.sum(terms,axis=0).argmax())
        detune=1200*np.log2(grid[k]/ideal)
        if abs(detune)>47:raise ValueError(f'unverified pitch {f} {detune:+.1f}c')
        ratio=ideal/grid[k]
        db[f'harp.pluck.{note}.{articulation}']={'sounds':[{'name':f'aquaticorchestra:notes/harp/{f.stem}',
            'stream':False,'pitch':round(float(ratio),8),'attenuation_distance':15}]}
        print(f'Harp {note:3d} {articulation}: correction {-detune:+.1f}c, {f.name}')
dbfile.write_text(json.dumps(db,indent=2)+'\n')
print('Harp: 22 distinct pitches and 36 distinct takes; no interpolated strings.')
