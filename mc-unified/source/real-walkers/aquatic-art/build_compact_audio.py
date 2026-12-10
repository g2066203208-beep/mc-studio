#!/usr/bin/env python3
"""Build local Ogg asset pilots; not a Minecraft runtime or a full SFZ port."""
from array import array
from concurrent.futures import ThreadPoolExecutor
from collections import defaultdict
import csv, json, math, re, subprocess as sp, sys
from pathlib import Path
src,stage,out=map(Path,sys.argv[1:4])
out.mkdir(exist_ok=True,parents=True)
def samples(p):
    return sorted(q for q in p.rglob('*') if not q.name.startswith('.') and '__MACOSX' not in q.parts and q.suffix.lower() in {'.flac','.wav','.aif','.aiff'})
tasks=[]
def add(kind, paths, cap):
    for p in paths:
        name=(p.parent.name+"_"+p.stem) if kind in {"drums","harp","keytar"} else p.stem
        ident=sum(t[0]==kind for t in tasks)+1
        tasks.append((kind,p,cap,f"{ident:03d}_{name}"))
for kind, cap in {'guitar':4,'electric':4,'bass':4,'harp':5,'handpan':5,'keytar':6}.items():
    add(kind,samples(stage/kind),cap)
drums=defaultdict(list)
for file in samples(stage/'drums'): drums[file.parent.name].append(file)
for part, files in drums.items():
    if part.startswith('SnareRest'):continue
    files.sort(key=lambda q:int(re.match(r'^\d+',q.stem).group()))
    add('drums',[files[i] for i in sorted(set(round((len(files)-1)*r) for r in [.18,.4,.65,.85]))],4.5)
pad_names='Kick04 Kick06 Snare09 Snare14 Clap01 Claves01 ClosedHiHat01-01 ClosedHiHat02-01 OpenHiHat02-01 Cymbal01-01 Cymbal02 HighTom02-01 MidTom02-01 LowTom02-01 Shaker04 ShakerLong01'.split()
add('sampler',[q for q in samples(stage/'sampler') if q.stem in pad_names],4)
cello=samples(stage/'cello')
for string in 'CGDA':
    own=[q for q in cello if f'.sul{string}.' in q.name]
    def midi(p):
        n=re.search(r'\.([A-G][b#]?[0-9])\.stereo',p.name)[1]
        return (int(n[-1])+1)*12+{'C':0,'D':2,'E':4,'F':5,'G':7,'A':9,'B':11}[n[0]]+n.count('#')-n.count('b')
    own.sort(key=midi);add('cello',[own[i] for i in sorted(set(range(0,len(own),3))|{len(own)-1})],5)
for kind in ('flute','violin'):add(kind,sorted(src.glob(kind+'-*.wav')),5)
for kind in ('flute','trumpet','trombone','horn','sax'):add(kind,sorted((src/'iowa').glob(kind+'-*.aif')),4.5)
assert len([t for t in tasks if t[0]=='sampler'])==16
def run(args): return sp.check_output(args,stdin=sp.DEVNULL)
def one(t):
    kind,p,cap,name=t; safe=re.sub(r'[^a-z0-9_-]',lambda m:'s' if m[0]=='#' else '_',name.lower())
    target=out/kind/(safe+'.ogg');target.parent.mkdir(exist_ok=True,parents=True)
    src_sec=float(run(['ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0',str(p)]))
    gain=-2.0
    suffix=f',atrim=end={cap},afade=t=out:st={cap-.13}:d=0.13' if src_sec>cap else ''
    for _ in range(4):
        af=f'volume={gain:.4f}dB'+suffix
        run(['ffmpeg','-nostdin','-v','error','-y','-i',str(p),'-af',af,'-ac','1','-ar','32000','-c:a','libvorbis','-q:a','4',str(target)])
        pcm=array('f');pcm.frombytes(run(['ffmpeg','-nostdin','-v','error','-i',str(target),'-f','f32le','-']))
        peak=max(map(abs,pcm))
        if 0<peak<=0.93:break
        if not peak:raise ValueError(f'silent input: {p}')
        gain-=max(.55,20*math.log10(peak/.87))
    else: raise ValueError(f'peak could not be bounded: {p} {peak}')
    return (kind,target.name,p.name,target.stat().st_size,len(pcm)*2,round(len(pcm)/32000,5),round(peak,6))
assert len({(kind,re.sub(r'[^a-z0-9_-]',lambda m:'s' if m[0]=='#' else '_',n.lower())) for kind,_,_,n in tasks})==len(tasks),'duplicate output names'
with ThreadPoolExecutor(max_workers=5) as pool:
    rows=list(pool.map(one,tasks))
with (out/'MANIFEST-RECORDED.tsv').open('w') as f:
    writer=csv.writer(f,delimiter='\t')
    writer.writerow(('instrument','file','source','encoded_bytes','decoded_PCM16_bytes','seconds','peak'))
    writer.writerows(rows)
print(json.dumps(dict(files=len(rows),instruments=len(set(r[0] for r in rows)),encoded_bytes=sum(r[3] for r in rows),decoded_PCM16_bytes=sum(r[4] for r in rows)),ensure_ascii=False))
