#!/usr/bin/env python3
"""Embed the approved internal drum-stage fish as neutral orchestra data.

The companion module is a source of authored assets, never a runtime dependency.
Uses the primary swatch PNG + all eight variants of seven approved fish.
"""
import hashlib
import json
from pathlib import Path
import struct
import zlib

here=Path(__file__).resolve().parent
source=here.parent/'aquatic-drums-runtime/resources/assets/aquaticdrums'
models=source/'models/item'
tex=source/'textures/item/fish_cue.png'
png=tex.read_bytes()
i=8
chunks=[]
while i<len(png):
 size,tag=struct.unpack_from('>I4s',png,i); body=png[i+8:i+8+size]
 if tag==b'IHDR':
  width,height,bits,color,*_=struct.unpack('>IIBBBBB',body)
  assert bits==8 and color==2
 if tag==b'IDAT': chunks.append(body)
 i+=12+size
data=zlib.decompress(b''.join(chunks))
stride=1+width*3
assert len(data)==height*stride and all(data[y*stride]==0 for y in range(height))
dirs={'north':0,'south':1,'west':2,'east':3,'up':4,'down':5}
names=json.loads((source/'fish_cues.json').read_text())
rows=[]
for tier in range(7):
 frames=[]
 for f in range(8):
  file=models/(f'fish_cue_{tier}.json' if not f else f'fish_cue/{tier}_{f}.json')
  batch=json.loads(file.read_text())['elements']
  low=[min(e['from'][d] for e in batch) for d in range(3)]
  high=[max(e['to'][d] for e in batch) for d in range(3)]
  mid=[(a+b)/2 for a,b in zip(low,high)]
  sizes=[b-a for a,b in zip(low,high)]
  assert min(sizes)>0
  # X spans exactly one unit regardless of species / swim frame; Z depth
  # is also normalized, while Y retains nose=0 and normalized tail=1.
  def point(v): return [round((v[0]-mid[0])/sizes[0],5),
                        round((v[1]-low[1])/sizes[1],5),
                        round((v[2]-mid[2])/sizes[2],5)]
  flat=[]
  for e in batch:
   u,v,*_=next(iter(e['faces'].values()))['uv']
   x,y=int(u*width/16),int(v*height/16)
   offset=y*stride+1+x*3
   color=int.from_bytes(data[offset:offset+3],'big')
   flat.extend([*point(e['from']),*point(e['to']),color,sum(1<<dirs[k] for k in e['faces'])])
  frames.append(flat)
 rows.append({'species':names[tier]['species'],'frames':frames})
out=here/'resources/assets/aquaticorchestra/piano/fish-voxels.json'
out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(json.dumps({'paletteSha256':hashlib.sha256(png).hexdigest(),'widthNormalization':'unit per swim frame','fish':rows},separators=(',',':'),ensure_ascii=False)+'\n')
print('piano fish:',len(rows),'species ×',len(rows[0]['frames']),'frames;',out.stat().st_size,'bytes')
