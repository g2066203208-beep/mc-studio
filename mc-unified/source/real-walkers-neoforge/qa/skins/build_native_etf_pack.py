#!/usr/bin/env python3
"""Prepare optional ETF 7.2.9 full-face blink data from approved Godone eye frames."""
from pathlib import Path
from PIL import Image
from zipfile import ZipFile, ZIP_DEFLATED
from io import BytesIO
import argparse,json
# ETF 7.2.9 marker and two-stage whole-face locations from its official template.
MARK={(1,16):-16776961,(0,16):-16777089,(0,17):-16776961,
      (2,16):-16711936,(3,16):-16744704,(3,17):-16711936,
      (0,18):-65536,(0,19):-8454144,(1,19):-65536,(2,19):-1,(3,18):-1}
COORDS=((8,8,16,16),(40,8,48,16))
DEST=((0,0),(32,0),(24,0),(56,0))
OPT=((52,16),(52,17),(52,18),(52,19),(53,17),(53,18))
T='assets/realwalkers/textures/entity/npc_pool/'
def rgba(n):return (n&255,(n>>8)&255,(n>>16)&255,(n>>24)&255)
def source_frame(img):
    a=Image.new('RGBA',(64,64))
    if img.size!=(256,256):return None
    for box in COORDS:
        x1,y1,x2,y2=box
        a.paste(img.crop((4*x1,4*y1,4*x2,4*y2)).resize((8,8),Image.Resampling.NEAREST),(x1,y1))
    return a
def make(base,frames):
    if all(base.getpixel(xy)==rgba(c) for xy,c in MARK.items()):
        return base.copy(),'original ETF markers'
    if base.size!=(64,64):return None,'unsupported dimensions'
    points=[(x,y) for a,b,c,d in COORDS for x in range(a,c) for y in range(b,d)]
    initial=[base.getpixel(p) for p in points]
    active=[]
    for frame in frames:
        vals=[frame.getpixel(p) for p in points]
        if any(a[3]!=b[3] for a,b in zip(initial,vals)):continue
        change=sum(a!=b for a,b in zip(initial,vals))
        active.append((change,frame))
    if not active or max(x[0] for x in active)==0:return None,'no native-scale eye variation'
    k,closed=max(active,key=lambda p:p[0])
    half=min((x for x in active if x[0]>0),key=lambda p:abs(p[0]-max(1,k/2)))[1]
    carrier=base.copy()
    # ETF face1/face3 are fully closed; face2/face4 are half closed.
    for i,h in enumerate((closed,half)):
        carrier.paste(h.crop(COORDS[0]),DEST[2*i])
        carrier.paste(h.crop(COORDS[1]),DEST[2*i+1])
    for xy in OPT:carrier.putpixel(xy,(0,0,0,0))
    for xy,c in MARK.items():carrier.putpixel(xy,rgba(c))
    carrier.putpixel((52,16),rgba(-256))
    return carrier,'two-step native ETF'
def main():
    p=argparse.ArgumentParser();p.add_argument('stage',type=Path);p.add_argument('pack',type=Path);args=p.parse_args()
    path=args.stage/T
    rows=[];pool=(args.stage/'data/godone-source-reviewed-npc-skins.tsv').read_text().splitlines()
    with ZipFile(args.pack,'w',ZIP_DEFLATED) as zip:
        zip.writestr('pack.mcmeta',json.dumps({'pack':{'pack_format':34,'description':'Godone native ETF eye profiles'}}))
        for row in pool:
            if row.startswith('#') or not row:continue
            digest,model,_=row.split('\t')
            base=Image.open(path/(digest+'.png')).convert('RGBA')
            frames=[]
            for img in sorted((path/digest).glob('*.png'),key=lambda f:int(f.stem)):
                with Image.open(img) as original:
                    frame=source_frame(original.convert('RGBA'))
                    if frame:frames.append(frame)
            tex,result=make(base,frames)
            rows.append((digest,result))
            if tex:
                b=BytesIO();tex.save(b,'PNG')
                zip.writestr(T+'etf/'+digest+'.png',b.getvalue())
    stats={k:sum(r[1]==k for r in rows) for _,k in rows}
    args.pack.with_suffix('.json').write_text(json.dumps({'stats':stats,'profiles':rows},indent=2))
    print(stats)
if __name__=='__main__':main()
