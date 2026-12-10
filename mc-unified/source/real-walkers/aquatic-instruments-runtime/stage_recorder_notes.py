#!/usr/bin/env python3
"""Validate individual recorder takes and create phase-aligned, low-footprint sustain loops."""
import json, re, subprocess, sys
from pathlib import Path
import numpy as np
aud, stage=map(Path,sys.argv[1:])
path=stage/'assets/aquaticorchestra/sounds.json'
events=json.loads(path.read_text())
src=aud/'assets/aquaticorchestra/sounds/notes/recorder'
dest=stage/'assets/aquaticorchestra/sounds/live/recorder'
dest.mkdir(parents=True,exist_ok=True)
target={72,74,76,77,78,79,80,81,82,83,84,85,86,88,89,91,93}
notes={'c':0,'d':2,'e':4,'f':5,'g':7,'a':9,'b':11}
found=set()
for f in sorted(src.glob('*.ogg')):
    m=re.fullmatch(r'([a-g])(s?)([56])_0([12])\.ogg',f.name)
    if not m:continue
    note=(int(m[3])+1)*12+notes[m[1]]+int(bool(m[2]))
    take=int(m[4])-1
    assert (note,take) not in found
    found.add((note,take))
    sr=22050
    x=np.frombuffer(subprocess.check_output(['ffmpeg','-nostdin','-v','error','-i',str(f),'-ac','1','-ar',str(sr),'-f','f32le','-']),'<f4')
    expected=440*2**((note-69)/12)
    w=x[int(.40*sr):int(1.35*sr)]
    assert len(w)==int(1.35*sr)-int(.40*sr) and np.sqrt(np.mean(w*w))>.007,f
    N=2**17
    spec=abs(np.fft.rfft((w-np.mean(w))*np.hanning(len(w)),N))
    lo=int(expected*.78*N/sr);hi=int(expected*1.24*N/sr)
    hz=(lo+np.argmax(spec[lo:hi]))*sr/N
    cents=1200*np.log2(hz/expected)
    if abs(cents)>47:raise ValueError(f'{f.name} mismatched pitch {cents:+.1f}c')
    p=max(1,round(sr/hz));blend=12*p
    start=int(sr*.45)
    cross=x[start:start+blend]
    end0=start+round(.66*sr/p)*p
    ends=range(end0-2*p,end0+2*p+1)
    def corr(i):
        a=x[i:i+blend]
        return np.dot(a,cross)/(np.linalg.norm(a)*np.linalg.norm(cross)+1e-12)
    end=max(ends,key=corr)
    mix=np.linspace(0,1,blend)
    loop=np.concatenate([x[start+blend:end],x[end:end+blend]*(1-mix)+cross*mix])
    # Leave real timbre and envelope movement intact; remove DC only.
    loop=np.asarray(loop-loop.mean(),dtype='<f4')
    key=f'{note}_{take}'
    subprocess.run(['ffmpeg','-y','-v','error','-f','f32le','-ar',str(sr),'-ac','1','-i','pipe:0',
                    '-c:a','libvorbis','-q:a','3',str(dest/(key+'.ogg'))],input=loop.tobytes(),check=True)
    events[f'recorder.live.{note}.{take}']={'sounds':[{'name':f'aquaticorchestra:live/recorder/{key}',
        'stream':False,'pitch':round(expected/hz,8),'attenuation_distance':15}]}
    print(f'Recorder {note} take {take}: {hz:.2f}Hz ({cents:+.1f} cents), seam r={corr(end):.3f}')
assert found=={(n,t) for n in target for t in range(2)},found
path.write_text(json.dumps(events,indent=2)+'\n')
print('Recorder: checked 17 pitches / 34 independent recorded takes.')
