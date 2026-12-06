#!/usr/bin/env python3
"""Export private browser resource archives from the locked instance; do not publish these."""
import argparse, hashlib, io, json, pathlib, zipfile
p=argparse.ArgumentParser()
p.add_argument("--instance",type=pathlib.Path,required=True)
p.add_argument("--vanilla-jar",type=pathlib.Path,required=True)
p.add_argument("--out",type=pathlib.Path,required=True)
a=p.parse_args()
manifest=json.loads((pathlib.Path(__file__).resolve().parents[1]/"mod-manifest.json").read_text())
files=[a.vanilla_jar]
with zipfile.ZipFile(a.vanilla_jar) as z:
    assert json.loads(z.read("version.json"))["id"]=="1.21.1", "Wrong vanilla client version"
for entry in manifest["jars"]:
    f=a.instance/"mods"/entry["file_name"]
    if hashlib.sha256(f.read_bytes()).hexdigest()!=entry["sha256"]:
        raise SystemExit("Wrong JAR: "+str(f))
    files.append(f)
a.out.mkdir(parents=True,exist_ok=True)
def export(z,output,depth=0):
    count=0
    for i in z.infolist():
        parts=pathlib.PurePosixPath(i.filename).parts
        if i.is_dir() or len(parts)<3 or parts[0]!="assets" or ".." in parts: continue
        output.writestr(i.filename,z.read(i));count+=1
    if depth<4:
        for i in z.infolist():
            if i.filename.endswith(".jar") and any(s in i.filename.split("/") for s in ("jarjar","jars")):
                with zipfile.ZipFile(io.BytesIO(z.read(i))) as inner:
                    count+=export(inner,output,depth+1)
    return count
report=[]
for n,f in enumerate(files):
    dest=a.out/("%02d-"%n+f.stem+".zip")
    with zipfile.ZipFile(f) as z,zipfile.ZipFile(dest,"w",zipfile.ZIP_DEFLATED) as out:
        count=export(z,out)
    report.append({"source":f.name,"archive":dest.name,"asset_files":count})
(a.out/"export-report.json").write_text(json.dumps(report,indent=2))
print("Exported",len(report),"private archives. Import ZIPs locally; do not upload proprietary assets.")
