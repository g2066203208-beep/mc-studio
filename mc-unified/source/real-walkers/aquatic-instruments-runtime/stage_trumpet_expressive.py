#!/usr/bin/env python3
"""Stage independently performed Iowa trumpet takes for a future QA candidate.
No changes to the shipped ff straight bank. No synthesis for unrecorded notes.
"""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import hashlib, json, re, subprocess as sp, sys
import numpy as np

source,out=map(Path,sys.argv[1:])
note=dict(C=0,Db=1,D=2,Eb=3,E=4,F=5,Gb=6,G=7,Ab=8,A=9,Bb=10,B=11)
rates=32000
def midi(s):return 12*(int(s[-1])+1)+note[s[:-1]]
reports=json.loads((source/'dynamics-verified.json').read_text())
assets=out/'assets/aquaticorchestra'
def pack(rec):
    file=source/'raw'/rec['file']
    kind,dynamic,lo,hi=re.fullmatch(r'Trumpet\.(novib|vib)\.(pp|mf|ff)\.([A-G]b?\d)([A-G]b?\d)\.aiff',file.name).groups()
    if (kind,dynamic)==('novib','ff'):return []
    targets=range(midi(lo),midi(hi)+1)
    starts=rec['intervals_cs']; errors=rec['pitches']
    assert len(targets)==len(starts)==len(errors)
    pcm=np.frombuffer(sp.check_output(['ffmpeg','-nostdin','-v','error','-i',str(file),'-ar',str(rates),'-ac','1','-f','f32le','-']),'<f4')
    src_hash=hashlib.sha256(file.read_bytes()).hexdigest()
    rows=[]
    for i,(n,(start,end),err) in enumerate(zip(targets,starts,errors)):
        assert 52<=n<=87 and abs(err)<40
        a=max(0,start-8); b=end+13
        assert i==0 or starts[i-1][1]<a
        assert i+1==len(starts) or b<starts[i+1][0]
        assert a<b and b*rates//100 <= len(pcm)
        part=pcm[a*rates//100:b*rates//100].copy()
        assert np.isfinite(part).all() and np.max(np.abs(part))>.004
        # 4 ms fades handle the archive's noise floor outside the performed tone.
        fade=np.linspace(0,1,rates*4//1000,endpoint=True)
        part[:len(fade)]*=fade;part[-len(fade):]*=fade[::-1]
        p=f'notes/trumpet/expressive/{kind}_{dynamic}/{n}'
        dest=assets/'sounds'/(p+'.ogg');dest.parent.mkdir(parents=True,exist_ok=True)
        sp.run(['ffmpeg','-nostdin','-v','error','-y','-f','f32le','-ar',str(rates),'-ac','1','-i','pipe:0','-c:a','libvorbis','-q:a','4',str(dest)],input=part.tobytes(),check=True)
        sp.run(['ffmpeg','-nostdin','-v','error','-i',str(dest),'-f','null','-'],check=True)
        rows.append({'key':f'trumpetnote.{kind}.{dynamic}.{n}','event':{'sounds':[{'name':f'aquaticorchestra:{p}','stream':False}]},
                     'midi':n,'kind':kind,'dynamic':dynamic,'raw':file.name,'raw_sha256':src_hash,'interval_cs':[a,b],
                     'cents':err,'duration_s':round(len(part)/rates,3),'rms':round(float(np.sqrt(np.mean(part**2))),5)})
    return rows
with ThreadPoolExecutor(5) as p:
    rows=[x for group in p.map(pack,reports) for x in group]
from collections import Counter
expected={('novib','pp'):36,('novib','mf'):35,('vib','ff'):35,('vib','mf'):35,('vib','pp'):35}
assert Counter((r['kind'],r['dynamic']) for r in rows)==expected
assert len({r['key'] for r in rows})==len(rows)
for mode,num in expected.items():
    assert {r['midi'] for r in rows if (r['kind'],r['dynamic'])==mode}==set(range(52,52+num))
(out/'expressive-registry.json').write_text(json.dumps({r['key']:r['event'] for r in rows},indent=2)+'\n')
(out/'expressive-manifest.json').write_text(json.dumps(rows,indent=2)+'\n')
print('176 independent takes staged, without replacing existing 36 ff straight notes.')
