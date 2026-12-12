#!/usr/bin/env python3
"""Read saved Anvil chunk status without opening a world or requesting generation."""
import argparse
from collections import Counter
from functools import lru_cache
import gzip
import json
from pathlib import Path
import struct
import zlib


def root_fields(raw):
    """Read only the root xPos, zPos and Status, skipping unrelated NBT tags."""
    at = 0

    def take(size):
        nonlocal at
        if size < 0 or at + size > len(raw):
            raise ValueError("truncated NBT")
        start, at = at, at + size
        return raw[start:at]

    def number(code):
        return struct.unpack(">" + code, take(struct.calcsize(code)))[0]

    def string():
        return take(number("H")).decode("utf-8", errors="replace")

    def skip(tag, depth=0):
        if depth > 128:
            raise ValueError("excessive NBT nesting")
        if 1 <= tag <= 6:
            take((1, 2, 4, 8, 4, 8)[tag - 1])
        elif tag in (7, 11, 12):
            take(number("i") * {7: 1, 11: 4, 12: 8}[tag])
        elif tag == 8:
            take(number("H"))
        elif tag == 9:
            item, count = number("B"), number("i")
            if count <= 0:
                return
            if item == 0:
                raise ValueError("invalid list type")
            if 1 <= item <= 6:
                take(count * (1, 2, 4, 8, 4, 8)[item - 1])
            else:
                for _ in range(count):
                    skip(item, depth + 1)
        elif tag == 10:
            while (child := number("B")) != 0:
                take(number("H"))
                skip(child, depth + 1)
        else:
            raise ValueError("unsupported NBT tag")

    if number("B") != 10:
        raise ValueError("missing root compound")
    string()
    result = {}
    while (tag := number("B")) != 0:
        name = string()
        if name in ("xPos", "zPos") and tag == 3:
            result[name] = number("i")
        elif name == "Status" and tag == 8:
            result[name] = string()
        else:
            skip(tag)
        if len(result) == 3:
            return result
    raise ValueError("missing chunk fields")


def audit(region, cx, cz, radius, near):
    @lru_cache(maxsize=64)
    def header(rx, rz):
        path = region / f"r.{rx}.{rz}.mca"
        if not path.exists():
            return path, b""
        with path.open("rb") as stream:
            return path, stream.read(4096)

    def status_at(x, z):
        path, table = header(x // 32, z // 32)
        start = 4 * (x % 32 + 32 * (z % 32))
        off = int.from_bytes(table[start:start + 4], "big") >> 8
        if not off:
            return "absent"
        try:
            with path.open("rb") as stream:
                stream.seek(off * 4096)
                size, codec = struct.unpack(">IB", stream.read(5))
                if codec & 128:
                    raw = (region / f"c.{x}.{z}.mcc").read_bytes()
                    codec &= 127
                else:
                    if not 1 < size <= 2**24:
                        raise ValueError("invalid chunk length")
                    raw = stream.read(size - 1)
                    if len(raw) != size - 1:
                        raise ValueError("short read")
            if codec not in (1, 2, 3):
                return f"unsupported_codec_{codec}"
            raw = {1: gzip.decompress, 2: zlib.decompress, 3: lambda d: d}[codec](raw)
            fields = root_fields(raw)
            if (fields["xPos"], fields["zPos"]) != (x, z):
                return "wrong_coordinates"
            return fields["Status"].removeprefix("minecraft:")
        except (OSError, ValueError, struct.error, EOFError, zlib.error):
            return "unreadable"

    all_counts, far_counts, details = Counter(), Counter(), {}
    for dx in range(-radius, radius + 1):
        for dz in range(-radius, radius + 1):
            dist2 = dx * dx + dz * dz
            if dist2 > radius * radius:
                continue
            x, z = cx + dx, cz + dz
            status = status_at(x, z)
            all_counts[status] += 1
            if dist2 > near * near:
                far_counts[status] += 1
            details[f"{x},{z}"] = status
    return dict(center_chunk=[cx, cz], radius=radius, total=len(details),
                counts=all_counts, outside_near_circle=far_counts, near_radius=near), details


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("region", type=Path)
    cli.add_argument("center_x", type=int)
    cli.add_argument("center_z", type=int)
    cli.add_argument("radius", type=int)
    cli.add_argument("--near-radius", type=int, default=6)
    cli.add_argument("--detail", type=Path)
    args = cli.parse_args()
    if not 0 <= args.near_radius <= args.radius <= 512:
        cli.error("require 0 <= near-radius <= radius <= 512")
    summary, details = audit(args.region, args.center_x, args.center_z, args.radius,
                             args.near_radius)
    if args.detail:
        with args.detail.open("x", encoding="utf-8") as out:
            out.write(json.dumps(details, sort_keys=True) + "\n")
    print(json.dumps(summary, sort_keys=True))


if __name__ == "__main__":
    main()
