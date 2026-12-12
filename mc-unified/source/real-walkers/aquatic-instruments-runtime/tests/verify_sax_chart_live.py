import json, re, math, subprocess
from pathlib import Path
import numpy as np
expected=[60,63,65,67,66,65,63,60,58,61,63,65,63,60]
s=Path('sax-chart-live.log').read_text(errors='replace')
events=re.findall(r'AQUA_SAX ([^\r\n]+)',s)
i=[j for j,v in enumerate(events) if v.startswith('open chart=')]
state=[events[j:(i[k+1] if k+1<len(i) else len(events))] for k,j in enumerate(i)]
assert len(state)==3,state
good,bad,banks=state
assert good[0]=='open chart=true manual=false' and good[-1]=='close hits=14',good
goodpitch=[m for v in good if (m:=re.match(r'pitch=(\d+) bank=(\w+) soft=(\w+)',v))]
assert [int(m[1]) for m in goodpitch]==expected,goodpitch
assert all(m[2]=='alt' for m in goodpitch)
assert [i for i,m in enumerate(goodpitch) if m[3]=='true']==[2,12],goodpitch
assert bad[-1]=='close hits=0' and not any(v.startswith('pitch=') for v in bad),bad
assert [m[1] for v in banks if (m:=re.match(r'pitch=\d+ bank=(\w+)',v))]==['alt','ten','bar','sop'],banks
print('Input/event chart 14/14; two soft cues; wrong button zero; all four banks sounded by input.')
wave=Path('native-sax-chart-audio/game-openal.wav')
header=wave.read_bytes()[:512]; of=header.index(b'data',12)+8
timestamp,bytes_=json.loads(Path('sax-chart-start.json').read_text())
sync=max(0,(bytes_-of)/192000)
cues=json.loads(Path('sax-chart-cues.json').read_text())
dur=[12,16,20,30,10,17,12,18,28,6,4,3,16,34]
rate=8000
pcm=np.frombuffer(subprocess.run(['ffmpeg','-nostdin','-v','error','-i',str(wave),'-ac','1','-ar',str(rate),'-f','f32le','-'],capture_output=True,check=True).stdout,'<f4')
for idx,row in enumerate(cues):
 t=sync+row['at']-timestamp
 # Correlate each real input window to its independently recorded raw sample.
 a,b=round((t+.015)*rate),round((t+min(.42,.05*dur[idx]+.073))*rate)
 assert 0<=a<b<len(pcm)
 x=pcm[a:b]; r=float(np.sqrt(np.mean(x.astype('f8')**2)))
 assert r>.001,(idx,r)
 want=440*2**((expected[idx]-69)/12)
 f=np.fft.rfftfreq(4*rate,1/rate)
 d=np.abs(np.fft.rfft((x-x.mean())*np.hanning(len(x)),4*rate))
 picks=np.flatnonzero((f>want*.94)&(f<want*1.06));got=f[picks[np.argmax(d[picks])]]
 assert abs(math.log2(got/want)*1200)<60,(idx,got,want)
 print(idx+1,row['mask'],expected[idx],round(got,2),round(r,6))
print('Native PCM verified for all 14 input windows.')
