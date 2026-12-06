import hashlib,json,pathlib,urllib.request,sys
out=pathlib.Path(sys.argv[1]);out.parent.mkdir(parents=True,exist_ok=True)
def fetch(url):
    with urllib.request.urlopen(url,timeout=90) as r:return r.read()
m=json.loads(fetch('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'))
v=next(x for x in m['versions'] if x['id']=='1.21.1')
details=json.loads(fetch(v['url']))
c=details['downloads']['client'];b=fetch(c['url'])
assert len(b)==c['size'] and hashlib.sha1(b).hexdigest()==c['sha1']
out.write_bytes(b)
print('Verified original Minecraft 1.21.1 client assets',len(b))
