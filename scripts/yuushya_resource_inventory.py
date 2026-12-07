#!/usr/bin/env python3
"""Hash-locked Yuushya resource inventory. Resource IDs are NOT native registry IDs."""
import argparse, collections, hashlib, json, math, pathlib, urllib.request, zipfile

def dump(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, sort_keys=True, indent=2) + "\n", encoding="utf-8")

def rid(s, default="minecraft"):
    return s if ":" in s else default+":"+s

def bounds(points):
    if not points: return None
    lo=[min(p[i] for p in points) for i in range(3)]
    hi=[max(p[i] for p in points) for i in range(3)]
    return {"min":[x/16 for x in lo],"max":[x/16 for x in hi],
            "size_blocks":[(hi[i]-lo[i])/16 for i in range(3)],
            "size_model_units":[hi[i]-lo[i] for i in range(3)]}

def rotate(p, axis, degrees, origin):
    i,j={"x":(1,2),"y":(2,0),"z":(0,1)}[axis]
    r=list(p); a,b=p[i]-origin[i],p[j]-origin[j]
    c,s=math.cos(math.radians(degrees)),math.sin(math.radians(degrees))
    r[i]=origin[i]+a*c-b*s; r[j]=origin[j]+a*s+b*c
    return r

def corners(e):
    lo,hi=e["from"],e["to"]
    r=e.get("rotation")
    points=[]
    for x in [lo[0],hi[0]]:
        for y in [lo[1],hi[1]]:
            for z in [lo[2],hi[2]]:
                p=[x,y,z]
                if r:
                    origin=r["origin"]; axis=r["axis"]; angle=r["angle"]
                    p=rotate(p,axis,angle,origin)
                    if r.get("rescale"):
                        scale=1/math.cos(math.radians(angle))
                        for j in range(3):
                            if j!="xyz".index(axis): p[j]=origin[j]+(p[j]-origin[j])*scale
                points.append(p)
    return points

def scan(z):
    names=set(z.namelist())
    def read(p): return json.loads(z.read(p))
    langs={lang:read("assets/yuushya/lang/"+lang+".json") if "assets/yuushya/lang/"+lang+".json" in names else {} for lang in ("zh_cn","en_us")}
    def resolve(model, trail=()):
        if model in trail: raise ValueError("parent cycle "+model)
        ns,key=rid(model).split(":",1)
        path=f"assets/{ns}/models/{key}.json"
        if path not in names: raise ValueError("external or absent model "+model)
        data=read(path)
        if data.get("loader"): raise ValueError("custom model loader "+str(data["loader"]))
        if "elements" in data: return [p for e in data["elements"] for p in corners(e)]
        if data.get("parent"): return resolve(rid(data["parent"]),trail+(model,))
        raise ValueError("no explicit geometry "+model)
    def entry_bounds(entry):
        try:
            points=resolve(rid(entry["model"]))
            # Minecraft blockstate rotations are clockwise as viewed along positive axes.
            # Native baked quads remain authoritative; these are resource estimates.
            points=[rotate(rotate(p,"x",-entry.get("x",0),[8,8,8]),"y",-entry.get("y",0),[8,8,8]) for p in points]
            return {"model":entry["model"],"x":entry.get("x",0),"y":entry.get("y",0),"weight":entry.get("weight",1),
                    "status":"resource_geometry_estimate","bounds":bounds(points)},points
        except (ValueError,KeyError,TypeError,ZeroDivisionError) as exc:
            return {"model":entry.get("model"),"status":"unknown","reason":str(exc)},[]
    records=[]
    base="assets/yuushya/blockstates/"
    for path in sorted(p for p in names if p.startswith(base) and p.endswith(".json")):
        key=path[len(base):-5]; data=read(path); all_points=[]; groups=[]
        for selector,entries in data.get("variants",{}).items():
            groups.append(("variant",selector,entries))
        for part in data.get("multipart",[]):
            groups.append(("multipart",part.get("when"),part["apply"]))
        result=[]
        for kind,selector,entries in groups:
            options=[]
            for e in entries if isinstance(entries,list) else [entries]:
                row,p=entry_bounds(e);options.append(row);all_points.extend(p)
            result.append({"kind":kind,"selector":selector,"models":options})
        trans="block.yuushya."+key.replace("/",".")
        unresolved=sum(e["status"]=="unknown" for g in result for e in g["models"])
        records.append({"id":"yuushya:"+key,"record_kind":"blockstate_resource","source":path,
                        "names":{l:v.get(trans) for l,v in langs.items()},"translation_key":trans,
                        "resource_selectors":result,"observed_resource_envelope":bounds(all_points),
                        "unresolved_model_options":unresolved,"native_registration":"unknown",
                        "collision":None,"outline":None,"support":None,"usage":None,
                        "usage_status":"needs_evidence","global_maximum_status":"not_proven"})
    items=[]
    base="assets/yuushya/models/item/"
    for path in sorted(p for p in names if p.startswith(base) and p.endswith(".json")):
        key=path[len(base):-5]; trans="item.yuushya."+key.replace("/",".")
        model,p=entry_bounds({"model":"yuushya:item/"+key})
        items.append({"id":"yuushya:"+key,"record_kind":"item_model_resource","source":path,
                      "names":{l:v.get(trans) or v.get(trans.replace("item.","block.",1)) for l,v in langs.items()},
                      "model":model,"native_registration":"unknown","usage":None,"usage_status":"needs_evidence"})
    return records,items

def main():
    p=argparse.ArgumentParser();p.add_argument("--jar",type=pathlib.Path);p.add_argument("--out",type=pathlib.Path,required=True)
    a=p.parse_args()
    lock=json.loads(pathlib.Path("viewer/aero-world/pack-lock.json").read_text())
    entry=next(x for x in lock["jars"] if "yuushya" in x["mods"])
    if a.jar: raw=a.jar.read_bytes()
    else:
        with urllib.request.urlopen(urllib.request.Request(entry["url"],headers={"User-Agent":"MC-Studio/yuushya-knowledge"}),timeout=120) as res: raw=res.read()
    if hashlib.sha256(raw).hexdigest()!=entry["sha256"] or len(raw)!=entry["size"]: raise ValueError("Pinned jar hash/size mismatch")
    import io
    with zipfile.ZipFile(io.BytesIO(raw)) as z: blocks,items=scan(z)
    a.out.mkdir(parents=True,exist_ok=True)
    for name,rows in [("blocks",blocks),("items",items)]:
        with (a.out/(name+".jsonl")).open("w",encoding="utf-8") as f:
            for r in rows:f.write(json.dumps(r,ensure_ascii=False,sort_keys=True,separators=(",",":"))+"\n")
    summary={"source_jar":entry["name"],"sha256":entry["sha256"],"resource_blockstate_count":len(blocks),
             "resource_item_model_count":len(items),"native_block_count":None,"native_item_count":None,
             "resource_blocks_with_some_geometry":sum(r["observed_resource_envelope"] is not None for r in blocks),
             "resource_blocks_with_unresolved_models":sum(r["unresolved_model_options"]>0 for r in blocks),
             "usage_verified":0,"native_collision_verified":0,
             "limitations":["resource inventory is not registry","custom/external/inherited models may be unresolved",
                            "resource rotation is an estimate; native baked geometry is authoritative",
                            "no collision inferred from model","usage requires evidence"]}
    dump(a.out/"coverage.json",summary);print(json.dumps(summary,ensure_ascii=False))
if __name__=="__main__":main()
