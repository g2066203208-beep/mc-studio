#!/usr/bin/env python3
"""Deterministic original two-second, phase-periodic theremin-like oscillator."""
import json, math, pathlib, struct, subprocess, sys, wave
output=pathlib.Path(sys.argv[1])
base=output/'assets/aquaticorchestra'
dest=base/'sounds/notes/theremin'
dest.mkdir(parents=True,exist_ok=True)
rate=32000
def sample(i):
    t=math.tau*440*(i/rate)
    return .55*math.sin(t)+.12*math.sin(2*t-.23)+.039*math.sin(3*t+.41)+.014*math.sin(5*t-.1)
with wave.open(str(output/'theremin-field-tmp.wav'),'wb') as wav:
    wav.setparams((1,2,rate,0,'NONE','not compressed'))
    wav.writeframes(b''.join(struct.pack('<h',round(32767*sample(i))) for i in range(rate*2)))
ogg=dest/'field.ogg'
subprocess.run(['ffmpeg','-nostdin','-v','error','-y','-i',str(output/'theremin-field-tmp.wav'),
                '-c:a','libvorbis','-q:a','6',str(ogg)],check=True)
subprocess.run(['ffmpeg','-nostdin','-v','error','-i',str(ogg),'-f','null','-'],check=True)
(output/'theremin-field-tmp.wav').unlink()
db_path=base/'sounds.json'
db=json.loads(db_path.read_text())
db['theremin.field']={'sounds':[{'name':'aquaticorchestra:notes/theremin/field','stream':False,'preload':True}]}
db_path.write_text(json.dumps(db,indent=2)+'\n')
print(f'Theremin: original 440 Hz phase-periodic tone decoded, {ogg.stat().st_size} bytes.')
