#!/usr/bin/env python3
"""Inspect saved native terrain for a dry 3-column west-bank approach; never edits a save."""
import argparse
import gzip
import heapq
import json
import struct
import zlib
from collections import Counter
from pathlib import Path

from qicheng_west_surface_water import R, readbits

X0,X1,Z0,Z1=-4352,-4127,12160,12495
NATIVE={'minecraft:'+n for n in ('stone','dirt','grass_block','coarse_dirt','sand','gravel',
        'clay','andesite','diorite','granite','tuff','podzol','mud','moss_block','calcite')}
LOW_PLANTS={'minecraft:'+n for n in ('short_grass','tall_grass','fern','large_fern','poppy',
        'dandelion','sunflower','cornflower','oxeye_daisy','azure_bluet','allium','lily_of_the_valley')}
WATER={'minecraft:'+n for n in ('water','kelp','kelp_plant','seagrass','tall_seagrass')}
DIRS=((1,0),(-1,0),(0,1),(0,-1))


def scan(region, surface_types=None):
    dry,wet,seen,stats={},{},set(),Counter()
    for rz in range(Z0//512,Z1//512+1):
      for rx in range(X0//512,X1//512+1):
        f=region/f'r.{rx}.{rz}.mca'
        if not f.is_file():continue
        with f.open('rb') as fd:
          table=fd.read(4096)
          for i,(off,) in enumerate(struct.iter_unpack('>I',table)):
            cx,cz=rx*32+i%32,rz*32+i//32
            if not (X0//16<=cx<=X1//16 and Z0//16<=cz<=Z1//16):continue
            if not off:stats['missing']+=1;continue
            fd.seek((off>>8)*4096)
            n,mode=struct.unpack('>IB',fd.read(5))
            if mode not in (1,2,3):stats['unsupported']+=1;continue
            raw=fd.read(n-1)
            rb=R(gzip.decompress(raw) if mode==1 else zlib.decompress(raw) if mode==2 else raw)
            if rb.n('B')!=10:continue
            rb.s();c=rb.val(10)
            if c.get('Status') not in ('full','minecraft:full'):stats['not_full']+=1;continue
            h=c.get('Heightmaps',{}).get('WORLD_SURFACE')
            if not h:stats['no_heightmap']+=1;continue
            sections={s['Y']:s['block_states'] for s in c['sections'] if 'block_states' in s}
            def block(x,y,z):
                s=sections.get(y//16)
                if not s:return None
                pal=s['palette'];num=0 if len(pal)==1 else readbits(s['data'],(y%16)*256+z*16+x,max(4,(len(pal)-1).bit_length()))
                return pal[num]['Name']
            stats['full']+=1
            for z in range(16):
              for x in range(16):
                q=(cx*16+x,cz*16+z)
                if not(X0<=q[0]<=X1 and Z0<=q[1]<=Z1):continue
                y=-65+readbits(h,z*16+x,(2096).bit_length())
                top=block(x,y,z)
                if surface_types is not None:surface_types[q]=(y,top)
                seen.add(q)
                if top in WATER:wet[q]=y;continue
                while top in LOW_PLANTS:
                    y-=1;top=block(x,y,z)
                if top in NATIVE:dry[q]=y
    return dry,wet,seen,stats


def route(dry,wet,grade_spacing):
    # Do not declare a usable water path by stepping across a water, unknown, or tree cell.
    triplets={}
    for x,z in dry:
        for direction,(dx,dz) in enumerate(DIRS):
            values=[dry.get((x+i*dz,z-i*dx)) for i in (-1,0,1)]
            if None in values or max(values)-min(values)>1:continue
            triplets[x,z,direction]=values[1]
    origins=[p for p in dry if p[0]==-4128 and 12258<=p[1]<=12282 and 94<=dry[p]<=98]
    focus={p for p in wet if -4214<=p[0]<=-4146 and 12276<=p[1]<=12358}
    banks={p for p in dry for dx,dz in DIRS if (p[0]+dx,p[1]+dz) in focus and
           1<=dry[p]-wet[p[0]+dx,p[1]+dz]<=2}
    pq=[];cost={};back={}
    for x,z in origins:
        for d in range(4):
            if (x,z,d) not in triplets:continue
            s=x,z,d,0;back[s]=None;cost[s]=(0,0);heapq.heappush(pq,((0,0),s))
    while pq:
        val,u=heapq.heappop(pq)
        if cost[u]!=val:continue
        x,z,d,hold=u;p=(x,z)
        if p in banks:
            seq=[];cur=u
            while cur is not None:
                xx,zz,_,_=cur;seq.append([xx,dry[xx,zz],zz]);cur=back[cur]
            return dict(candidates=len(banks),reached=len(cost),route=seq[::-1],
                        routeLength=len(seq)-1,verticalDelta=seq[-1][1]-seq[0][1])
        for ed,(dx,dz) in enumerate(DIRS):
            q=x+dx,z+dz
            if (x,z,ed) not in triplets or (*q,ed) not in triplets:continue
            # Clearance around a turn needs the inside/outside corners too.
            if ed!=d:
                a=[dry.get((x+i,z+j)) for i in (-1,0,1) for j in (-1,0,1)]
                if None in a or max(a)-min(a)>1:continue
            dh=abs(dry[p]-dry[q])
            if dh>1 or dh and hold:continue
            cooldown=grade_spacing-1 if dh else max(0,hold-1)
            v=(*q,ed,cooldown)
            nv=(val[0]+1+2*dh+int(ed!=d),val[1]+1)
            if nv<cost.get(v,(10**9,0)):cost[v]=nv;back[v]=u;heapq.heappush(pq,(nv,v))
    return dict(candidates=len(banks),reached=len(cost),route=None)


if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('region',type=Path)
    dry,wet,covered,stats=scan(p.parse_args().region)
    out=dict(window=[X0,Z0,X1,Z1],measurementColumns=len(covered),chunkStatus=stats,
        dryGroundColumns=len(dry),wetTopColumns=len(wet),contour1in3=route(dry,wet,3),
        steeperTrial1in2=route(dry,wet,2),
        caveat='Terrain sample only, not a live walk or construction authorization.')
    print(json.dumps(out,ensure_ascii=False,indent=2))
