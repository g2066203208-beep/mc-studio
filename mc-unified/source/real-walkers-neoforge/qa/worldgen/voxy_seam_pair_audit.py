#!/usr/bin/env python3
"""Select valid clear controls for captured native Voxy seam depth, offline."""
import argparse
from datetime import datetime
import json
import math
from pathlib import Path
from statistics import median

from voxy_seam_depth_edges import compare_clear

# Bound offline inputs to the capture's usual 16 files and file size class.
MAX_BYTES = 4_000_000
PROJECTION_KEYS = ('width', 'height', 'origin', 'section', 'inverseMvp')


def timestamp(shot):
    return datetime.fromisoformat(shot['utc'].replace('Z', '+00:00'))


def valid(z):
    return isinstance(z, (float, int)) and not isinstance(z, bool) and 0 < z < 1


def validate(shot):
    vectors = [shot['origin'], shot['section'], *shot['inverseMvp']]
    if [len(a) for a in vectors] != [2, 3, 4, 4, 4, 4]:
        raise ValueError('wrong projection dimensions')
    if not all(math.isfinite(v) for a in vectors for v in a):
        raise ValueError('nonfinite projection')
    h, w = len(shot['depth']), len(shot['depth'][0])
    if not (0 < h <= 180 and 0 < w <= 296):
        raise ValueError('depth is not a bounded capture')
    ox, oy = shot['origin']
    if not (0 <= ox <= shot['width'] - w and 0 <= oy <= shot['height'] - h):
        raise ValueError('crop is outside its viewport')
    for k in ('depth', 'mainDepth', 'hole'):
        if len(shot[k]) != h or any(len(r) != w for r in shot[k]):
            raise ValueError('unaligned capture grids')
    for y in range(h):
        for x in range(w):
            a, b, hole = (shot[k][y][x] for k in ('depth', 'mainDepth', 'hole'))
            if not all(math.isfinite(z) and 0 <= z <= 1 for z in (a, b)):
                raise ValueError('invalid depth')
            if type(hole) is not bool or (hole and (valid(a) or valid(b))):
                raise ValueError('a hole must have neither native nor final depth')
    if sum(sum(r) for r in shot['hole']) != shot['blue']:
        raise ValueError('hole counter does not match mask')
    timestamp(shot)
    return h, w


def audit(shots):
    if len(shots) > 16:
        raise ValueError('analyze one capture run at a time (at most 16 files)')
    shots = sorted(shots, key=timestamp)
    shapes = [validate(shot) for shot in shots]
    # IDs reset with viewport/client recreation. Do not silently bridge resets
    # or mix multiple capture runs, even if coordinates happen to match.
    if any(b['serial'] != a['serial'] + 1 or b['frame'] <= a['frame']
           or timestamp(b) <= timestamp(a) for a, b in zip(shots, shots[1:])):
        raise ValueError('use one continuous run with strictly increasing frame IDs')
    pairs = []
    for i, seam in enumerate(shots):
        if seam['blue'] == 0:
            continue
        options = [(abs(s['frame'] - seam['frame']), j, s)
                   for j, s in enumerate(shots)
                   if s['blue'] == 0 and shapes[j] == shapes[i]
                   and all(s[k] == seam[k] for k in PROJECTION_KEYS)]
        if not options:
            pairs.append(dict(seamFrame=seam['frame'], clearFrame=None))
            continue
        gap, _, clear = min(options)
        h, w = shapes[i]
        footprint = [(y, x) for y in range(h) for x in range(w) if seam['hole'][y][x]]

        def dual_count(candidate):
            return sum(valid(candidate['depth'][y][x]) and valid(candidate['mainDepth'][y][x])
                       for y, x in footprint)

        # A clear-colored frame can still have no restored geometry in this
        # footprint. Preserve the closest temporal control, but also identify
        # the compatible control that actually recovers the most dual depth.
        nearest_count = dual_count(clear)
        best_gap, _, best = min(options, key=lambda opt: (-dual_count(opt[2]), opt[0], opt[1]))
        pair = compare_control(seam, clear, gap, h, w, footprint)
        best_count = dual_count(best)
        pair['bestDualDepthControl'] = (compare_control(seam, best, best_gap, h, w, footprint)
                                       if best_count > nearest_count else None)
        pairs.append(pair)
    return dict(captures=len(shots), matched=sum(p['clearFrame'] is not None for p in pairs),
                immediate=sum(p.get('immediate', False) for p in pairs), pairs=pairs)



