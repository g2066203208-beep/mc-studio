#!/usr/bin/env python3
"""Index existing compact CC0 FreePats handpan recordings without copying or retuning them."""
import json,re,sys
from pathlib import Path
source,out=map(Path,sys.argv[1:3])
notes=source/'assets/aquaticorchestra/sounds/notes/handpan'
db_path=out/'assets/aquaticorchestra/sounds.json'
db=json.loads(db_path.read_text())
midi={'a3':(57,5),'d4':(62,7),'e4':(64,6),'f4':(65,6),'g4':(67,6),
      'a4':(69,6),'bb4':(70,5),'c5':(72,5),'d5':(74,5)}
found={}
for f in notes.glob('*.ogg'):
    m=re.fullmatch(r'\d+_([a-g]b?[34]|[cd]5)_(\d+)\.ogg',f.name)
    if not m or m[1] not in midi: continue
    n,count=midi[m[1]]
    variant=int(m[2])
    k=(n,variant)
    if k in found or not 1<=variant<=count or f.stat().st_size<500:
        raise ValueError(f'Bad recording {f.name}')
    found[k]=f
if set(found)!={(n,i) for n,count in midi.values() for i in range(1,count+1)}:
    raise ValueError('Incomplete FrePats D-minor handpan notes')
for (n,i),f in sorted(found.items()):
    db[f'handpan.hit.{n}.{i}']={'sounds':[{'name':f'aquaticorchestra:notes/handpan/{f.stem}','stream':False,'attenuation_distance':16}]}
db_path.write_text(json.dumps(db,indent=2)+'\n')
print(f'Handpan: {len(found)} original round-robin recordings, no generated notes.')
