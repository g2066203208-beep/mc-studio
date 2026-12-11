"""Read a UUID from explicit Anvil entity chunks without modifying the world."""
import argparse
import uuid
from pathlib import Path
from read_saved_block import read_chunk


def lookup(region_dir, target, chunks):
    result = []
    for cx, cz in chunks:
        try:
            entities = read_chunk(region_dir, cx, cz).get("Entities", [])
        except FileNotFoundError:
            continue
        except ValueError as exc:
            if not str(exc).startswith("unsaved chunk "):
                raise
            continue
        for e in entities:
            if "UUID" not in e:
                continue
            body = b"".join((part & 0xffffffff).to_bytes(4, "big") for part in e["UUID"])
            if uuid.UUID(bytes=body) == target:
                result.append(e)
    return result


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("region_dir", type=Path)
    p.add_argument("uuid", type=uuid.UUID)
    p.add_argument("--chunk", type=int, nargs=2, action="append", required=True)
    p.add_argument("--absent", action="store_true")
    p.add_argument("--type")
    p.add_argument("--mainhand")
    p.add_argument("--count", type=int)
    a = p.parse_args()
    found = lookup(a.region_dir, a.uuid, a.chunk)
    if a.absent:
        print(f"{a.uuid}: {len(found)} matching saved entities")
        raise SystemExit(bool(found))
    if len(found) != 1:
        raise SystemExit(f"expected one saved entity, found {len(found)}")
    e = found[0]
    item = (e.get("HandItems") or [{}])[0]
    print(a.uuid, e["id"], e["Pos"], item)
    if (a.type and e["id"] != a.type or a.mainhand and item.get("id") != a.mainhand
        or a.count is not None and item.get("count") != a.count):
        raise SystemExit(1)
