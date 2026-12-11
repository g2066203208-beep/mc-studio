"""Read a block directly from an existing Minecraft 1.21 Anvil save, without writing."""
import argparse
import gzip
import io
import struct
import zlib
from pathlib import Path


def exact(f, n):
    data = f.read(n)
    if len(data) != n:
        raise ValueError("truncated region/NBT")
    return data


def num(f, fmt):
    return struct.unpack(">" + fmt, exact(f, struct.calcsize(">" + fmt)))[0]


def utf(f):
    return exact(f, num(f, "H")).decode("utf-8", errors="replace")


def tag(f, kind, depth=0):
    if depth > 64:
        raise ValueError("NBT depth exceeded")
    if 1 <= kind <= 6:
        return num(f, "bhiqfd"[kind - 1])
    if kind == 8:
        return utf(f)
    if kind == 10:
        result = {}
        while nested := num(f, "B"):
            key = utf(f)
            result[key] = tag(f, nested, depth + 1)
        return result
    if kind == 9:
        nested, n = num(f, "B"), num(f, "i")
        if not 0 <= n <= 2_000_000:
            raise ValueError("invalid list size")
        return [tag(f, nested, depth + 1) for _ in range(n)]
    if kind in (7, 11, 12):
        n = num(f, "i")
        if not 0 <= n <= 2_000_000:
            raise ValueError("invalid array size")
        if kind == 7:
            return exact(f, n)
        size, fmt = (4, "i") if kind == 11 else (8, "q")
        return struct.unpack(f">{n}{fmt}", exact(f, n * size))
    raise ValueError(f"unsupported NBT type {kind}")


def read_chunk(region_dir, cx, cz):
    region = region_dir / f"r.{cx//32}.{cz//32}.mca"
    with region.open("rb") as f:
        f.seek(4 * ((cx & 31) + (cz & 31) * 32))
        loc = num(f, "I")
        if not loc:
            raise ValueError(f"unsaved chunk {cx},{cz}")
        f.seek((loc >> 8) * 4096)
        n, mode = num(f, "I"), num(f, "B")
        if not 1 <= n <= (loc & 255)*4096:
            raise ValueError("invalid compressed chunk length")
        decoder = {1:gzip.decompress, 2:zlib.decompress, 3:lambda b:b}.get(mode)
        if decoder is None:
            raise ValueError(f"unsupported region encoding {mode}")
        stream = io.BytesIO(decoder(exact(f, n - 1)))
    kind = num(stream, "B")
    if kind != 10:
        raise ValueError("chunk root is not compound")
    utf(stream)
    return tag(stream, kind)


def saved_block(region_dir, x, y, z):
    chunk = read_chunk(region_dir, x // 16, z // 16)
    section = next((s for s in chunk["sections"] if s["Y"] == y // 16), None)
    if section is None or "block_states" not in section:
        return "minecraft:air"
    states = section["block_states"]
    palette = states["palette"]
    if len(palette) == 1:
        return palette[0]["Name"]
    idx = ((y & 15) << 8) | ((z & 15) << 4) | (x & 15)
    bits = max(4, (len(palette) - 1).bit_length())
    word, pos = divmod(idx, 64 // bits)
    return palette[(states["data"][word] >> (pos * bits)) & ((1 << bits) - 1)]["Name"]


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("region_dir", type=Path)
    cli.add_argument("xyz", nargs=3, type=int)
    cli.add_argument("--expect")
    args = cli.parse_args()
    found = saved_block(args.region_dir, *args.xyz)
    print(*args.xyz, found)
    if args.expect is not None and found != args.expect:
        raise SystemExit(1)
