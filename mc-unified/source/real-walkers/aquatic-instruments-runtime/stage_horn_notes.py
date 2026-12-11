#!/usr/bin/env python3
"""Stage only verified direct Iowa French horn FF takes for a local candidate build."""
import concurrent.futures
import hashlib
import json
import pathlib
import subprocess
import sys
import tempfile
import zipfile

src, out = map(pathlib.Path, sys.argv[1:])
rows = json.loads((src / "verified.json").read_text())
notes = {int(row["midi"]): row for row in rows}
if len(rows) != len(notes) or sorted(notes) != list(range(34, 78)):
    raise SystemExit("Expected exactly 44 direct French horn notes: Bb1 through F5.")
base = out / "assets/aquaticorchestra"
db_path = base / "sounds.json"
db = json.loads(db_path.read_text())
with zipfile.ZipFile(src / "horn-ff.zip") as z:
    direct = {}
    for n, row in sorted(notes.items()):
        name = row["file"]
        if not name.startswith("Horn.ff.") or not name.endswith(".stereo.aif") or "/" in name:
            raise ValueError(f"Unexpected archive entry: {name}")
        raw = z.read(name)
        if hashlib.sha256(raw).hexdigest() != row["sha256"]:
            raise ValueError(f"Source checksum mismatch: {name}")
        direct[n] = raw
with tempfile.TemporaryDirectory(prefix="horn-local-", dir=base) as tmp:
    stage = pathlib.Path(tmp)
    def encode(item):
        n, raw = item
        p = stage / f"{n}.ogg"
        subprocess.run(["ffmpeg","-v","error","-y","-i","pipe:0","-ac","1","-ar","32000",
                        "-c:a","libvorbis","-q:a","4",str(p)], input=raw, check=True)
        subprocess.run(["ffmpeg","-nostdin","-v","error","-i",str(p),"-f","null","-"], check=True)
        return p.stat().st_size
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        sizes = list(pool.map(encode, direct.items()))
    dest = base / "sounds/notes/horn/direct"
    dest.mkdir(parents=True, exist_ok=True)
    for n in notes:
        (stage / f"{n}.ogg").replace(dest / f"{n}.ogg")
        db[f"hornnote.ff.{n}"] = {"sounds": [{"name": f"aquaticorchestra:notes/horn/direct/{n}", "stream": False}]}
    tmp_db = stage / "sounds.json"
    tmp_db.write_text(json.dumps(db, indent=2) + "\n")
    tmp_db.replace(db_path)
print(f"Horn: 44 independent direct source notes, 44 Ogg files decoded, {sum(sizes)} bytes. No neighbor-note pitch shifting.")
