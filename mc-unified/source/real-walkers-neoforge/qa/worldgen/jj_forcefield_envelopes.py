#!/usr/bin/env python3
"""Convert surveyed faction district chunks to read-only in-game forcefield edges.

Input is the sites[] output from jj_territory_growth.py. Name each approved site
by its dye-color key below. Do not assign unnamed candidates automatically.
The negative side of a vertical line is west, of a horizontal line is north.
"""
import argparse
from collections import defaultdict, deque
import json
from pathlib import Path
import sys

PALETTE = {
    "white": 0xF9FFFE, "blue": 0x4059E6, "orange": 0xF9801D,
    "cyan": 0x169C9C, "yellow": 0xFED83D, "gray": 0x5C6469,
    "light_blue": 0x3AB3DA, "pink": 0xF38BAA, "magenta": 0xC74EBD,
    "brown": 0x835432, "lime": 0x80C71F, "green": 0x5E7C16,
    "red": 0xD63232, "purple": 0x8932B8, "black": 0x17131E,
    "light_gray": 0xADAD9F,
}
DIRS = ((-1, 0), (0, -1), (0, 1), (1, 0))
MAX_WORLD_CHUNK = 1_875_000
MAX_SCAN_CELLS = 1_000_000


def neighbors(cell):
    x,z=cell
    return [(x+dx,z+dz) for dx,dz in DIRS]


def components(cells):
    remaining = set(cells)
    while remaining:
        start = min(remaining)
        remaining.remove(start)
        reachable = {start}
        queue = deque([start])
        while queue:
            for p in neighbors(queue.popleft()):
                if p in remaining:
                    remaining.remove(p)
                    reachable.add(p)
                    queue.append(p)
        yield reachable


def outside(cells):
    left = min(x for x,z in cells)-1
    right = max(x for x,z in cells)+1
    north = min(z for x,z in cells)-1
    south = max(z for x,z in cells)+1
    if (right-left+1)*(south-north+1)>MAX_SCAN_CELLS:
        raise ValueError("component bounds exceed exterior flood budget")
    visited = {(left,north)}
    queue = deque(visited)
    while queue:
        for x,z in neighbors(queue.popleft()):
            p=(x,z)
            if left<=x<=right and north<=z<=south and p not in cells and p not in visited:
                queue.append(p)
                visited.add(p)
    return visited


def pieces(cell):
    x,z = cell
    return (((x,z),(x,z+1),1), ((x,z),(x+1,z),1),
            ((x,z+1),(x+1,z+1),0), ((x+1,z),(x+1,z+1),0))


def compile_envelopes(sites):
    owners = {}
    districts = defaultdict(set)
    for site in sites:
        name = site["name"]
        if name not in PALETTE:
            raise ValueError(f"no faction color assigned: {name}")
        for x,z in site["district"]:
            if type(x) is not int or type(z) is not int or max(abs(x),abs(z))>=MAX_WORLD_CHUNK:
                raise ValueError(f"invalid chunk coordinate: {(x,z)}")
            old = owners.setdefault((x,z),name)
            if old != name:
                raise ValueError(f"chunk {(x,z)} claimed by both {old} and {name}")
            districts[name].add((x,z))

    edges = {}
    for name,cells in districts.items():
        for island in components(cells):
            exterior = outside(island)
            for cell in island:
                for adj,(a,b,side) in zip(neighbors(cell),pieces(cell)):
                    if adj not in exterior or owners.get(adj)==name:
                        continue
                    adjacent = owners.get(adj)
                    colors = [None,None]
                    colors[side] = PALETTE[name]
                    colors[1-side] = PALETTE[adjacent] if adjacent else PALETTE[name]
                    edges[(a,b)] = colors
    for (a,b),(negative,positive) in sorted(edges.items()):
        yield (*[v*16 for p in (a,b) for v in p],negative,positive)


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("territory", type=Path)
    args=p.parse_args()
    try:
        for x,z,a,b,negative,positive in compile_envelopes(json.loads(args.territory.read_text())["sites"]):
            print(f"{x} {z} {a} {b} {negative:06X} {positive:06X}")
    except (KeyError, TypeError, ValueError) as exc:
        print(f"Invalid territory plan: {exc}",file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
