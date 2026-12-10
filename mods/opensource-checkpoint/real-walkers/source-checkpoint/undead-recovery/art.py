from PIL import Image
from io import BytesIO
from pathlib import Path
import sys,zipfile,random
p=Path(sys.argv[1]);p.mkdir(parents=True,exist_ok=True)
Image.new('RGBA',(1,1),'white').save(p/'recovery_white.png')
j=zipfile.ZipFile(sys.argv[2])
for slim in (False,True):
 style='slim' if slim else 'wide';who='alex' if slim else 'steve';width=3 if slim else 4
 skin=Image.open(BytesIO(j.read(f'assets/minecraft/textures/entity/player/{style}/{who}.png'))).convert('RGBA')
 for stage in range(3,7):
  im=skin.copy()
  for y in range(64):
   for x in range(64):
    r,g,b,a=skin.getpixel((x,y))
    if not a:continue
    v=(r+g+b)//3
    if stage==3: c=(min(215,86+v//2),min(232,108+v//2),min(247,147+v//2),101+(v%30))
    elif stage==4: c=(17+v//11,22+v//10,33+v//9,190+(v%22))
    elif stage==5: c=(20+v//6,24+v//6,27+v//6,255)
    else: c=(8+v//14,9+v//14,12+v//14,210)
    if 8<=x<16 and 8<=y<16 and stage==5:c=(r//2,g//2,b//2,a)
    if 8<=x<16 and 8<=y<16 and stage==6:c=(r//5,g//5,b//5,238)
    im.putpixel((x,y),c)
  im.save(p/f'recovery_{stage}_{style}.png')
 for seed in range(1,7):
  rng=random.Random(seed*451+int(slim)*193)
  im=skin.copy()
  # Distinct outward-facing head, torso, and arm/leg sites, with no hidden inner UVs.
  site=[((8,8,8,8),(40,8,8,8)), ((20,20,8,12),(20,36,8,12))]
  site.append(rng.choice([((44,20,width,12),(44,36,width,12)),((4,20,4,12),(4,36,4,12)),
    ((36,52,width,12),(52,52,width,12)),((20,52,4,12),(4,52,4,12))]))
  for (ox,oy,w,h),(qx,qy,_,_) in site:
   cx=rng.randint(1,max(1,w-2));cy=rng.randint(2,h-3)
   shape={(i,k) for i in range(w) for k in range(h)
          if abs(i-cx)*.80+abs(k-cy)*.52+rng.random()*.78<2.68}
   for i,k in shape:
    border=any((i+di,k+dk) not in shape for di,dk in ((1,0),(-1,0),(0,1),(0,-1)))
    shade=rng.randrange(-12,12)
    c=(83+shade,29+shade//2,31+shade//2,255) if border else (188+shade,175+shade,143+shade,255)
    im.putpixel((ox+i,oy+k),c)
    im.putpixel((qx+i,qy+k),((92,29,32,180) if border else (0,0,0,0)))
  im.save(p/f'revenant_early_{style}_{seed}.png')
