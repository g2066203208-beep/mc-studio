import concurrent.futures as cf,hashlib,json,re,subprocess,sys,zipfile
from pathlib import Path
import numpy as np
d=Path(sys.argv[1]); sr=24000
note={'C':0,'D':2,'E':4,'F':5,'G':7,'A':9,'B':11}
pattern=re.compile(r'^Violin\.(arco|pizz)\.ff\.sul([GDAE])\.([A-G])([b#]?)([3-7])\.stereo\.aiff?$')
def scan(pair):
    p,f=pair;m=pattern.fullmatch(Path(f).name); mode,string,k,alt,o=m.groups()
    n=(int(o)+1)*12+note[k]+{'b':-1,'#':1,'':0}[alt]
    with zipfile.ZipFile(p) as z:r=z.read(f)
    assert r[:4]==b'FORM'
    a=np.frombuffer(subprocess.check_output(['ffmpeg','-nostdin','-v','error','-threads','1','-i','pipe:0','-ac','1','-ar',str(sr),'-f','f32le','-'],
        input=r),'<f4')
    goal=440*2**((n-69)/12); cents=np.linspace(-90,90,601); scan=goal*2**(cents/1200); result=[]
    for start in ([.14,.36,.62,.93] if mode=='arco' else [.034,.086,.145,.22]):
        start=int(sr*start);w=a[start:start+int(sr*(.22 if mode=='arco' else .14))]
        if len(w)<sr*.055 or np.linalg.norm(w)<.027:continue
        nfft=1<<17
        spec=abs(np.fft.rfft((w-w.mean())*np.hanning(len(w)),nfft))
        weight=np.zeros(len(scan));found=0
        for h in range(1,min(11,int(sr/2/(goal*1.10)))):
            mag=np.interp(scan*h*nfft/sr,np.arange(len(spec)),spec)
            if max(mag)>.012*max(spec):
                weight+=np.sqrt(mag/max(spec))/h**.45;found+=1
        if found:result.append(round(float(cents[weight.argmax()]),2))
    median=float(np.median(result)) if result else None
    return dict(mode=mode,string=string,midi=n,file=f,zip=p.name,
        sha256=hashlib.sha256(r).hexdigest(),seconds=round(len(a)/sr,4),
        windows_cents=result,median_cents=median,verified=median is not None and abs(median)<58)
todo=[]
for p in d.glob('*.zip'):
 with zipfile.ZipFile(p) as z:
  todo.extend((p,f) for f in z.namelist() if pattern.fullmatch(Path(f).name) and '__MACOSX' not in f)
with cf.ThreadPoolExecutor(max_workers=2) as e:rows=sorted(e.map(scan,todo),key=lambda o:(o['mode'],o['string'],o['midi']))
assert len({(r['mode'],r['string'],r['midi']) for r in rows})==len(rows)
doc={'source':'https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISViolin2012.html',
     'terms':'https://theremin.music.uiowa.edu/MIS.html','recordings':rows}
(d/'source-audit.json').write_text(json.dumps(doc,indent=2)+'\n')
for mode in ['arco','pizz']:
 for string in 'GDAE':
    subset=[r for r in rows if r['mode']==mode and r['string']==string];valid=[r for r in subset if r['verified']]
    print(mode,string,len(valid),'of',len(subset),'midi',min(r['midi'] for r in valid),max(r['midi'] for r in valid),
          'excluded', [(r['midi'],r['median_cents']) for r in subset if not r['verified']])
