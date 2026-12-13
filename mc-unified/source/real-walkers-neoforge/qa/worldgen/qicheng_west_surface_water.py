#!/usr/bin/env python3
"""Read actual saved surface water in the western approach only, never generate chunks."""
import argparse
import struct
import zlib
import gzip
import json
import heapq
from collections import Counter
from pathlib import Path

class R:
 def __init__(self,b): self.b=b;self.i=0
 def n(self,k):
  j=self.i; self.i+=struct.calcsize('>'+k); return struct.unpack_from('>'+k,self.b,j)[0]
 def s(self):
  n=self.n('H');j=self.i;self.i+=n;return self.b[j:j+n].decode('utf-8','replace')
 def val(self,t,path='',keep=True):
  if t in (1,2,3,4,5,6): return self.n({1:'b',2:'h',3:'i',4:'q',5:'f',6:'d'}[t])
  if t==8:return self.s()
  if t in (7,11,12):
   n=self.n('i');sz={7:1,11:4,12:8}[t];j=self.i;self.i+=n*sz
   return struct.unpack_from(f'>{n}Q',self.b,j) if keep and t==12 else None
  if t==9:
   f=self.n('B');n=self.n('i')
   if keep:return [self.val(f,path+'/[]',keep) for _ in range(n)]
   for _ in range(n):self.val(f,path,False)
   return None
  if t==10:
   d={} if keep else None
   while (v:=self.n('B')):
    name=self.s()
    active=keep and ((path not in ('','/sections/[]','/Heightmaps','/sections/[]/biomes','/sections/[]/block_states')) or name in {
     '':{'xPos','zPos','Status','Heightmaps','sections'},
     '/sections/[]':{'Y','block_states'},
     '/Heightmaps':{'WORLD_SURFACE','OCEAN_FLOOR'},
     '/sections/[]/biomes':{'data','palette'},
     '/sections/[]/block_states':{'data','palette'}
    }[path])
    item=self.val(v,path+'/'+name,active)
    if active:d[name]=item
   return d
  raise ValueError(t)
