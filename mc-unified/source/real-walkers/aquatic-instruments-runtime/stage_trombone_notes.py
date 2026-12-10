#!/usr/bin/env python3
"""Build local sustain loops from 19 individually recorded Iowa tenor trombone notes."""
import json, math, pathlib, subprocess, sys
import numpy as np
src,out=map(pathlib.Path,sys.argv[1:3])
base=out/'assets/aquaticorchestra'
dest=base/'sounds/notes/trombone/live'
dest.mkdir(parents=True,exist_ok=True)
db_path=base/'sounds.json'
db=json.loads(db_path.read_text())
manifest=json.loads((src/'verified.json').read_text())
if set(map(int,manifest['files']))!=set(range(40,59)):
    raise ValueError('Need every direct recorded note from E2 through Bb3')
rate=32000
for midi in range(40,59):
    raw=subprocess.check_output(['ffmpeg','-nostdin','-v','error','-i',str(src/f'{midi}.aif'),
                                '-ac','1','-ar',str(rate),'-f','f32le','-'])
    signal=np.frombuffer(raw,dtype='<f4').astype(float)
    if len(signal)<int(rate*1.15): raise ValueError(f'{midi}: sample too short')
    # Pick a steady midnote excerpt, not a recorded performance or a different note.
    lo=int(rate*.52)
    hi=min(len(signal)-int(rate*.14),lo+int(rate*1.07))
    x=signal[lo:hi].copy()
    x-=np.mean(x)
    f=440*2**((midi-69)/12)
    frame=x[:min(len(x),rate)]
    size=1<<17
    mag=np.abs(np.fft.rfft(frame*np.hanning(len(frame)),size))
    cand=np.arange(max(2,round(f*.94*size/rate)),round(f*1.06*size/rate)+1)
    k=int(cand[np.argmax(mag[cand])])
    ll,cc,rr=np.log(np.maximum(mag[k-1:k+2],1e-8))
    hz=(k+.5*(ll-rr)/(ll-2*cc+rr))*rate/size
    cents=1200*math.log2(hz/f)
    if abs(cents)>65 or mag[k]<.03: raise ValueError(f'{midi}: failed frequency evidence {hz:.2f} Hz')
    # Align the wrap to nearly an integer number of cycles and crossfade the overlap.
    fade=round(rate*.052*hz)/hz
    fade=max(100,round(fade))
    cycles=int((len(x)-fade)*hz/rate)-1
    period=round(cycles*rate/hz)
    if period<=fade: raise ValueError('loop too short')
    weight=(1-np.cos(np.linspace(0,math.pi,fade)))*.5
    y=x[:period].copy()
    y[:fade]=(1-weight)*x[period:period+fade]+weight*x[:fade]
    y*=.50/max(.001,np.max(np.abs(y)))
    # Resample a small intonation correction; this is the same recorded note, never a missing-note substitution.
    step=f/hz
    corrected=np.interp(np.arange(round(len(y)/step))*step,np.arange(len(y)+1),np.r_[y,y[0]]).astype('<f4')
    ogg=dest/f'{midi}.ogg'
    subprocess.run(['ffmpeg','-nostdin','-v','error','-y','-f','f32le','-ar',str(rate),'-ac','1','-i','-',
                    '-c:a','libvorbis','-q:a','5',str(ogg)],input=corrected.tobytes(),check=True)
    subprocess.run(['ffmpeg','-nostdin','-v','error','-i',str(ogg),'-f','null','-'],check=True)
    db[f'trombone.live.{midi}']={'sounds':[{'name':f'aquaticorchestra:notes/trombone/live/{midi}','preload':True,'stream':False}]}
    print(f'{midi}: {hz:.2f} Hz, correction {-cents:+.1f} cents; {ogg.stat().st_size} B')
db_path.write_text(json.dumps(db,indent=2)+'\n')
