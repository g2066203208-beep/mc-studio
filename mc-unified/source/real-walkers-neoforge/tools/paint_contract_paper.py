from PIL import Image, ImageDraw, ImageFilter
import math,random,sys
from pathlib import Path
p=Path(sys.argv[1]); W,H=214,229
# Irregular single-state unfolded paper. Native-resolution pixels, point sampled by Minecraft.
poly=[(13,15),(30,12),(49,14),(74,11),(97,13),(117,10),(145,11),(170,8),(190,12),(197,17),(195,31),(200,46),(196,63),(200,79),(199,109),(202,127),(200,150),(203,173),(200,186),(201,202),(194,214),(179,216),(161,214),(146,219),(123,220),(106,217),(89,220),(70,216),(46,220),(27,215),(13,214),(9,207),(12,192),(8,175),(10,152),(6,139),(10,120),(7,104),(9,84),(6,70),(9,53),(8,36),(10,23)]
m=Image.new('L',(W,H));d=ImageDraw.Draw(m);d.polygon(poly,fill=255)
inner=m.filter(ImageFilter.MinFilter(3));exp=m.filter(ImageFilter.MaxFilter(3))
edge=m.filter(ImageFilter.MinFilter(19));shade=m.filter(ImageFilter.GaussianBlur(5))
im=Image.new('RGBA',(W,H));data=im.load();r=random.Random(664199)
base=Image.new('L',(37,40));base.putdata([r.randrange(256) for _ in range(37*40)])
cloud=base.resize((W,H),Image.Resampling.BILINEAR)
for y in range(H):
 for x in range(W):
  if m.getpixel((x,y)):
   f1=y-(76+.030*(x-99)); f2=y-(153-.038*(x-99))
   def fold(v,k):
    return (-9*math.exp(-((v+.7)/4.7)**2)+5*math.exp(-((v-3.2)/3.7)**2))*k
   vign=(1-shade.getpixel((x,y))/255)*30
   z=(cloud.getpixel((x,y))-127)*.035 + r.choice([-3,-1,0,0,0,1,2]) + fold(f1,.64)+fold(f2,1.05)-vign
   z+=2.9*math.sin(x*.042+y*.013)-2*math.cos(y*.08-x*.019)
   for cx,cy,v,rx,ry in [(23,38,12,18,23),(155,201,10,33,18),(191,68,11,18,30),(41,160,9,26,19),(112,20,8,50,10),(34,205,12,24,23)]:
    z-=v*math.exp(-((x-cx)/rx)**2-((y-cy)/ry)**2)
   if not inner.getpixel((x,y)): z-=35
   elif not edge.getpixel((x,y)):z-=1.8
   data[x,y]=tuple(max(0,min(255,round(c+z))) for c in (192,178,144))+(255,)
  elif y>=3 and m.getpixel((x,y-3)):data[x,y]=(25,19,15,140)
  elif exp.getpixel((x,y)):data[x,y]=(31,24,17,75)
d=ImageDraw.Draw(im)
# Weak fibres and edge wear; don't put fake text under live metadata.
for i in range(110):
 x=r.randrange(12,199);y=r.randrange(14,214)
 if inner.getpixel((x,y)):
  c=data[x,y]; v=r.randrange(4,15); data[x,y]=(c[0]-v,c[1]-v,c[2]-v,c[3])
# Fold-over at lower right, on the same sheet.
d.polygon([(178,215),(190,202),(200,202),(194,212),(189,215)],fill=(147,125,96,255))
d.line([(178,215),(189,203),(198,202)],fill=(213,197,155,255),width=1)
im.save(p/'godone_notice_details.png',optimize=True)
# Dark, raised wax; no faction art is baked into the asset.
w=37; wax=Image.new('RGBA',(w,w)); pix=wax.load()
for y in range(w):
 for x in range(w):
  a=math.atan2(y-18,x-18);dist=math.hypot(x-18,y-18)
  boundary=15.7+.9*math.sin(a*4+.42)+.55*math.cos(a*7-.62)+.45*math.sin(a*9)
  if dist<=boundary:
   value=(104 if dist<10.5 else 129 if dist<12.7 else 101 if dist<13.9 else 129)
   value+=round((18-x)*.34+(18-y)*.5)+r.randrange(-4,5)
   if boundary-dist<.85:value-=28
   pix[x,y]=(value,round(value*.36),round(value*.32),255)
  elif dist<=boundary+1.5 and y>14:pix[x,y]=(29,18,11,92)
wax.save(p/'godone_contract_wax.png',optimize=True)