def readbits(words,i,bits):
  n=64//bits
  return (words[i//n] >> (i%n*bits)) & ((1<<bits)-1)

X0,X1,Z0,Z1=-4320,-4129,12224,12383
STEP=2
MINY=-64
H=2096
def audit(region):
    columns={}
    water=set()
    status=Counter()
    for rz in range(Z0//512,Z1//512+1):
      for rx in range(X0//512,X1//512+1):
        fn=region/f'r.{rx}.{rz}.mca'
        if not fn.is_file():continue
        with fn.open('rb') as stream:
          header=stream.read(4096)
          for index,(offset,) in enumerate(struct.iter_unpack('>I',header)):
            cx,cz=rx*32+index%32,rz*32+index//32
            if not (X0//16<=cx<=X1//16 and Z0//16<=cz<=Z1//16):continue
            if not offset:status['missing']+=1;continue
            stream.seek((offset>>8)*4096)
            length,comp=struct.unpack('>IB',stream.read(5))
            data=stream.read(length-1)
            if comp==1:data=gzip.decompress(data)
            elif comp==2:data=zlib.decompress(data)
            elif comp!=3:status['unsupported']+=1;continue
            n=R(data)
            if n.n('B')!=10:continue
            n.s();chunk=n.val(10)
            if chunk.get('Status') not in {'full','minecraft:full'}:status['not_full']+=1;continue
            h=chunk.get('Heightmaps',{});surf=h.get('WORLD_SURFACE')
            floor=h.get('OCEAN_FLOOR')
            if not surf or not floor:status['no_heightmap']+=1;continue
            sections={a['Y']:a['block_states'] for a in chunk['sections'] if 'block_states' in a}
            status['full']+=1
            for z in range(0,16,STEP):
              for x in range(0,16,STEP):
                xx,zz=cx*16+x,cz*16+z
                if not(X0<=xx<=X1 and Z0<=zz<=Z1):continue
                y=MINY+readbits(surf,z*16+x,H.bit_length())-1
                fy=MINY+readbits(floor,z*16+x,H.bit_length())-1
                sect=sections.get(y//16)
                if sect is None or not sect.get('palette'):continue
                pal=sect['palette']
                el=0 if len(pal)==1 else readbits(sect['data'],(y%16)*256+z*16+x,max(4,(len(pal)-1).bit_length()))
                top=pal[el]['Name']
                columns[(xx,zz)]=(y,fy,top)
                if top=='minecraft:water':water.add((xx,zz))
    todo=set(water);groups=[]
    while todo:
        p=todo.pop();seen=[p]
        for x,z in seen:
            for n in ((x-STEP,z),(x+STEP,z),(x,z-STEP),(x,z+STEP)):
                if n in todo:todo.remove(n);seen.append(n)
        xs,zs=zip(*seen)
        groups.append(dict(samples=len(seen),bounds=[min(xs),min(zs),max(xs),max(zs)],
            surface=sorted({columns[q][0] for q in seen}),
            depthRange=[min(columns[q][0]-columns[q][1] for q in seen),max(columns[q][0]-columns[q][1] for q in seen)]))
    # A strict low-gradient dry route on the sampled top surface. This is not
    # a proof of wheelchair/vehicle clearance or building access. Do not route
    # over woods, giant cliff drops, water, or absent/unloaded samples.
    open_top={'minecraft:'+b for b in (
        'stone','dirt','grass_block','coarse_dirt','short_grass','fern','sand','gravel','clay')}
    hold={p:y for p,(y,fy,top) in columns.items() if top in open_top and y>=fy}
    shore={p for p in hold if any(q in water and hold[p]-columns[q][0] in (1,2)
        for q in ((p[0]-STEP,p[1]),(p[0]+STEP,p[1]),(p[0],p[1]-STEP),(p[0],p[1]+STEP)))}
    origins={p for p in hold if p[0]==-4130 and 12258<=p[1]<=12282 and 94<=hold[p]<=98}
    distance={p:0 for p in origins}
    sourcepath={p:None for p in origins}
    heap=[(0,p) for p in origins];heapq.heapify(heap)
    nearest=None
    while heap:
        cost,p=heapq.heappop(heap)
        if cost!=distance[p]:continue
        if p in shore:
            chain=[]
            while p is not None:
                chain.append([*p,hold[p]]);p=sourcepath[p]
            nearest={'sampledPath':chain[::-1],'moves':len(chain)-1,'horizontalLength':(len(chain)-1)*STEP}
            break
        for q in ((p[0]-STEP,p[1]),(p[0]+STEP,p[1]),(p[0],p[1]-STEP),(p[0],p[1]+STEP)):
            if q not in hold or abs(hold[q]-hold[p])>1:continue
            nc=cost+STEP+4*abs(hold[q]-hold[p])
            if nc<distance.get(q,10**12):distance[q]=nc;sourcepath[q]=p;heapq.heappush(heap,(nc,q))
    return dict(westRoute=dict(highOriginSamples=len(origins),shoreSamples=len(shore),
        reachableDrySamples=len(distance),candidate=nearest,grade='<=1 vertical per 2 horizontal sample'),
        window=[X0,Z0,X1,Z1],totalExpected=((X1-X0+1)//STEP)*((Z1-Z0+1)//STEP),
        stride=STEP,readColumns=len(columns),chunkStatus=dict(status),waterColumns=len(water),
        groups=sorted(groups,key=lambda g:-g['samples'])[:10],actualRiverConfirmed=False,
        note='Measured top water only; sampled connectivity is not drainage, navigability, or a river ID.')

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('region',type=Path)
    print(json.dumps(audit(p.parse_args().region),ensure_ascii=False,indent=2))
