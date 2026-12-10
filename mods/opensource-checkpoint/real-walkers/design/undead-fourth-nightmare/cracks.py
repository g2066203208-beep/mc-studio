"""Stable, per-player pixel-grid fracture geometry (no Blender dependency)."""
from hashlib import blake2b
from random import Random
from uuid import UUID

def cell_planes(identity, part, w, d, h, breaks):
    identity = str(UUID(str(identity)))
    rng=Random(int.from_bytes(blake2b((identity+'|nightmare-v2|'+part).encode(),digest_size=16).digest(),'big'))
    def plane():
        a=rng.choice((-1,1))*rng.uniform(.25,.78)
        b=rng.uniform(-.52,.52);c=rng.randrange(-1,2)
        detail=rng.choice((-1,0,1));flip=rng.randrange(w);side=rng.randrange(d)
        return {(x,y):max(-2,min(2,round(a*(x-(w-1)/2)+b*(y-(d-1)/2)+c+.62*detail*(x>=flip and y>=side)))) for x in range(w) for y in range(d)}
    fields=[(rng.randrange(-1,2)+k,plane()) for k in breaks if k>0]
    out={}
    for x in range(w):
        for y in range(d):
            last=2; vals=[]
            for k,p in fields:
                v=max(last,min(h-2,k+p[x,y])); vals.append(v);last=v+2
            assert all(2<=k<=h-2 for k in vals)
            out[x,y]=tuple(vals)
    return out

if __name__=='__main__':
    values=set()
    for i in range(512):
        for w in (3,4,8):
            for breaks in ((5,0),(4,8)):
                dim=(w,4,12)
                a=cell_planes(UUID(int=i),'part',*dim,breaks)
                assert a==cell_planes(UUID(int=i),'part',*dim,breaks)
                assert all(len(t)==sum(k>0 for k in breaks) and all(q-p>=2 for p,q in zip(t,t[1:])) for t in a.values())
                # Every piece is one connected volume even where its visible skin has several lobes.
                for part in range(1+sum(k>0 for k in breaks)):
                    cells={(x,y,z) for (x,y),planes in a.items() for z in range(12) if sum(z>=v for v in planes)==part}
                    seen={next(iter(cells))}; stack=list(seen)
                    while stack:
                        x,y,z=stack.pop()
                        for q in ((x+1,y,z),(x-1,y,z),(x,y+1,z),(x,y-1,z),(x,y,z+1),(x,y,z-1)):
                            if q in cells and q not in seen:seen.add(q);stack.append(q)
                    assert len(seen)==len(cells)
                if w==8 and breaks==(5,0):values.add(tuple(a.values()))
    assert len(values)>170,len(values)
    print(f"3072 profiles checked; {len(values)} distinct torso patterns across 512 player IDs")