def compare_control(seam, clear, gap, h, w, footprint):
    counts = dict(both=0, nativeOnly=0, finalOnly=0, neither=0)
    # Require both buffers for a visible point (not necessarily the same
    # underlying surface). Neither this nor nearest-frame evidence proves a
    # particular mesh owned the recovered pixel.
    confirmed = [[1.0] * w for _ in range(h)]
    for y, x in footprint:
        a, b = (clear[k][y][x] for k in ('depth', 'mainDepth'))
        n, f = valid(a), valid(b)
        counts['both' if n and f else 'nativeOnly' if n else 'finalOnly' if f else 'neither'] += 1
        if n and f:
            confirmed[y][x] = a
    control = compare_clear(seam, {**clear, 'depth': confirmed})
    pts = [v['xyz'] for v in control['points']]
    return dict(seamFrame=seam['frame'], clearFrame=clear['frame'],
                frameGap=gap, immediate=(gap == 1),
                clearOffsetMs=round((timestamp(clear) - timestamp(seam)).total_seconds() * 1000),
                controlPixels=counts, sampledPixels=len(pts),
                medianWorld=[median(axis) for axis in zip(*pts)] if pts else None,
                points=control['points'])


def selftest():
    ref = dict(width=8, height=4, origin=[0, 0], section=[-2, 3, -1],
               inverseMvp=[[int(i == j) for i in range(4)] for j in range(4)])
    seam = dict(**ref, depth=[[1.0]*4], mainDepth=[[1.0]*4], hole=[[True]*4],
                blue=4, frame=10, serial=1, utc='2026-12-13T04:00:00.001Z')
    clear = dict(**ref, depth=[[.5, .5, 1.0, 1.0]], mainDepth=[[.9, 1.0, .5, 1.0]],
                 hole=[[False]*4], blue=0, frame=15, serial=2, utc='2026-12-13T04:00:00.030Z')
    p = audit([clear, seam])['pairs'][0]
    assert not p['immediate'] and p['controlPixels'] == dict(both=1, nativeOnly=1, finalOnly=1, neither=1)
    assert p['sampledPixels'] == 1 and p['points'][0]['pixel'] == [0, 0]
    assert audit([seam, {**clear, 'origin':[1, 0]}])['matched'] == 0
    assert audit([seam, {**clear, 'frame':11}])['immediate'] == 1
    empty = {**clear, 'frame':11, 'depth':[[1.0]*4], 'mainDepth':[[1.0]*4]}
    restored = {**clear, 'serial':3, 'utc':'2026-12-13T04:00:00.060Z'}
    pair = audit([seam, empty, restored])['pairs'][0]
    assert pair['immediate'] and pair['sampledPixels'] == 0
    best = pair['bestDualDepthControl']
    assert best['clearFrame'] == 15 and not best['immediate'] and best['controlPixels']['both'] == 1
    # A far control with different geometry/projection must not be borrowed.
    pair = audit([seam, empty, {**restored, 'section':[-1, 3, -1]}])['pairs'][0]
    assert pair['bestDualDepthControl'] is None
    for invalid in ({**clear, 'frame':1}, {**clear, 'serial':4}, {**clear, 'origin':[-1,0]},
                    {**clear, 'mainDepth':[[.4, .4, math.nan, 1.0]]}):
        try:
            audit([seam, invalid])
        except ValueError:
            continue
        raise AssertionError('invalid capture accepted')
    print('PASS: strict control matching, four depth states, non-adjacent frames, invalid capture rejection')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('run', nargs='?', type=Path, help='one closed capture directory')
    parser.add_argument('--selftest', action='store_true')
    args = parser.parse_args()
    if args.selftest:
        selftest()
    elif args.run is None:
        parser.error('specify one capture directory or --selftest')
    else:
        files = sorted(args.run.glob('*-f*.json'))
        if not files or len(files) > 16 or any(p.stat().st_size > MAX_BYTES for p in files):
            parser.error('expected 1–16 complete capture JSON files of at most 4 MB each')
        print(json.dumps(audit([json.loads(p.read_text()) for p in files]), indent=2))
