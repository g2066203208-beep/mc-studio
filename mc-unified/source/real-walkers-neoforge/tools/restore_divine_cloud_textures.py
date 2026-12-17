"""Authored original, periodic pixel cloud material for the old Godone cloud IDs."""
import math
import random
from pathlib import Path
from PIL import Image

P=Path(__file__).resolve().parents[1] / 'src/main/resources/assets/angel_cloud_gate/textures/block'
P.mkdir(parents=True, exist_ok=True)
def field(x,y,n,seed):
    rand=random.Random(seed+n); a=[[rand.random() for _ in range(n)] for _ in range(n)]
    def sm(t):return t*t*(3-2*t)
    x*=n;y*=n; ix=math.floor(x);iy=math.floor(y); tx=sm(x-ix);ty=sm(y-iy)
    A=lambda u,v:a[v%n][u%n]
    lo=A(ix,iy)*(1-tx)+A(ix+1,iy)*tx
    hi=A(ix,iy+1)*(1-tx)+A(ix+1,iy+1)*tx
    return lo*(1-ty)+hi*ty

for face,base,amp,seed,shear in [
 ('top',(247,250,253),12,7611,.10),
 ('side',(228,238,248),16,7613,.40),
 ('bottom',(214,229,244),14,7614,-.10)]:
    image=Image.new('RGB',(64,64))
    for iy in range(64):
        for ix in range(64):
            x=ix/64;y=iy/64
            xx=x+shear*math.sin(2*math.pi*y)*.2
            yy=y+.08*math.sin(2*math.pi*x)
            n=sum(k*field(xx,yy,n,seed) for k,n in [(0.55,3),(.27,6),(.13,12),(.05,24)])
            w=math.sin(2*math.pi*(y+field(x,y,3,seed+7)*.27))
            v=round((n-.48)*amp+w*(1.5 if face=='side' else .65))
            image.putpixel((ix,iy),tuple(max(0,min(255,i+v)) for i in base))
    image.save(P/f'cloud_{face}.png',optimize=True)
