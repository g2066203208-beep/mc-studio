"""Verify local analysis copies from the linked Iowa Flute recording archive."""
import concurrent.futures as cf, hashlib, json, math, re, subprocess, sys, zipfile
from pathlib import Path
import numpy as np
d=Path(sys.argv[1]); sr=24000
note={'C':0,'D':2,'E':4,'F':5,'G':7,'A':9,'B':11}
def inspect(task):
    arch,fn=task
    m=re.search(r'Flute\.(nonvib|vib)\.ff\.([A-G])(b?)([3-7])\.stereo\.aiff?$',fn)
    typ,key,flat,octave=m.groups()
    midi=(1+int(octave))*12+note[key]-bool(flat)
    with zipfile.ZipFile(arch) as z: raw=z.read(fn)
    if len(raw)<10000 or not raw.startswith(b'FORM'):raise ValueError(fn)
    x=np.frombuffer(subprocess.check_output(['ffmpeg','-nostdin','-v','error','-i','pipe:0','-ac','1','-ar',str(sr),'-f','f32le','-'],
                  input=raw),'<f4')
    if len(x)<sr*.60:raise ValueError(fn)
    ideal=440.*2**((midi-69)/12)
    L=2**17; pitch=[]
    for t in [.30,.62,1.0,1.34]:
        w=x[round(sr*t):round(sr*(t+.26))]
        if len(w)<sr*.21 or np.max(np.abs(w))<.006:continue
        y=np.abs(np.fft.rfft((w-w.mean())*np.hanning(len(w)),L))
        lo=int(ideal*.91*L/sr);hi=int(ideal*1.09*L/sr)
        k=lo+int(np.argmax(y[lo:hi]))
        a,b,c=np.log(y[k-1:k+2]+1e-12)
        hz=(k+.5*(a-c)/(a-2*b+c))*sr/L
        pitch.append(round(1200*math.log2(hz/ideal),2))
    if not pitch:raise ValueError(fn)
    med=float(np.median(pitch))
    return dict(articulation=typ,midi=midi,file=fn,sha256=hashlib.sha256(raw).hexdigest(),
        seconds=round(len(x)/sr,3),median_cents=med,windows_cents=pitch,verified=abs(med)<48)
files=[]
for typ in ['nonvib','vib']:
    p=d/f'Flute.{typ}.ff.stereo.zip'
    with zipfile.ZipFile(p) as z:
        files.extend((p,n) for n in z.namelist() if not n.split('/')[-1].startswith('.') and
                     re.search(r'Flute\.(nonvib|vib)\.ff\.[A-G]b?[3-7]\.stereo\.aiff?$',n))
with cf.ThreadPoolExecutor(max_workers=3) as pool:
    out=sorted(pool.map(inspect,files),key=lambda r:(r['articulation'],r['midi']))
assert len({(r['articulation'],r['midi']) for r in out})==len(out)
report={'source':'https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISFlute2012.html','recordist_credit':'Sonja Feig, University of Iowa EMS, 2000', 'recordings':out}
(d/'source-audit.json').write_text(json.dumps(report,indent=2)+'\n')
for typ in ['nonvib','vib']:
 a={r['midi'] for r in out if r['articulation']==typ and r['verified']}
 print(typ,len(a),min(a),max(a),'gaps inside:',sorted(set(range(min(a),max(a)+1))-a))
 print('suspect:',[(r['file'],r['median_cents']) for r in out if r['articulation']==typ and not r['verified']])
