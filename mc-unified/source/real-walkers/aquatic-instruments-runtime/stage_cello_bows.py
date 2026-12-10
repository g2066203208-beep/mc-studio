#!/usr/bin/env python3
"""Stage each University of Iowa cello recording on its original string, no pitch generation."""
import array
import json
import math
import re
from pathlib import Path
import subprocess
import sys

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
for s in range(4):
    for j,((_,midi),f) in enumerate(sorted((k,v) for k,v in pool.items() if k[0]==s)):
        a=array.array('f')
        a.frombytes(call(['ffmpeg','-v','error','-i',str(f),'-ac','1','-ar','24000','-f','f32le','-']))
        if len(a)<15000 or not all(math.isfinite(v) for v in a): raise ValueError(f'Invalid sample: {f}')
        # Sustain region starts after the natural attack; overlap end and start to prevent a click.
        n=24000
        start=round(n*.36); end=min(len(a)-round(n*.22),round(n*1.95))
        if end-start<8000: raise ValueError(f'No usable sustained portion: {f}')
        seg=a[start:end]
        width=round(n*.09)
        blend=array.array('f',((1-i/(width-1))*seg[-width+i]+(i/(width-1))*seg[i] for i in range(width)))
        loop=blend+seg[width:-width]
        rms=(sum(v*v for v in loop)/len(loop))**.5
        if rms<.0005: raise ValueError(f'Silent sustained portion: {f}')
        gain=min(.15/rms,.92/max(map(abs,loop)))
        loop=array.array('f',(v*gain for v in loop))
        name=f's{s}_{j}_{midi}'
        call(['ffmpeg','-v','error','-y','-f','f32le','-ac','1','-ar','24000','-i','-','-c:a','libvorbis','-q:a','3',str(target/(name+'.ogg'))],loop.tobytes())
        db[f'cello.bow.{s}.{j}']={'sounds':[{'name':f'aquaticorchestra:cello_bow/{name}','stream':False}]}
db_path.write_text(json.dumps(db,indent=2)+'\n')
print('Cello: 35 distinct recorded string/pitch pairs, sustain loops without pitch shifting.')
