#!/usr/bin/env python3
"""Bind each hardware pad to one distinct original electronic percussion take."""
import hashlib,json,re,subprocess,sys
from pathlib import Path

source,out,geometry=map(Path,sys.argv[1:4])
notes=source/'assets/aquaticorchestra/sounds/notes/sampler'
db_path=out/'assets/aquaticorchestra/sounds.json'
db=json.loads(db_path.read_text())
src=geometry.read_text().split('String[] SAMPLES={',1)[1].split('};',1)[0]
names=re.findall(r'"([^"]+)"',src)
if len(names)!=16 or len(set(names))!=16:raise ValueError('16 unique pads required')
digests=set()
for i,sample in enumerate(names):
    f=notes/(sample+'.ogg')
    raw=subprocess.check_output(['ffmpeg','-nostdin','-v','error','-i',str(f),'-ar','24000','-ac','1','-f','s16le','-'])
    if len(raw)<720 or not any(raw):raise ValueError(f'invalid pad recording: {f}')
    digests.add(hashlib.sha256(raw).hexdigest())
    db[f'sampler.pad.{i}']={'sounds':[{'name':f'aquaticorchestra:notes/sampler/{sample}',
        'stream':False,'attenuation_distance':16}]}
    print(f'Sampler {i:02d}: {sample}, {len(raw)//2} samples')
if len(digests)!=16:raise ValueError('duplicate pad recording')
db_path.write_text(json.dumps(db,indent=2)+'\n')
print('Sampler 16 different decoded pads; no prerecorded pattern or duplicate clip.')
