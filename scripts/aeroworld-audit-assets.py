#!/usr/bin/env python3
"""Audit all original publisher archives, never publish their contents."""
import argparse, concurrent.futures, hashlib, io, json, pathlib, re, urllib.request, zipfile
from collections import defaultdict
p=argparse.ArgumentParser()
p.add_argument('--out',type=pathlib.Path,required=True)
p.add_argument('--jars',type=pathlib.Path,required=True)
a=p.parse_args();a.out.mkdir(parents=True,exist_ok=True);a.jars.mkdir(parents=True,exist_ok=True)
lock=json.loads(pathlib.Path('viewer/aero-world/pack-lock.json').read_text())
def fetch(url):
    with urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'MC-Studio-resource-audit/1.0'}),timeout=90) as r: return r.read()
manifest=json.loads(fetch('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'))
version=next(x for x in manifest['versions'] if x['id']==lock['minecraft'])
client=json.loads(fetch(version['url']))['downloads']['client']
entries=[dict(name='minecraft-1.21.1.jar',**client)]+lock['jars']
pattern=re.compile(r'^assets/([a-z0-9_.-]+)/blockstates/([a-z0-9_./-]+)\.json$')
def scan(z,ids,nested,depth=0):
    for name in z.namelist():
        m=pattern.fullmatch(name)
        if m: ids.add(m[1]+':'+m[2])
        if name.endswith('.jar') and any(v in name.split('/') for v in ('jarjar','jars')):
            if depth>=8: raise ValueError('Nested archive depth exceeds audit bound')
            with zipfile.ZipFile(io.BytesIO(z.read(name))) as inner:
                nested.append(name);scan(inner,ids,nested,depth+1)
def one(e):
    ids=set();nested=[]
    try:
        b=fetch(e['url'])
        h=hashlib.sha256(b).hexdigest() if 'sha256' in e else hashlib.sha1(b).hexdigest()
        if h!=e.get('sha256',e.get('sha1')) or len(b)!=e['size']: raise ValueError('Hash or length mismatch')
        with zipfile.ZipFile(io.BytesIO(b)) as z: scan(z,ids,nested)
        (a.jars/e['name']).write_bytes(b)
        return dict(name=e['name'],ok=True,ids=sorted(ids),nested=nested)
    except Exception as exc: return dict(name=e['name'],ok=False,error=str(exc),ids=[],nested=[])
with concurrent.futures.ThreadPoolExecutor(max_workers=5) as pool: rows=list(pool.map(one,entries))
ids=sorted(set().union(*(set(r['ids']) for r in rows)))
ns=defaultdict(int)
for i in ids: ns[i.split(':')[0]]+=1
report=dict(expected=len(entries),verified=sum(r['ok'] for r in rows),resourceBlockstateIds=len(ids),namespaces=dict(sorted(ns.items())),files=[dict(name=r['name'],ok=r['ok'],ids=len(r['ids']),nested=r['nested'],error=r.get('error')) for r in rows])
(a.out/'asset-audit.json').write_text(json.dumps(report,indent=2))
(a.out/'blockstate-ids.json').write_text(json.dumps(ids))
print(json.dumps(report,indent=2))
if report['verified']!=len(entries): raise SystemExit('Incomplete official download')
