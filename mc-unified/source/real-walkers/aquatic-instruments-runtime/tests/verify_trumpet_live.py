from pathlib import Path
import csv,re,sys,zipfile,subprocess
import numpy as np
from scipy.signal import fftconvolve
d=Path(sys.argv[1])
wave=(d/'game.wav').read_bytes(); h=wave.find(b'data',12)+8
sr=48000
def region(a,b):
    return np.frombuffer(wave[h+((a-h)//8)*8:h+((b-h)//8)*8],'<f4').reshape(-1,2).mean(axis=1).astype(float)
cases=list(csv.DictReader((d/'input.csv').open()))
events=(d/'events.txt').read_text()
product=[(int(b),int(m),int(n)) for n,b,m in re.findall(r'AQUA_TRUMPET on midi=(\d+) band=(\d+) valves=(\d+)',events)]
aims=[(int(c['band']),int(c['mask']),int(c['midi'])) for c in cases if 52<=int(c['midi'])<=87]
print(f'Expected {len(aims)} audible; client logged {len(product)}; off {events.count("AQUA_TRUMPET off")}',flush=True)
assert len(cases)==64 and len({(int(c['band']),int(c['mask'])) for c in cases})==64
assert product==aims, ([(i,a,b) for i,(a,b) in enumerate(zip(aims,product)) if a!=b][:10],aims[-6:],product[-6:])
assert events.count("AQUA_TRUMPET off")==len(product)
def compare(a,t):
    t=t-t.mean()
    c=fftconvolve(a,t[::-1],mode='valid')
    e=fftconvolve(a*a,np.ones(len(t)),mode='valid').clip(1e-10)
    return float(np.max(c/np.sqrt(e*np.dot(t,t))))
rlist=[]; sil=[]
refs={}
with zipfile.ZipFile(sys.argv[2]) as z:
    for c in cases:
        k,m,n,a,b,q=map(int,list(c.values()))
        r=region(a,b+int(sr*.07)*8)
        quiet=region(b+int(sr*.17)*8,q)
        peak=lambda x:float(np.max(np.abs(x)))
        assert len(r)>sr*.25 and len(quiet)>sr*.015
        assert peak(quiet)<.004,(k,m,n,'release',peak(quiet))
        if not 52<=n<=87:
            assert peak(r)<.004,(k,m,n,'range',peak(r))
            sil.append((k,m,n));continue
        if n not in refs:
            blob=z.read(f'assets/aquaticorchestra/sounds/notes/trumpet/direct/{n}.ogg')
            refs[n]=np.frombuffer(subprocess.check_output(['ffmpeg','-v','error','-i','pipe:0','-ar',str(sr),'-ac','1','-f','f32le','-'],input=blob),'<f4').astype(float)
        ref=refs[n]
        p=max(compare(r,ref[j:j+4800]) for j in (0,800,1800,3300,4800,6800))
        print(f'band={k} mask={m:03b} concert_midi={n} correlation={p:.4f}; tail_peak={peak(quiet):.5f}',flush=True)
        assert p>.83,(k,m,n,p)
        rlist.append(p)
assert set(refs)==set(range(52,88))
print(f'{len(product)} audible note events, {len(refs)}/36 pitches, all eight masks, {len(sil)} out-of-range intentional silence: {sil}, minimum r={min(rlist):.4f}.')
