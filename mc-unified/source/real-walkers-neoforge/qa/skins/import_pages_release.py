#!/usr/bin/env python3
"""Import a SHA-pinned first-party Living Skin Pages release into a local Godone staging tree."""
from hashlib import file_digest
from io import BytesIO
import argparse
import json
from pathlib import Path
import tarfile
import tempfile
from zipfile import ZipFile

import numpy as np
from PIL import Image
from intake import require, sha

ARCHIVE_SHA256 = "e179328080324f39aa77d02b2a9e5236b571090c15e462a22a53606f939b38db"
PREFIX = "./living-skin/data/corpus-v1/"
PIN_2861 = "03728425a1b2cdbdfe7cb992d4cca664a680ddc0ddf2487960a14e9d04369cd2"


def exact_rows(raw, header, columns):
    lines = raw.decode("utf-8").splitlines()
    require(lines[0] == header, "Unexpected source TSV schema")
    data = {}
    for line in lines[1:]:
        row = line.split("\t")
        require(len(row) == columns and row[0].isascii() and row[0].isdecimal()
                and row[0] not in data, "Malformed or duplicate TSV entry")
        data[row[0]] = row[1:]
    return data


def rgba(data, dimensions):
    with Image.open(BytesIO(data)) as img:
        require(img.format == "PNG" and img.size == dimensions
                and getattr(img, "n_frames", 1) == 1, "Invalid source PNG")
        return np.asarray(img.convert("RGBA"))


def patch_positions(regions):
    rects = [tuple(map(int, r.split(","))) for r in regions.split(";")]
    occupied = set()
    require(1 <= len(rects) <= 8, "Invalid native patch count")
    for x, y, w, h in rects:
        require(0 <= x < x+w <= 64 and 0 <= y < y+h <= 64 and 1 <= w <= 16
                and 1 <= h <= 16, "Invalid eye UV")
        inside = {(u, v) for u in range(x, x+w) for v in range(y, y+h)}
        require(not inside & occupied, "Overlapping eye UV")
        occupied |= inside
    return rects


def choose_frames(samples):
    """Monotone 240@60Hz -> 80@20Hz; preserve largest temporal patch changes."""
    signed = samples.astype(np.int16)
    indexes = [0]
    while len(indexes) < 12:
        reference = np.asarray([max(k for k in indexes if k <= t) for t in range(80)])
        errors = np.abs(signed - signed[reference]).sum(axis=1)
        t = int(errors.argmax())
        if errors[t] == 0:
            break
        indexes.append(t)
        indexes.sort()
    return [(i*3, end-i) for i, end in zip(indexes, indexes[1:]+[80])]


def process(read, skin_id, model, status, regions, pupil):
    skin_bytes = read(f"skin/{skin_id}.png")
    base = rgba(skin_bytes, (64,64))
    digest = sha(base.tobytes())
    patches = []
    rects = patch_positions(regions)
    base_large = np.repeat(np.repeat(base, 4, axis=0), 4, axis=1)
    if status.startswith("reviewed:pupilless:"):
        require(pupil is not None and pupil[0] == digest and pupil[1] == "blink"
                and pupil[2] == regions, "Missing exact signed-off pupil-free record")
    if skin_id == "2861":
        require(model == "wide" and digest == PIN_2861 and
                status == "reviewed:pupilless:2861" and rects == [(9,12,2,1),(13,12,2,1)],
                "Protected #2861 shape or identity mismatch")
    for j, (x,y,w,h) in enumerate(rects):
        x,y,w,h = x*4,y*4,w*4,h*4
        data = read(f"patch/{skin_id}/{j}.png")
        sheet = rgba(data,(w*15,h*16))
        frames = sheet.reshape(16,h,15,w,4).transpose(0,2,1,3,4).reshape(240,h,w,4)
        original = base_large[y:y+h,x:x+w]
        require(np.all(frames[...,3] == original[...,3]), "Native patch changes alpha")
        require(np.any(frames[1:] != frames[0]), "Constant native eye animation")
        if status.startswith("reviewed:pupilless:"):
            require(np.array_equal(frames[0],original) and np.array_equal(frames[-1],original),
                    "Pupil-free blink violates neutral restoration")
            # The production upstream apertures have fixed source lid coordinates.
            lid = base[10,9 if j == 0 else 13] if skin_id == "2861" else base[12,11 if j == 0 else 12]
            lower = np.minimum(original, lid)
            upper = np.maximum(original, lid)
            require(np.all(frames >= lower) and np.all(frames <= upper)
                    and any(np.all(f == lid) for f in frames),
                    "Pupil-free source patch violates original-white / lid blend bounds")
        patches.append((x,y,w,h,frames,sha(data),sha(sheet.tobytes())))
    plans = choose_frames(np.concatenate([p[4][::3].reshape(80,-1) for p in patches], axis=1))
    require(len(plans) > 1, "No retained 20Hz motion")
    return digest, skin_bytes, base_large, patches, plans


