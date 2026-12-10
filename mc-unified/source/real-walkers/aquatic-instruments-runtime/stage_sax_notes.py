#!/usr/bin/env python3
"""Stage lossless-source MTG SoloSax as compact mono Vorbis, retaining every independent pitch."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import hashlib, json, subprocess, sys

src, out = map(Path, sys.argv[1:])
root = out / 'assets/aquaticorchestra'
config = root / 'sounds.json'
sounds = json.loads(config.read_text())
audit = json.loads((src/'mtg-source-audit.json').read_text())
ranges = {'sop':(56,88), 'alt':(49,81), 'ten':(44,76), 'bar':(36,69)}
groups = {'sop':('p','f'),'alt':('p','f'),'ten':('p','f'),'bar':('m','f')}
storage = root/'sounds/sax'
storage.mkdir(parents=True,exist_ok=True)
entries = []
for g in audit['groups']:
    voice, dynamic = g['instrument'],g['layer']
    if dynamic not in groups[voice]: continue
    lo,hi=ranges[voice]
    assert {x['midi'] for x in g['hits']}==set(range(lo,hi+1))
    assert len({h['sha'] for h in g['hits']})==hi-lo+1
    for h in g['hits']:
        entries.append((voice,dynamic,h))

def encode(entry):
    voice,dyn,h=entry
    data=(src/h['file']).read_bytes()
    sha=hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest()
    assert sha==h['sha'], h['file']
    key=f'{voice}.{dyn}.{h["midi"]}'
    destination=storage/f'{key}.ogg'
    subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-nostdin','-y','-threads','1','-i',str(src/h['file']),
                    '-vn','-ac','1','-ar','24000','-af','silenceremove=start_periods=1:start_duration=0.010:start_threshold=-51dB',
                    '-c:a','libvorbis','-q:a','4',str(destination)], check=True)
    subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-nostdin','-i',str(destination),'-f','null','-'],check=True)
    return key, destination.stat().st_size
with ThreadPoolExecutor(max_workers=5) as pool:
    converted=list(pool.map(encode,entries))
assert len(converted)==266
for key,n in converted:
    sounds[f'saxnote.{key}']={'sounds':[{'name':f'aquaticorchestra:sax/{key}','stream':False}]}
config.write_text(json.dumps(sounds,ensure_ascii=False,indent=2)+'\n')
(root/'sax-credits.txt').write_text('MTG Solo Saxophones — recordings by Music Technology Group / Universitat Pompeu Fabra, SFZ arrangement by kinwie. https://github.com/sfzinstruments/MTG.SoloSax ; CC BY 4.0. Adaptation: compact mono Vorbis with leading silence trimmed, no pitch substitution. Soprano, Alto, Tenor use p/f. Baritone uses mf/f.\n')
print('Sax source hash + output decoding:',len(converted),'independent pitch/dynamic pairs',sum(n for k,n in converted),'bytes')
