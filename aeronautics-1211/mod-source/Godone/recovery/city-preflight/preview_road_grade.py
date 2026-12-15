"""Read-only grade diagnostic for Godone route JSON; never edits a save.

Find the smallest vertical edit envelope permitting a no-jump half-slab profile:
at most one half-block rise/fall per two horizontal blocks, including reversals.
Endpoint floors are fixed. Proposed surfaces still need full terrain and wall review.
"""
import json
import sys
from pathlib import Path

def grade_profile(floors, max_edit=48, run=2):
    if len(floors) < 2 or run < 1 or max_edit < 0:
        raise ValueError('need two endpoints and positive step spacing')
    target = [2 * y for y in floors]
    def reachable(tol, trace=False):
        layer = {(target[0], run-1): (0, None)}
        records = []
        if trace:
            records.append(layer)
        for i, t in enumerate(target[1:], 1):
            nxt = {}
            for (y, cooldown), (cost, _) in layer.items():
                for d in ((0,) if cooldown else (0,-1,1)):
                    q = y + d
                    if (i == len(target)-1 and q != t or abs(q-t) > tol):
                        continue
                    k = (q, run-1 if d else max(0,cooldown-1))
                    c = cost + abs(q-t)
                    if k not in nxt or nxt[k][0] > c:
                        nxt[k] = (c,(y,cooldown))
            if not nxt:
                return None
            layer = nxt
            if trace:
                records.append(layer)
        if not trace:
            return True
        k = min(layer,key=lambda p:(layer[p][0],p))
        result = []
        for r in reversed(records):
            result.append(k[0])
            k = r[k][1]
        return result[::-1]
    lo, hi = 0, max_edit * 2
    if reachable(hi) is None:
        return None
    while lo < hi:
        mid = (lo + hi)//2
        if reachable(mid): hi = mid
        else: lo = mid+1
    path = reachable(lo,True)
    return dict(maxEdit=lo/2,
                totalVerticalEdit=sum(abs(x-y) for x,y in zip(path,target))/2,
                halfBlockHeights=path)

def main():
    p = json.loads(Path(sys.argv[1]).read_text())['route']
    first, last = (int(sys.argv[2]),int(sys.argv[3])) if len(sys.argv)>3 else (0,len(p)-1)
    if not 0 <= first < last < len(p):
        raise ValueError('invalid inclusive step range')
    result = grade_profile([v['floor'] for v in p[first:last+1]])
    print(json.dumps(dict(first=first,last=last,grade='half-block per two blocks',
                          result=result, scope='geometry candidate only'),ensure_ascii=False))

if __name__ == '__main__':
    main()
