#!/usr/bin/env python3
"""Reproducible private-corpus audit. Input stays local; no PNGs are copied or uploaded."""
import argparse, collections, hashlib, io, json, zipfile
from pathlib import Path
from PIL import Image
def fingerprint(im):
    data=bytearray()
    for y in range(64):
        for x in range(64):
            r,g,b,a=im.getpixel((x,y))
            if (y<16 and x<32) or 16<=y<32 or (y>=48 and 16<=x<48):a=255
            data.extend((a,r,g,b))
    return hashlib.sha256(data).hexdigest()
def main():
    ap=argparse.ArgumentParser();ap.add_argument("archive");ap.add_argument("out");a=ap.parse_args()
    root=Path(__file__).resolve().parents[1]/"src/main/resources/assets/reme_livingskin/corpus"
    rows={}
    for name in (root/"batches.txt").read_text().splitlines():
        if not name or name.startswith("#"):continue
        for line in (root/name).read_text().splitlines():
            if not line or line.startswith("#"):continue
            i,h,m,s,defn=line.split("\t");assert (h,m) not in rows
            rows[h,m]=(int(i),s,defn)
    out=Path(a.out);out.mkdir(parents=True,exist_ok=True)
    inventory=[];seen=set();matched=set();pixels=regions=0;models=collections.Counter()
    with zipfile.ZipFile(a.archive) as z:
        for i,n in enumerate(n for n in z.namelist() if n.endswith(".png")):
            im=Image.open(io.BytesIO(z.read(n))).convert("RGBA");assert im.size==(64,64)
            h=fingerprint(im);m="slim" if n.rsplit("/",1)[-1].startswith("Alex_") else "wide";models[m]+=1;seen.add((h,m))
            row=rows.get((h,m));status="unreviewed";source=None
            if row:
                source,status,defn=row;matched.add((h,m))
                if status=="animate":
                    for region in defn.split(";"):
                        coords,pairs=region.split(":");x,y,w,height,lx,ly=map(int,coords.split(","))
                        cells=[im.getpixel((x+j%w,y+j//w)) for j in range(w*height)];lid=im.getpixel((lx,ly))
                        assert all(c[3]==255 for c in cells) and (x>=40 or lid[3]==255) and any(c!=lid for c in cells),(source,region)
                        for p in filter(None,pairs.split(",")):
                            u,v=map(int,p.split("/"));assert cells[u]!=cells[v] and cells[v][3]==255,(source,region)
                        pixels+=len(cells);regions+=1
            inventory.append(dict(index=i,fingerprint=h,model=m,status=status,source_review=source))
    report=dict(archive_sha256=hashlib.sha256(Path(a.archive).read_bytes()).hexdigest(),files=len(inventory),models=dict(models),unique_normalized_fingerprint_model=len(seen),full_uv_faces_indexed=len(inventory)*72,reviewed_rows=len(rows),matched_rows=len(matched),eye_regions=regions,marked_pixels=pixels,exact_match_counts=dict(collections.Counter(r["status"] for r in inventory)))
    (out/"inventory.json").write_text(json.dumps(inventory,indent=2));(out/"summary.json").write_text(json.dumps(report,indent=2))
    print(json.dumps(report,indent=2));assert len(matched)==len(rows)
if __name__=="__main__":main()
