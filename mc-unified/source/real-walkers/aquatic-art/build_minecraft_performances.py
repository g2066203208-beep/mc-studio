#!/usr/bin/env python3
"""Prepare the approved compact notes and mono streamed performance cues."""
from functools import lru_cache
from pathlib import Path
import json, re, shutil, subprocess as sp, sys
import numpy as np

src,out=map(Path,sys.argv[1:3]);base=out/'assets'/'aquaticorchestra'
notes=base/'sounds'/'notes'; clips=base/'sounds'/'performance'; clips.mkdir(parents=True,exist_ok=True)
for p in sorted(src.glob('*/*.ogg')):
    if p.name=='grand-demo.ogg':continue
    safe=re.sub(r'[^a-z0-9_.-]','s',p.name.lower())
    f=notes/p.parent.name/safe
    f.parent.mkdir(parents=True,exist_ok=True)
    shutil.copyfile(p,f)
at=base/'audio-credits';at.mkdir(parents=True,exist_ok=True)
for p in [*(src.glob('*.md')),*(src.glob('*.txt')),src/'piano'/'UPSTREAM-ATTRIBUTION.txt',src/'recorder'/'CC0.txt']:
    if p.exists():shutil.copyfile(p,at/p.name)
R=44100; duration=8.0
spec={
'electric':('electric',['a2','b3','c4','e4']),
'bass':('bass',['_e.','_g.','_a.','_c.']),
'harp':('harp',['g3_mf','d4_mf','g4_mf','c5_mf']),
'flute':('flute',['c4-vsco','flute-eb4','flute-gb4','flute-a4']),
'recorder':('recorder',['c5_01','e5_01','g5_01','a5_01']),
'trumpet':('trumpet',['-c4','-eb4','-gb4','-a4']),
'trombone':('trombone',['-c3','-eb3','-gb3','-a3']),
'horn':('horn',['-c3','-eb3','-gb3','-a3']),
'saxophone':('sax',['-c4','-f4','-g4','-a4']),
'grand':('piano',['m048-v056','m054-v056','m060-v056','m066-v056']),
'piano':('keytar',['c3v80','d#3v80','c4v80','d#4v80']),
'sampler':('sampler',['kick04','snare09','clap01','closedhihat01']),
'theremin':('theremin',['glide-preview']),
}
@lru_cache(maxsize=80)
def read(p):
    return np.frombuffer(sp.check_output(['ffmpeg','-v','error','-i',str(p),'-ar',str(R),'-ac','1','-f','f32le','-']),np.float32)
events={};report={}
for key,(kind,patterns) in spec.items():
    files=sorted((src/kind).glob('*.ogg'))
    chosen=[]
    for x in patterns:
        p=next((p for p in files if x in p.name.lower()),None)
        if p and p not in chosen:chosen.append(p)
    if len(chosen)<min(3,len(patterns)):
        for p in files[::max(1,len(files)//7)]:
            if p not in chosen:chosen.append(p)
            if len(chosen)>=min(3,len(patterns)):break
    assert len(chosen)>=min(3,len(patterns)),key
    samples=np.zeros(int(duration*R),np.float32)
    def place(i,t,sec,g,fade=.15):
        x=read(chosen[i%len(chosen)])[:int(sec*R)].copy()
        k=min(len(x)//2,int(fade*R))
        if k:x[-k:]*=np.linspace(1,0,k,dtype=np.float32)
        start=int(t*R);end=min(len(samples),start+len(x))
        samples[start:end]+=x[:end-start]*g
    if key=='sampler':
        for j in (0,2,4,6):
            place(0,j,.55,.69);place(1,j+1,.5,.5)
        for j in range(16):place(3,.25+j*.46,.16,.32)
        for j in (1.76,3.75,5.75):place(2,j,.3,.30)
    elif key=='theremin':
        place(0,.04,4.05,.7)
        # Keep the original continuously synthesized phrase, without a silent four-second tail.
        samples=samples[:int(4.3*R)]
    else:
        for i,t,l,g in [(0,.03,1.5,.68),(1,1.28,1.25,.57),(2,2.28,1.3,.68),
                         (3,3.55,1.16,.60),(2,4.66,1.18,.57),(1,5.68,1.05,.52),(0,6.64,1.18,.64)]:
            place(i,t,l,g)
    maxpeak=float(np.max(np.abs(samples)))
    if maxpeak>.55:samples*=.55/maxpeak
    target=clips/(key+'.ogg')
    sp.run(['ffmpeg','-nostdin','-v','error','-y','-f','f32le','-ac','1','-ar',str(R),'-i','-',
            '-c:a','libvorbis','-q:a','5',str(target)],input=samples.tobytes(),check=True)
    peak=float(np.max(np.abs(read(target))))
    assert .02<peak<.95,(key,peak)
    events['performance.'+key]={'sounds':[{'name':'aquaticorchestra:performance/'+key,'stream':True,'attenuation_distance':16}]}
    report[key]={'files':[p.name for p in chosen],'duration':len(samples)/R,'decoded_peak':peak}
(base/'sounds.json').write_text(json.dumps(events,indent=2)+'\n')
(at/'PERFORMANCE-MANIFEST.json').write_text(json.dumps(report,indent=2)+'\n')
assert len(list(notes.glob('*/*.ogg')))==448
print('448 compact note files; 13 performance cues have valid peaks and are streamed')
