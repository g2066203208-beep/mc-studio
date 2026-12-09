#!/usr/bin/env python3
"""Reproduce the pilot using a local, authorized ZIP. Never download or publish source PNGs."""
import argparse, collections, hashlib, io, json, zipfile
from pathlib import Path
from PIL import Image

RECIPES = json.loads(Path(__file__).with_name("pilot-recipes.json").read_text(encoding="utf-8"))
def uv_faces(slim):
    a = 3 if slim else 4
    for part,x,y,ox,oy,w,h,d in [
        ("head",0,0,32,0,8,8,8),("body",16,16,16,32,8,12,4),
        ("right_arm",40,16,40,32,a,12,4),("left_arm",32,48,48,48,a,12,4),
        ("right_leg",0,16,0,32,4,12,4),("left_leg",16,48,0,48,4,12,4)]:
        for outer,x0,y0 in [(False,x,y),(True,ox,oy)]:
            for side,xx,yy,ww,hh in [
                ("top",x0+d,y0,w,d),("bottom",x0+d+w,y0,w,d),
                ("right",x0,y0+d,d,h),("front",x0+d,y0+d,w,h),
                ("left",x0+d+w,y0+d,d,h),("back",x0+2*d+w,y0+d,w,h)]:
                yield dict(part=part,side=side,outer=outer,x=xx,y=yy,w=ww,h=hh)
def points(f):
    return {(x,y) for y in range(f["y"],f["y"]+f["h"]) for x in range(f["x"],f["x"]+f["w"])}
def png(im):
    b=io.BytesIO(); im.save(b,format="PNG"); return b.getvalue()
def gaze(a,kind,dx,dy):
    b=a.copy(); px=a.getpixel
    if kind in ("normal","back"):
        x=9 if kind=="normal" else 25; y=12
        if dy==0 and dx:
            x+=4 if dx>0 else 0
            b.putpixel((x,y),px((x+1,y))); b.putpixel((x+1,y),px((x,y)))
    elif kind in ("minion","allen"):
        if kind=="minion" and dy<0: return b
        bg=px((10,13 if kind=="minion" else 10))
        for y in [11,12]:
            for x in [11,12]: b.putpixel((x,y),bg)
        for y in [11,12]:
            for x in [11,12]: b.putpixel((x+dx,y+dy),px((x,y)))
    return b
def make_frames(a,rec,faces):
    half=a.copy(); closed=a.copy(); mask=Image.new("RGBA",(64,64)); touched=set()
    for x,y,w,h,sx,sy in rec["rects"]:
        target=a.getpixel((sx,sy))
        for yy in range(y,y+h):
            for xx in range(x,x+w):
                p=(xx,yy); touched.add(p); orig=a.getpixel(p)
                closed.putpixel(p,target)
                mid=(target if yy<y+(h+1)//2 else orig) if h>1 else tuple(round((i+j)/2) for i,j in zip(orig,target))
                half.putpixel(p,mid); mask.putpixel(p,(255,255,255,255))
    frames=[a]+[gaze(a,rec["gaze"],*v) for v in [(-1,0),(1,0),(0,-1),(0,1)]]+[half,closed]
    allowed=set().union(*(points(f) for f in faces)); base=set().union(*(points(f) for f in faces if not f["outer"]))
    assert touched<=allowed
    for f in frames:
        for yy in range(64):
            for xx in range(64):
                p=(xx,yy); before=a.getpixel(p); after=f.getpixel(p)
                assert p in touched or before==after,(rec["id"],p)
                assert p not in base or before[3]==after[3],(rec["id"],p,"alpha")
    return frames,mask,touched
def main():
    ap=argparse.ArgumentParser();ap.add_argument("zip");ap.add_argument("out");args=ap.parse_args()
    out=Path(args.out);out.mkdir(parents=True,exist_ok=True)
    lookup={r["sha256"]:r for r in RECIPES}; done=set(); inventory=[]; hashes=set(); models=collections.Counter(); animated=0
    with zipfile.ZipFile(args.zip) as z, zipfile.ZipFile(out/"pilot-profiles.zip","w",zipfile.ZIP_DEFLATED) as dest:
        for i,n in enumerate(n for n in z.namelist() if n.lower().endswith(".png")):
            raw=z.read(n);sha=hashlib.sha256(raw).hexdigest();hashes.add(sha)
            a=Image.open(io.BytesIO(raw)).convert("RGBA");assert a.size==(64,64)
            model="SLIM" if n.rsplit("/",1)[-1].startswith("Alex_") else "WIDE";models[model]+=1
            faces=list(uv_faces(model=="SLIM"));assert len(faces)==72
            rec=lookup.get(sha);status="unreviewed"
            if rec:
                status="prototype-manual-region" if rec["rects"] else "preserve-reviewed"
                if rec["id"] not in done:
                    frames,mask,touched=make_frames(a,rec,faces);done.add(rec["id"])
                    if touched:
                        animated+=1;pre=rec["id"]+"/";dest.writestr(pre+"skin.png",raw);dest.writestr(pre+"mask.png",png(mask))
                        for j,f in enumerate(frames[1:],1):dest.writestr(pre+f"frame{j}.png",png(f))
                        profile=dict(version=1,sourceTexture="REPLACE_FROM_GAME_LOG",model=model,sha256=sha,regions=[dict(driver="EYES",mask="mask.png",frames=["skin.png"]+[f"frame{j}.png" for j in range(1,7)],period=93,offset=int(rec["id"])%17)])
                        dest.writestr(pre+"profile.json",json.dumps(profile,indent=2))
            inventory.append(dict(index=i,name=n,sha256=sha,model=model,status=status,uv_surfaces=[dict(**f,nontransparent=sum(a.getpixel(p)[3]>0 for p in points(f))) for f in faces]))
    (out/"inventory.json").write_text(json.dumps(inventory,ensure_ascii=False),encoding="utf-8")
    report=dict(skins=len(inventory),surfaces=len(inventory)*72,unique_files=len(hashes),models=dict(models),pilot_found=len(done),animated=animated,missing=[r["id"] for r in RECIPES if r["id"] not in done])
    (out/"summary.json").write_text(json.dumps(report,indent=2),encoding="utf-8"); print(json.dumps(report))
    if report["missing"]: raise SystemExit("Some exact pilot assets were not found; no approximate substitution.")
if __name__=="__main__": main()
