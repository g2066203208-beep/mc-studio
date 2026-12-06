from pathlib import Path
import gzip
import hashlib
import json
import sys
import zipfile

root = Path(__file__).resolve().parent
pack = root / "pack"
manifest = json.loads((root / "snapshot.json").read_text())
expected = ["data/aerogarage/function/bind_shop_owner.mcfunction",
            "data/aerogarage/structure/townscape_20261206.nbt",
            "pack.mcmeta"]
actual = sorted(p.relative_to(pack).as_posix() for p in pack.rglob("*") if p.is_file())
if actual != expected:
    raise SystemExit(f"Unexpected datapack contents: {actual}")
snap = (pack / expected[1]).read_bytes()
if hashlib.sha256(snap).hexdigest() != manifest["sha256"]:
    raise SystemExit("Snapshot checksum mismatch")
nbt = gzip.decompress(snap)
if not nbt.startswith(b"\x0a\x00\x00") or not all(s in nbt for s in (b"DataVersion", b"palette", b"blocks", b"entities")):
    raise SystemExit("Malformed structure NBT")
if manifest["origin"] != [16, 70, 0] or manifest["dimensions"] != [32, 16, 16]:
    raise SystemExit("Unexpected footprint")
if manifest["block_positions"] != 8192 or (manifest["merchant_entities_in_template"] != 0 or manifest["merchant_setup_count"] != 2):
    raise SystemExit("Missing positions or merchant setup")
if json.loads((pack / "pack.mcmeta").read_text())["pack"]["pack_format"] != 48:
    raise SystemExit("Unexpected pack format")
out = Path(sys.argv[1] if len(sys.argv) > 1 else "dist")
out.mkdir(parents=True, exist_ok=True)
dest = out / "AeroGarage-Townscape-20261206-datapack.zip"
with zipfile.ZipFile(dest, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for name in expected:
        entry = zipfile.ZipInfo(name, date_time=(2026, 12, 6, 0, 0, 0))
        z.writestr(entry, (pack / name).read_bytes(), compress_type=zipfile.ZIP_DEFLATED)
with zipfile.ZipFile(dest) as z:
    if z.namelist() != expected or z.testzip() is not None:
        raise SystemExit("Invalid zip")
print(f"Valid datapack: {dest}")
