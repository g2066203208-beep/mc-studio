"""Read-only connected territory candidate planning from observed JJ chunks."""
import argparse
from collections import defaultdict
from dataclasses import dataclass
import heapq
import json
import sys

DIRS = ((-1, 0), (0, -1), (0, 1), (1, 0))
MAX_CELLS = 16_384  # archive limit; nothing generates chunks
MAX_CLAIM = 512


@dataclass(frozen=True)
class Ground:
    height: int
    support: int  # validated survey count out of 25
    dry: bool
    clear: bool


@dataclass(frozen=True)
class Site:
    name: str
    x: int
    z: int
    core: int
    limit: int


def grow(terrain, sites, district):
    """Lowest-cost seeded flood, retaining connectivity; unknown and blocked remain neutral."""
    owner, heap, best = {}, [], {}
    counts = defaultdict(int)
    starts = {s.name: s for s in sites}
    if len(starts) != len(sites) or len({(s.x, s.z) for s in sites}) != len(sites):
        raise ValueError("duplicate site name or seed")
    if len(terrain) > MAX_CELLS or len(sites) > 16:
        raise ValueError("survey budget exceeded")
    for s in sites:
        if not 1 <= s.core <= s.limit <= MAX_CLAIM:
            raise ValueError("invalid site budget")

    def admissible(p, name):
        g = terrain.get(p)
        if g is None or not g.dry or not g.clear:
            return False
        return g.support >= (17 if district else 6) and (not district or district.get(p) == name)

    def push(cost, name, x, z):
        k = (name, x, z)
        if cost >= best.get(k, sys.maxsize):
            return
        best[k] = cost
        heapq.heappush(heap, (cost, name, x, z))

    for s in sites:
        if admissible((s.x,s.z), s.name) and terrain[s.x,s.z].support >= 17:
            push(0, s.name, s.x, s.z)
    while heap:
        cost, name, x, z = heapq.heappop(heap)
        if best[name,x,z] != cost or (x,z) in owner:
            continue
        s = starts[name]
        if counts[name] >= (s.core if district else s.limit):
            continue
        owner[x,z] = name
        counts[name] += 1
        g = terrain[x,z]
        for dx, dz in DIRS:
            p = (x+dx, z+dz)
            if p in owner or not admissible(p, name):
                continue
            neighbor = terrain[p]
            rise = abs(g.height-neighbor.height)
            if rise > (3 if district else 10):
                continue
            # Prefer valley and terrace connections rather than carving through ridges.
            step = 16 + rise*rise + (25-neighbor.support)
            push(cost+step, name, *p)
    return owner


def boundary(claims):
    # Each segment is a candidate chunk edge, not a boundary wall to place.
    result = defaultdict(list)
    for (x,z), name in sorted(claims.items()):
        corners = [((x,z),(x,z+1)), ((x,z),(x+1,z)),
                   ((x,z+1),(x+1,z+1)), ((x+1,z),(x+1,z+1))]
        for (dx,dz), edge in zip(DIRS, corners):
            if claims.get((x+dx,z+dz)) != name:
                result[name].append(edge)
    return result


def plan(terrain, sites):
    districts = grow(terrain, sites, None)
    cores = grow(terrain, sites, districts)
    # Treat clipped samples or mixed districts as provisional, not build locations.
    edges = boundary(districts)
    return {"survey_cells": len(terrain), "world_edits": False, "sites": [{
        "name": s.name, "anchor": [s.x,s.z],
        "district_budget": s.limit, "core_budget": s.core,
        "district": [p for p,owner in sorted(districts.items()) if owner == s.name],
        "core": [p for p,owner in sorted(cores.items()) if owner == s.name],
        "boundary_edges": edges[s.name],
    } for s in sites]}


def parse_terrain(stream):
    result = {}
    for line in stream:
        if not line.strip(): continue
        x,z,y,f = map(int,line.split())
        if not 0 <= f <= 103 or (x,z) in result:
            raise ValueError("invalid or duplicate archive row")
        result[x,z] = Ground(y, f>>2, bool(f&2), bool(f&1))
    return result


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("site", nargs="+", help="name,x,z,core_chunks,district_limit")
    args = p.parse_args()
    sites = []
    for row in args.site:
        name,*numbers = row.split(",")
        sites.append(Site(name,*map(int,numbers)))
    print(json.dumps(plan(parse_terrain(sys.stdin),sites),ensure_ascii=False))


if __name__ == "__main__":
    main()
