# Rebuild the original skin ZIP as an opted-in Minecraft 1.21.1 client resource pack.
import hashlib,io,json,subprocess,zipfile
from pathlib import Path
from PIL import Image
import sys
if len(sys.argv)!=4: raise SystemExit('Usage: build-npc-textures.py MC_STUDIO_CLONE SOURCE_REVIEWED_TSV OUTPUT_ZIP')
git=sys.argv[1]
raw=subprocess.check_output(['git','-C',git,'ls-tree','31bea5e0cebea5690e69f1daad1bab9cdb009c20'],text=True)
parts=[]
for line in raw.splitlines():
 s,n=line.split('\t'); parts.append((n,s.split()[2]))
archive=b''.join(subprocess.check_output(['git','-C',git,'cat-file','blob',sha]) for name,sha in sorted(parts) if name.startswith('part-') and name.endswith('.bin'))
assert hashlib.sha256(archive).hexdigest()=='cb6e196cbf224b15a27f7de004ad82bcbe1e820fdae66e56ebf3a488c509d424'
manifest=Path(sys.argv[2])
target={l.split('\t')[0] for l in manifest.read_text().splitlines() if l and not l.startswith('#')}
found=set()
with zipfile.ZipFile(io.BytesIO(archive)) as src,zipfile.ZipFile(sys.argv[3],'w',compression=zipfile.ZIP_DEFLATED) as dst:
 dst.writestr('pack.mcmeta',json.dumps({'pack':{'pack_format':34,'description':'Godone character skins'}}))
 for name in src.namelist():
  if not name.startswith('skin/') or not name.endswith('.png'):continue
  data=src.read(name)
  b=bytearray(Image.open(io.BytesIO(data)).convert('RGBA').tobytes())
  for i in range(3,len(b),4):
   if b[i]==0:b[i-3:i]=b'\x00'*3
  h=hashlib.sha256(b).hexdigest()
  if h in target and h not in found:
   found.add(h);dst.writestr('assets/realwalkers/textures/entity/npc_pool/'+h+'.png',data)
assert found==target and len(found)==2860
print('SKIN_FILES_VERIFIED',len(found))
