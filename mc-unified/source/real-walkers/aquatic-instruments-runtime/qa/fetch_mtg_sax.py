#!/usr/bin/env python3
"""Fetch just the pinned MTG Solo Sax blobs needed by stage_sax_notes.py."""
from argparse import ArgumentParser
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha1
import json
from pathlib import Path
import re
import tempfile
from urllib.parse import quote
from urllib.request import urlopen

AUDIT = Path(__file__).resolve().parents[1]/"sax-sources/mtg-source-audit.json"
REVISION = "b494d256549b3d088fdec176ce82867f8a1f58b2"
LAYERS = {"alt":("p","f"),"sop":("p","f"),"ten":("p","f"),"bar":("m","f")}
ROOT = "https://raw.githubusercontent.com/sfzinstruments/MTG.SoloSax"
PREFIX = quote("MTG Solo Saxophones/Samples",safe="/")

def valid(data, row):
    return (len(data)==row["bytes"] and data.startswith(b"fLaC")
            and sha1(f"blob {len(data)}\0".encode()+data).hexdigest()==row["sha"])

def main():
    args=ArgumentParser(description=__doc__)
    args.add_argument("out",type=Path,help="private download directory")
    out=args.parse_args().out
    manifest=json.loads(AUDIT.read_text(encoding="utf-8"))
    if manifest["tree"]!=REVISION:
        raise ValueError("unexpected upstream revision")
    hits=[h for g in manifest["groups"] if g["layer"] in LAYERS[g["instrument"]] for h in g["hits"]]
    if len(hits)!=266 or len({h["file"] for h in hits})!=266:
        raise ValueError("incorrect manifest inventory")
    if any(not re.fullmatch(r"(alt|sop|ten|bar)_[fmp]_\d+\.flac",h["file"])
            or not 0<h["bytes"]<20_000_000 for h in hits):
        raise ValueError("unsafe manifest entry")
    out.mkdir(exist_ok=True,parents=True)

    def fetch(row):
        dest=out/row["file"]
        if dest.is_file() and valid(dest.read_bytes(),row):
            return
        url=f'{ROOT}/{REVISION}/{PREFIX}/{quote(row["file"])}'
        err=None
        for _ in range(3):
            try:
                with urlopen(url,timeout=18) as response:
                    data=response.read(row["bytes"]+1)
                if not valid(data,row):
                    raise ValueError(f"{row['file']}: upstream content or hash mismatch")
                with tempfile.NamedTemporaryFile(dir=out,delete=False) as writer:
                    writer.write(data)
                Path(writer.name).replace(dest)
                return
            except OSError as error:
                err=error
        raise err

    with ThreadPoolExecutor(max_workers=8) as pool:
        for _ in pool.map(fetch,hits):
            pass
    (out/AUDIT.name).write_bytes(AUDIT.read_bytes())
    print(f"{len(hits)} pinned FLAC blobs verified")

if __name__=="__main__":
    main()
