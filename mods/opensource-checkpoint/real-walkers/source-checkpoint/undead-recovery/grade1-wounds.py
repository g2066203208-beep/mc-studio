from PIL import Image
from pathlib import Path
from io import BytesIO
import sys, zipfile
out=Path(sys.argv[1]); root=out/'assets/realwalkers/textures/entity/undead'; root.mkdir(parents=True,exist_ok=True)
pal={'s':(82,54,48,255),'d':(105,52,46,255),'r':(145,78,64,255),'p':(151,142,116,255),'b':(208,199,164,255),'h':(235,221,182,255)}
# Independent handmade silhouettes: dark recessed pixels, dusty flesh lip, ivory bones across the cavity.
head=[(".ds.",".rpb","..dr"),("..s","..d",".rb",".ps"),("sd..","dr..","bpr.","sd..")]
chest=[("..sd.","..dr.","drbhs","srpps",".dhbs",".srds","..s.."),(".s...","drs..","srhds",".rpds",".dhrs",".srs.","..s.."),("..sd.","..sr.",".drds","srhbd","srpds",".dbhs",".srs.")]
big_head=[(".sdd.",".drs.","srhbd",".rpds","..ds."),(".ds..","sdrr.","dbhs.","srbds",".sds.")]
more=[(".sd.",".rds","dbhs","rpds","dhbs",".rds",".sd."),(".sd.","srds","dhbs","srps",".hbs",".ds.",".s..")]
arms=[(".sd","drs","bhs","bps","bhs","drs",".sd"),("ds.","srd","shb","spb","shb","srd","sd.")]
feet=[(".sd","drs","bhs","bps","bhs","drs"),("ds.","srd","shb","spb","shb","srd")]
jar=zipfile.ZipFile(sys.argv[2])
def wound(im,original,uv,outer,grid,x,y):
 changed=[]
 for j,row in enumerate(grid):
  for i,c in enumerate(row):
   if c=='.':continue
   u,v=x+i,y+j
   assert 0<=u<uv[2] and 0<=v<uv[3], (uv,grid,x,y)
   im.putpixel((uv[0]+u,uv[1]+v),pal[c])
   q=(outer[0]+u,outer[1]+v)
   # Keep the outer accessory pixels around the torn edge; clear inside to show the underlying damage.
   if c in 'pbhsd':im.putpixel(q,(0,0,0,0))
   elif original.getpixel(q)[3]:im.putpixel(q,pal[c])
   changed.append((uv[0]+u,uv[1]+v))
 return changed
for style,model,w in [('wide','steve',4),('slim','alex',3)]:
 skin=Image.open(BytesIO(jar.read(f'assets/minecraft/textures/entity/player/{style}/{model}.png'))).convert('RGBA')
 for n in range(6):
  im=skin.copy(); touched=[]
  touched+=wound(im,skin,(8,8,8,8),(40,8),big_head[n%2],(0,3,0,3,1,2)[n],(0,1,2,0,1,2)[n])
  touched+=wound(im,skin,(20,20,8,12),(20,36),more[n%2],(1,3,1,2,0,2)[n],(2,3,4,2,3,1)[n])
  parts=[((44,20,w,12),(44,36),arms[n%2],(n+1)%3+2),((36,52,w,12),(52,52),arms[1-n%2],n%3+3),((4,20,4,12),(4,36),feet[n%2],6),((20,52,4,12),(4,52),feet[1-n%2],6)]
  for k,(uv,outer,shape,y) in enumerate(parts):
   coords=wound(im,skin,uv,outer,shape,0 if uv[2]==3 else (n+k)%2,y)
   assert len(coords)>=14
   assert any(im.getpixel(q) in (pal['b'],pal['h']) for q in coords)
   touched+=coords
  assert len(set(touched))==len(touched) and 100<len(touched)<170
  assert sum(im.getpixel((x,y))!=skin.getpixel((x,y)) for x in range(64) for y in range(64))<260
  im.save(root/f'revenant_early_{style}_{n+1}.png')
assert len(list(root.glob('revenant_early_*.png')))==12
