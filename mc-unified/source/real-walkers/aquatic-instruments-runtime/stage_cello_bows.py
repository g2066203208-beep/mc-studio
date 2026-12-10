#!/usr/bin/env python3
"""Stage each University of Iowa cello recording on its original string, no pitch generation."""
import array
import json
import math
import re
from pathlib import Path
import subprocess
import sys
import numpy as np

def call(cmd, payload=None):
    return subprocess.run(cmd,input=payload,check=True,stdout=subprocess.PIPE).stdout

source,out=map(Path, sys.argv[1:3])
assets=out/'assets/aquaticorchestra'
db_path=assets/'sounds.json'
db=json.loads(db_path.read_text())
notes=source/'assets/aquaticorchestra/sounds/notes/cello'
target=assets/'sounds/cello_bow'
target.mkdir(parents=True,exist_ok=True)
pitches=['c','db','d','eb','e','f','gb','g','ab','a','bb','b']
strings=['c','g','d','a']
pool={}
for f in sorted(notes.glob('*.ogg')):
    m=re.fullmatch(r'\d+_cello_arco_ff_sul([cgda])_([a-g]b?)([2-5])_stereo\.ogg',f.name)
    if not m: continue
    s=strings.index(m[1]); midi=pitches.index(m[2])+12*(int(m[3])+1)
    if (s,midi) in pool: raise ValueError(f'Duplicate cello note {f}')
    pool[s,midi]=f
if [sum(k[0]==s for k in pool) for s in range(4)]!=[9,8,9,9]:
    raise ValueError('Expected 35 cello notes across four strings')
# The take tagged Gb5 is about 778–783 Hz throughout (near G5); do not map it to Gb5.
pool.pop((3,78))
for s in range(4):
    for j,((_,midi),f) in enumerate(sorted((k,v) for k,v in pool.items() if k[0]==s)):
        a=array.array('f')
        a.frombytes(call(['ffmpeg','-v','error','-i',str(f),'-ac','1','-ar','24000','-f','f32le','-']))
        if len(a)<15000 or not all(math.isfinite(v) for v in a): raise ValueError(f'Invalid sample: {f}')
        # Sustain region starts after the natural attack; overlap end and start to prevent a click.
        n=24000
        start=round(n*.36); end=min(len(a)-round(n*.22),round(n*1.95))
        if end-start<8000: raise ValueError(f'No usable sustained portion: {f}')
        seg=np.asarray(a[start:end],dtype=np.float64)
        seg-=seg.mean()
        nominal=440*2**((midi-69)/12)
        size=1<<17
        mag=np.abs(np.fft.rfft(seg*np.hanning(len(seg)),size))
        bins=np.arange(max(2,math.floor(nominal*.95*size/n)),math.ceil(nominal*1.051*size/n)+1)
        k=int(bins[mag[bins].argmax()])
        l,c,r=np.log(mag[k-1:k+2].clip(1e-9))
        if abs(l-2*c+r)<1e-10: raise ValueError(f'Unstable pitch estimate: {f}')
        hz=(k+.5*(l-r)/(l-2*c+r))*n/size
        cents=1200*math.log2(hz/nominal)
        if abs(cents)>82 or mag[k]<.03: raise ValueError(f'Suspect pitch {hz:.2f} Hz ({cents:+.1f}c): {f}')
        # Phase-aligned wrap, followed by intonation correction of this same recorded note.
        period=round(math.floor((len(seg)-n*.09)*hz/n)*n/hz)
        fade=round(n*.068)
        if period<=fade: raise ValueError(f'Loop too short: {f}')
        weight=.5-.5*np.cos(np.linspace(0,math.pi,fade))
        loop=seg[:period].copy()
        loop[:fade]=seg[period:period+fade]*(1-weight)+loop[:fade]*weight
        rms=float(np.sqrt(np.mean(loop*loop)))
        if rms<.0005: raise ValueError(f'Silent sustained portion: {f}')
        loop*=min(.15/rms,.92/max(np.abs(loop)))
        step=nominal/hz
        loop=np.interp(np.arange(round(len(loop)/step))*step,np.arange(len(loop)+1),np.r_[loop,loop[0]]).astype('<f4')
        print(f'Cello {s}/{j}, MIDI {midi}: {hz:.2f} Hz ({cents:+.1f}c), correction {-cents:+.1f}c')
        name=f's{s}_{j}_{midi}'
        call(['ffmpeg','-v','error','-y','-f','f32le','-ac','1','-ar','24000','-i','-','-c:a','libvorbis','-q:a','3',str(target/(name+'.ogg'))],loop.tobytes())
        db[f'cello.bow.{s}.{j}']={'sounds':[{'name':f'aquaticorchestra:cello_bow/{name}','stream':False}]}
db_path.write_text(json.dumps(db,indent=2)+'\n')
print('Cello: 34 distinct recorded string/pitch pairs, sustain loops with small intonation corrections; no missing-note substitutions.')
