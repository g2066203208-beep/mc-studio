#!/usr/bin/env python3
"""Stage the four additional one-instrument phrases without altering existing audio."""
import array
import json
from functools import lru_cache
from pathlib import Path
import subprocess
import sys

src,out=map(Path,sys.argv[1:3])
base=out/'assets'/'aquaticorchestra'
sounds=base/'sounds'
cues=sounds/'performance'
cues.mkdir(parents=True,exist_ok=True)
existing=json.loads((src/'assets/aquaticorchestra/sounds.json').read_text())
notes=src/'assets/aquaticorchestra/sounds/notes'
R=44100
spec={
    'guitar':['020_c4.ogg','032_e4.ogg','047_g4.ogg','008_a4.ogg'],
    'violin':['001_violin-c4-vsco2ce.ogg','004_violin-e4-vsco2ce.ogg','007_violin-g4-vsco2ce.ogg','002_violin-c5-vsco2ce.ogg'],
    'cello':['005_cello_arco_ff_sulc_c3_stereo.ogg','013_cello_arco_ff_sulg_e3_stereo.ogg',
             '014_cello_arco_ff_sulg_g3_stereo.ogg','009_cello_arco_ff_sulc_c4_stereo.ogg'],
    'handpan':['022_d4_01.ogg','040_f4_01.ogg','006_a4_01.ogg','017_c5_01.ogg'],
}
arco={'violin','cello'}
@lru_cache(maxsize=24)
def read(p):
    result=array.array('f')
    result.frombytes(subprocess.check_output(['ffmpeg','-nostdin','-v','error','-i',str(p),
        '-ar',str(R),'-ac','1','-f','f32le','-']))
    if sys.byteorder!='little': result.byteswap()
    return result

for name,files in spec.items():
    if f'performance.{name}' in existing:
        # Allow an externally prepared, complete override in future builds.
        assert (src/f'assets/aquaticorchestra/sounds/performance/{name}.ogg').is_file()
        continue
    mixed=array.array('f',[0.0])*int(8*R)
    for i,t,d,g in [(0,.06,1.25,.8),(1,1.13,1.15,.63),(2,2.15,1.27,.76),(3,3.19,1.43,.71),
                    (2,4.56,1.12,.65),(1,5.60,1.10,.59),(0,6.62,1.33,.76)]:
        a=read(notes/name/files[i]); length=min(len(a),int(d*R))
        if not length: raise ValueError((name,files[i]))
        start=int(t*R); attack=int(R*(.037 if name in arco else .004))
        tail=min(length//2,int(R*(.22 if name in arco else .20)))
        for j in range(length):
            mixed[start+j]+=a[j]*g*min(1,j/attack,(length-1-j)/tail)
    peak=max(map(abs,mixed))
    if peak<.02: raise ValueError((name,peak))
    if peak>.54:
        mixed=array.array('f',(s*.54/peak for s in mixed))
    if sys.byteorder!='little': mixed.byteswap()
    cue=cues/(name+'.ogg')
    subprocess.run(['ffmpeg','-nostdin','-v','error','-y','-f','f32le','-ar',str(R),
        '-ac','1','-i','-','-c:a','libvorbis','-q:a','5',str(cue)],input=mixed.tobytes(),check=True)
    decoded=read(cue)
    actual=max(map(abs,decoded))
    assert len(decoded)==8*R and .02<actual<.95,(name,len(decoded),actual)
    existing['performance.'+name]={'sounds':[{'name':'aquaticorchestra:performance/'+name,
                                             'stream':True,'attenuation_distance':16}]}
    print(f'{name}: 8s mono Vorbis, {cue.stat().st_size} bytes, peak {actual:.3f}')
assert set(spec)<=set(k.removeprefix('performance.') for k in existing)
(base/'sounds.json').write_text(json.dumps(existing,indent=2)+'\n')

# Note sound events for the shared 88-key keyboard chart. Both instruments
# retain their own genuine sound bank and interpolate only between adjacent roots.
for instrument,folder,roots in (('grand','piano',range(24,109,6)),
                                ('electric','keytar',range(30,97,6))):
    for root in roots:
        if instrument=='grand':
            candidates=[notes/folder/f'grand-m{root:03}-v056.ogg']
        else:
            prefix=f'_samples_{"c" if root%12==0 else "fs"}{root//12-1}v80.ogg'
            candidates=list((notes/folder).glob('*'+prefix))
        assert len(candidates)==1 and candidates[0].is_file(),(instrument,root,candidates)
        existing[f'pianokey.{instrument}.{root}']={'sounds':[{
            'name':'aquaticorchestra:notes/'+folder+'/'+candidates[0].stem,
            'stream':False,'attenuation_distance':16}]}
(base/'sounds.json').write_text(json.dumps(existing,indent=2)+'\n')
