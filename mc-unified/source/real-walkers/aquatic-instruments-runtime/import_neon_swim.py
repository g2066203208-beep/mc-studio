"""Replace the three Neon Tide species in the shared orchestra archive.
The four remaining species retain their approved voxel frames. PNGs are unchanged.
"""
from pathlib import Path
import json,math,hashlib
from PIL import Image
asset=Path(__file__).resolve().parent/'resources/assets/aquaticorchestra'
source=asset/'performance/original-sprites'
dst=asset/'piano/fish-voxels.json'
d=json.loads(dst.read_text())
def slices(path,phase):
 src=Image.open(path).convert('RGBA')
 W,H=src.size
 out=Image.new('RGBA',(W,H+8))
 for x in range(W):
  tail=1-x/W
  y=4+round(3.8*tail**1.6*math.sin((phase/8-tail*.42)*math.tau))
  out.paste(src.crop((x,0,x+1,H)),(x,y))
 pix=out.load(); boxes=[]
 zstep=1/(H+8); center=(H+8)/2
 for yy in range(out.height):
  x=0
  while x<W:
   c=pix[x,yy]
   if not c[3]:x+=1;continue
   end=x+1
   while end<W and pix[end,yy]==c:end+=1
   # The two renderers use normalized X for body width, +Y from nose to tail.
   # Keep a real, shallow depth along Z; the viewed faces retain the original RGBA color.
   xx=(center-yy-1)*zstep;XX=(center-yy)*zstep
   y0=(W-end)/W;y1=(W-x)/W
   depth=.30*max(.32,math.sin(math.pi*(x+end)/(2*W))**.5)
   boxes.extend([round(xx,5),round(y0,5),round(-depth,5),round(XX,5),round(y1,5),round(depth,5),(c[0]<<16)|(c[1]<<8)|c[2],63])
   x=end
 return boxes
checks={}
for i in (1,2,3):
 p=source/f'fish{i}.png'
 frames=[slices(p,j) for j in range(8)]
 assert len({json.dumps(f) for f in frames})==8
 d['fish'][i]['frames']=frames
 checks[d['fish'][i]['species']]=hashlib.sha256(p.read_bytes()).hexdigest()
d['neonOriginalSprites']=checks
assert len(d['fish'])==7 and all(len(f['frames'])==8 for f in d['fish'])
dst.write_text(json.dumps(d,separators=(',',':'),ensure_ascii=False)+'\n')
print('canonical orchestra archive:',len(d['fish']),'×',8,'frames;',checks)
