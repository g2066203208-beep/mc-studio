"""Reassemble and verify Godone backup from this checkout (Python 3, no dependencies)."""
from pathlib import Path
from hashlib import sha256
from zipfile import ZipFile
import argparse, json, os, re, tempfile

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("output", nargs="?", default="Godone-source-and-assets.zip")
    args = parser.parse_args()
    base = Path(__file__).resolve().parent
    meta = json.loads((base / "manifest.json").read_text("utf-8"))
    output = Path(args.output).resolve()
    if output.exists():
        raise SystemExit(f"Will not overwrite {output}")
    whole = sha256()
    size = 0
    fd, scratch = tempfile.mkstemp(dir=output.parent, prefix=".godone-")
    try:
        with os.fdopen(fd, "wb") as f:
            for part in meta["parts"]:
                name = part["name"]
                if not re.fullmatch(r"part-\d{3}", name):
                    raise ValueError(name)
                data = (base / "parts" / name).read_bytes()
                # Git SHA-1 is only an object ID; the complete payload is validated with SHA-256 below.
                from hashlib import sha1
                if len(data) != part["bytes"] or sha1(b"blob " + str(len(data)).encode() + b"\0" + data).hexdigest() != part["git_blob_sha1"]:
                    raise ValueError(f"bad part: {name}")
                f.write(data)
                whole.update(data)
                size += len(data)
        if size != meta["bytes"] or whole.hexdigest() != meta["sha256"]:
            raise ValueError("backup archive checksum mismatch")
        with ZipFile(scratch) as z:
            if z.testzip() is not None:
                raise ValueError("bad entry CRC")
            idx = [line.split("  ",1) for line in z.read("SHA256SUMS").decode().splitlines()]
            if len(idx) != meta["verified_files"] or len(z.namelist()) != len(idx)+2:
                raise ValueError("archive entry count mismatch")
            for expected, name in idx:
                if sha256(z.read(name)).hexdigest() != expected:
                    raise ValueError(f"bad archived file: {name}")
        os.link(scratch, output)
        print(f"Verified and restored {output} ({size:,} bytes)")
    finally:
        Path(scratch).unlink(missing_ok=True)

if __name__ == "__main__":
    main()
