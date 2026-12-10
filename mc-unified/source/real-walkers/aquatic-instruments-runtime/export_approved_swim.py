#!/usr/bin/env python3
"""Bake the approved 7 × 8 fish workbook into the independent orchestra and drum render paths."""
from pathlib import Path
import io,json,math,zipfile,hashlib
from PIL import Image
S=Path(__file__).resolve().parent
R=S.parent/'aquatic-drums-runtime'
orch=S/'resources/assets/aquaticorchestra'
drum=R/'resources/assets/aquaticdrums'
modeldir=drum/'models/item'; sub=modeldir/'fish_cue'
sub.mkdir(parents=True,exist_ok=True)
source=S/'approved-swim-frames.zip'
def rows(im):
 """Merge straight identically colored voxel runs without changing any paint."""
 p=im.load();active={};out=[]
 for y in range(im.height):
  data={};x=0
  while x<im.width:
   c=p[x,y]
   if c[3]==0:x+=1;continue
   X=x+1
   while X<im.width and p[X,y]==c:X+=1
   key=(x,X,int.from_bytes(bytes(c[:3]),'big'));data[key]=active.pop(key,y);x=X
  for (a,b,c),lo in active.items():out.append((a,lo,b,y,c))
  active=data
 for (a,b,c),lo in active.items():out.append((a,lo,b,im.height,c))
 return out
with zipfile.ZipFile(source) as z:
 legend=json.loads(z.read('manifest.json'))
 frames=[[Image.open(io.BytesIO(z.read(f'fish-{i}-frame-{f}.png'))).convert('RGBA') for f in range(8)] for i in range(7)]
palette=sorted({c for fs in frames for im in fs for *_,c in rows(im)})
sz=2**math.ceil(math.log2(max(2,math.ceil(math.sqrt(len(palette))))))
at=Image.new('RGB',(sz,sz))
scale=16/sz;uv={}
for i,color in enumerate(palette):
 x,y=i%sz,i//sz;at.putpixel((x,y),(color>>16,(color>>8)&255,color&255))
 uv[color]=[round((n+m)*scale,6) for n,m in [(x,.08),(y,.08),(x,.92),(y,.92)]]
at.save(drum/'textures/item/fish_cue.png')
out=[];met=[]
for i,fs in enumerate(frames):
 N=512>>i;assert legend[i]['length']==N and all(a.width==N and a.getbbox()[0::2]==(0,N) for a in fs)
 span=max(N,max(a.height for a in fs)+2)
 lengthnorm=14/span;arr=[];counts=[]
 for f,a in enumerate(fs):
  elements=[];box=[]
  # Center per sprite canvas, not per frame bounds: no fitted-size animation jitter.
  for x,y,X,Y,rgb in rows(a):
   cross0=a.height/2-Y;cross1=a.height/2-y
   length0=N-X;length1=N-x
   z=max(1.0,min(6.0,legend[i]['bodyHeight']*.105))
   fl=[cross0/69,length0/N,-z/69,cross1/69,length1/N,z/69]
   box.extend([*(round(n,6) for n in fl),rgb,63])
   coords=lambda a,b,c:[round(8+a*lengthnorm,6),round(8+(b-N/2)*lengthnorm,6),round(8+c*lengthnorm,6)]
   lo=coords(cross0,length0,-z);hi=coords(cross1,length1,z)
   assert all(0<=x<y<=16 for x,y in zip(lo,hi))
   elements.append(dict(**{'from':lo,'to':hi},faces={s:{'uv':uv[rgb],'texture':'#ink'} for s in ('north','south','east','west','up','down')},shade=False))
  arr.append(box);counts.append(len(elements))
  j=dict(textures={'ink':'aquaticdrums:item/fish_cue','particle':'aquaticdrums:item/fish_cue'},ambientocclusion=False,gui_light='front',elements=elements)
  if f==0:
   j['overrides']=[dict(predicate={'custom_model_data':k},model=f'aquaticdrums:item/fish_cue/{i}_{k}') for k in range(1,8)]
   p=modeldir/f'fish_cue_{i}.json'
  else:p=sub/f'{i}_{f}.json'
  p.write_text(json.dumps(j,separators=(',',':'))+'\n')
 met.append(dict(tier=i,species=legend[i]['species'],length=N,span=span,bodyHeight=legend[i]['bodyHeight'],frameElements=counts))
 out.append(dict(species=legend[i]['species'],length=N,bodyHeight=legend[i]['bodyHeight'],frames=arr))
assert [a['length'] for a in met]==[512,256,128,64,32,16,8]
(drum/'fish_cues.json').write_text(json.dumps(met,ensure_ascii=False,separators=(',',':'))+'\n')
(orch/'piano/fish-voxels.json').write_text(json.dumps(dict(source_sha256=hashlib.sha256(source.read_bytes()).hexdigest(),fish=out),ensure_ascii=False,separators=(',',':'))+'\n')
print('Shared archive: all seven species × eight frames; approved lengths', [a['length'] for a in met],'; per-species max cuboids', [max(row['frameElements']) for row in met])
