import subprocess as sp,numpy as np,json,wave
from pathlib import Path
from functools import lru_cache
D=Path(__file__).resolve().parent
BASE=D.parent/'aquatic-audio-compact'
Q=json.loads((D/'neon-tide-score.json').read_text())
R=44100; beat=60/Q['bpm']; N=round(Q['seconds']*R)
rng=np.random.default_rng(22); mix=np.zeros((N,2))
@lru_cache(maxsize=50)
def src(folder,name):
 p=next((BASE/folder).glob(name))
 return np.frombuffer(sp.check_output(['ffmpeg','-v','error','-i',str(p),'-ar',str(R),'-ac','1','-f','f32le','-']),'<f4')
def add(buf,t,y,pan=0.):
 k=round(t*R);m=min(len(y),len(buf)-k)
 if m>0:buf[k:k+m]+=y[:m,None]*np.sqrt(np.array([1-pan,1+pan])/2)
def keys(t,n,length,v,pan):
 f=440*2**((n-69)/12);x=np.arange(round(length*R))/R
 # soft electric-piano tine, bell tail and small detune
 y=(np.sin(2*np.pi*f*x+.61*np.exp(-x*3)*np.sin(2*np.pi*f*2*x))+.15*np.sin(2*np.pi*f*2.004*x)*np.exp(-x*4))
 y*=np.minimum(1,x/.012)*np.exp(-x*1.5)*np.clip((length-x)/.17,0,1)
 add(mix,t,y*v,pan)
def bass(t,n,length,v):
 f=440*2**((n-69)/12);x=np.arange(round(length*R))/R
 w=2*np.pi*f*x;y=(np.sin(w)+.24*np.sin(2*w)+.14*np.sin(3*w)*np.exp(-x*10)+.08*np.sin(6*w)*np.exp(-x*80))
 y*=np.minimum(1,x/.008)*np.exp(-x*2)*np.clip((length-x)/.06,0,1)
 add(mix,t,y*v,-.02)
for e in Q['harmony']:
 l=e['duration'];t=e['t'];b=e['bar'];name=e['name']
 at=[(0,.84),(1.54,.52)] if l<3*beat else [(0,.86),(1.53,.56),(2.49,.65),(3.54,.47)]
 if b==16: at=[(0,.95)]
 for d,v in at:
  for i,n in enumerate(e['keys']):
   keys(t+d*beat+i*.006,n,min(l-d*beat+.26,1.65),v*.078,(-1+i*.50)*.53)
 lines=[(0,0,.67,.23),(.76,12,.19,.125),(1.04,7,.40,.16),(1.58,12,.28,.165)]
 if l>3*beat:lines += [(2.02,0,.57,.23),(2.77,7,.19,.12),(3.05,12,.35,.155),(3.57,7,.32,.15)]
 if b==16:lines=[(0,0,1.1,.25),(2.05,0,.58,.13)]
 for d,step,dur,v in lines:bass(t+d*beat,e['root']+step,dur*beat,v)
def drum(t,pattern,gain,pan,length=0.24):
 s=src('drums',pattern)
 z=s[:round(length*R)].astype(float);z*=np.linspace(1,0,len(z))**.27
 peak=max(np.abs(z));add(mix,max(0,t),z*(gain/max(.045,peak)),pan)
pad=Q['notes'][0]['t']-beat
for bar in range(16):
 t=pad+bar*4*beat
 for i in ([0,1.49,2.02,3.48] if bar<15 else [0,2.0]):
  drum(t+i*beat,'*kdruml_17*',.42,0,.22)
 for i in ([1.018,3.023] if bar<15 else [1.018]):
  drum(t+i*beat,'*snare1_37*',.31,.04,.28)
 for i in range(8 if bar<15 else 4):
  d=t+i*.5*beat+(i%2)*.013
  drum(d,'*hihatclosed_19*' if i%2==0 else '*hihatclosed_12*',(.13 if i%2==0 else .075),(-.37,.19)[i%2],.15)
 if bar in (3,7,11):drum(t+3.50*beat,'*hihatopen_13*',.102,-.27,.30)
 if bar in (0,8,15):drum(t,'*crashr_5*',.12,-.52,.82)

anchors={60:('002*',60.0),65:('004*',65.08),67:('006*',67.08),69:('001*',69.08),72:('003*',72.14),77:('005*',76.61)}
lead=np.zeros((N,2))
for e in Q['notes']:
 root=min(anchors,key=lambda k:abs(k-e['midi']))
 name,measured=anchors[root];y=src('sax',name)
 dur=e['duration'];x=np.arange(round((dur+.065)*R))/R
 skip=.115 if e['legato'] else .023
 ratio=2**((e['midi']-measured)/12)
 # Mild settling and vibrato only after a long note has spoken.
 bend=-.19*np.exp(-x*27)+.046*np.sin(2*np.pi*5.25*x)*np.clip((x-.25)*6,0,1)
 at=(skip*R+np.cumsum(ratio*2**(bend/12)))
 a=np.interp(at,np.arange(len(y)),y,right=0)
 rms=np.sqrt(np.mean(a*a))
 plateau=np.clip(x/(.018 if e['legato'] else .036),0,1)*np.clip((dur+.060-x)/(.07 if e['legato'] else .092),0,1)
 a=a/(max(rms,.018))*plateau*(.224*e['velocity'])
 add(lead,e['t'],a,.055)
mix+=lead
for d,a in [(.117,.091),(.183,.058),(.249,.044),(.318,.039),(.411,.026)]:
 off=round(d*R);mix[off:]+=lead[:-off,::-1]*a
mix=np.tanh(mix*1.14)
mix*=.88/max(.88,np.abs(mix).max())
tail=round(.345*R);mix[-tail:]*=np.linspace(1,0,tail)[:,None]
def write(p,data):
 with wave.open(str(p),'wb') as f:
  f.setnchannels(2);f.setsampwidth(2);f.setframerate(R);f.writeframes((data*32767).astype('<i2').tobytes())
write(D/'neon-tide-mix.wav',mix)
print(len(Q['notes']),'sax notes; samples pitched individually; peak',float(abs(mix).max()))
