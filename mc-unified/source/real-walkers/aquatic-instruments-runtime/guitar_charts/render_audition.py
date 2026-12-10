"""Offline clean guitar audition from validated chart and FreePats CC0 anchors."""
import argparse
import json
from pathlib import Path
import re
import subprocess
import wave
import numpy as np
from compile_chart import compile_chart

def render(chart, samples, before, total):
    sr=44100
    decode=lambda p:np.frombuffer(subprocess.check_output(["ffmpeg","-v","error","-i",str(p),"-f","f32le","-ac","1","-ar",str(sr),"-"]),dtype="<f4")
    tone=dict(c=0,d=2,e=4,f=5,g=7,a=9,b=11)
    bank={}
    for p in sorted(samples.glob("*.ogg")):
        m=re.search(r"_([a-g])(s?)([1-7])_s\d",p.stem)
        if m:
            pitch=12*(int(m[3])+1)+tone[m[1]]+bool(m[2])
            bank[pitch]=decode(p)
    if not bank:raise ValueError("No FreePats anchors")
    mix=np.zeros(round(sr*total),dtype=np.float64)
    for event in chart["events"]:
        start=round((event["tick"]/chart["ppq"]*60/chart["bpm"]+before)*sr)
        duration=round((event["duration_ticks"]/chart["ppq"]*60/chart["bpm"]+.17)*sr)
        # All notes in a stack begin together. Audition uses no arbitrary
        # strum delay so the 5-lane cue and the exact onset stay in sync.
        for n in event["notes"]:
            root=min(bank,key=lambda p:abs(p-n["midi"]))
            a=bank[root]
            k=np.arange(max(0,min(duration,len(mix)-start)))*2**((n["midi"]-root)/12)
            x=np.interp(k,np.arange(len(a)),a,right=0)
            if not len(x):continue
            fade=min(len(x),round(.14*sr))
            x[-fade:]*=np.linspace(1,0,fade)
            mix[start:start+len(x)]+=x*(.56/len(event["notes"])**.7)
    high=np.max(np.abs(mix))
    if high>.8:mix*=.8/high
    return (mix*32767).astype("<i2")

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("chart",type=Path);p.add_argument("samples",type=Path);p.add_argument("wav",type=Path)
    p.add_argument("--before",type=float,default=0);p.add_argument("--length",type=float,default=5.2)
    a=p.parse_args()
    x=render(compile_chart(json.loads(a.chart.read_text())),a.samples,a.before,a.length)
    with wave.open(str(a.wav),"wb") as w:
        w.setnchannels(1);w.setsampwidth(2);w.setframerate(44100);w.writeframes(x.tobytes())
