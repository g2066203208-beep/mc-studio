#!/usr/bin/env python3
"""Build local registry from verified direct Iowa FF notes, not a chromatic pitch-shift bank."""
import concurrent.futures,hashlib,json,pathlib,subprocess,sys
src,out=map(pathlib.Path,sys.argv[1:])
manifest=json.loads((src/'verified.json').read_text())
notes={e['midi']:e for e in manifest['samples']};assert set(notes)==set(range(52,88)) and not manifest['missing']
raw={f.name:f for f in (src/'samples').rglob('*') if f.is_file()}
base=out/'assets/aquaticorchestra'; dest=base/'sounds/notes/trumpet/direct';dest.mkdir(parents=True,exist_ok=True)
def encode(v):
 n,meta=v; f=raw[meta['name']]
 assert hashlib.sha256(f.read_bytes()).hexdigest()==meta['sha256'],f
 o=dest/f'{n}.ogg'
 subprocess.run(['ffmpeg','-nostdin','-v','error','-y','-i',str(f),'-ac','1','-ar','32000','-c:a','libvorbis','-q:a','4',str(o)],check=True)
 subprocess.run(['ffmpeg','-nostdin','-v','error','-i',str(o),'-f','null','-'],check=True)
 return f'trumpetnote.ff.{n}',{'sounds':[{'name':f'aquaticorchestra:notes/trumpet/direct/{n}','stream':False}]}
with concurrent.futures.ThreadPoolExecutor(5) as w: entries=dict(w.map(encode,sorted(notes.items())))
p=base/'sounds.json'
db=json.loads(p.read_text());db.update(entries);p.write_text(json.dumps(db,indent=2)+'\n')
print(f'Trumpet: {len(entries)} direct verified no-vibrato samples, no neighboring pitch fallback.')