def run(archive, destination):
    require(not destination.exists(), "Use a new staging directory")
    with archive.open("rb") as f:
        require(file_digest(f,"sha256").hexdigest() == ARCHIVE_SHA256, "Published artifact SHA256 mismatch")
    with (ZipFile(archive) as z, z.open("artifact.tar") as source,
          tempfile.TemporaryDirectory(dir=destination.parent, prefix=".corpus-") as scratch):
        root = Path(scratch)
        tar = root/"artifact.tar"
        import shutil
        with tar.open("wb") as f:
            shutil.copyfileobj(source, f)
        with tarfile.open(tar) as t:
            def read(path):
                entry = t.getmember(PREFIX+path)
                require(entry.isfile() and entry.size <= 3_000_000, "Unexpected artifact member size or type")
                with t.extractfile(entry) as f:
                    return f.read()
            ready = exact_rows(read("animated-ready.tsv"), "id\tregions\tstatus", 3)
            manifest = exact_rows(read("manifest.tsv"), "LS-CORPUS-1\t60\t240\t15\t4", 4)
            pupil = exact_rows(read("pupilless-decisions.tsv"), "id\trgba_sha256\tdecision\tregions\treason", 5)
            require(len(manifest) == 2985 and len(ready) == 298 and "2861" in ready, "Published source coverage mismatch")
            stage = root/"stage"
            skins = stage/"assets/realwalkers/textures/entity/npc_pool"
            metadata = stage/"assets/realwalkers/npc_pool"
            data_dir = stage/"data"
            for d in (skins,metadata,data_dir): d.mkdir(parents=True)
            receipts, omissions, catalog, seen = [], [], [], {}
            # Process human-reviewed pupil-free records before generic corpus variants.
            sort = sorted(ready, key=lambda id: (id != "2861",not ready[id][1].startswith("reviewed:"),int(id)))
            for id in sort:
                model, status, regions = manifest[id]
                require(model in ("wide","slim") and [str(len(regions.split(";"))), status] == ready[id],
                        f"Ready row disagrees with manifest: {id}")
                try:
                    digest, skin_bytes, base, patches, plans = process(read,id,model,status,regions,pupil.get(id))
                except (ValueError, KeyError) as exc:
                    if id == "2861": raise
                    omissions.append({"id":id,"reason":str(exc)})
                    continue
                if digest in seen:
                    omissions.append({"id":id,"reason":"exact RGBA duplicate","same_as":seen[digest]})
                    continue
                seen[digest]=id
                (skins/f"{digest}.png").write_bytes(skin_bytes)
                entry=skins/digest
                entry.mkdir()
                render_digests=[]
                for i,(frame,ticks) in enumerate(plans):
                    out=base.copy()
                    for x,y,w,h,native,*_ in patches:
                        out[y:y+h,x:x+w]=native[frame]
                    Image.fromarray(out,"RGBA").save(entry/f"{i}.png")
                    render_digests.append(sha(out.tobytes()))
                (metadata/f"{digest}.json").write_text(json.dumps({"frames":[ticks for _,ticks in plans]})+"\n")
                catalog.append(f"{digest}\t{model}\tawaiting-live-npc-verification")
                receipts.append({"id":id,"model":model,"site_status":status,"source_rgba_sha256":digest,
                    "source_png_sha256":sha(skin_bytes),"patch_png_sha256":[p[5] for p in patches],
                    "patch_rgba_sha256":[p[6] for p in patches],"source_frames_and_ticks":plans,
                    "emitted_frame_rgba_sha256":render_digests})
            (data_dir/"godone-qualified-npc-skins.staging.tsv").write_text("\n".join(catalog)+"\n")
            (data_dir/"godone-source-reviewed-npc-skins.tsv").write_text(
                "\n".join(row.replace("awaiting-live-npc-verification","source-reviewed") for row in catalog)+"\n")
            (stage/"pack.mcmeta").write_text(json.dumps({"pack": {"pack_format": 34,
                "description": "Godone NPC eyes: source-reviewed Living Skin profiles"}})+"\n")
            receipt={"github_actions_run":49087998402,"github_artifact_id":16665378206,
                "github_artifact_sha256":ARCHIVE_SHA256,"published_ready":len(ready),
                "staged_unique":len(receipts),"pupil_free_staged":sum(r["site_status"].startswith("reviewed:pupilless:") for r in receipts),
                "omissions":omissions,"profiles":receipts,"live_verified":False}
            (stage/"receipt.json").write_text(json.dumps(receipt,indent=2)+"\n")
            stage.rename(destination)
            print(json.dumps({k:v for k,v in receipt.items() if k!="profiles"},ensure_ascii=False))


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pages_artifact",type=Path)
    parser.add_argument("destination",type=Path)
    args=parser.parse_args()
    run(args.pages_artifact,args.destination)
