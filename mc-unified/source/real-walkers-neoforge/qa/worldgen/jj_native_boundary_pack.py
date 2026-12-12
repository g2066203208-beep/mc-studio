#!/usr/bin/env python3
"""Emit a detached 1.21.1 QA datapack from one candidate and a read-only Anvil region.

Run outside the live world, copy the result only to a test world's datapacks,
then run /function jj_preview:show, :ground (remove overhead trace), :hide
(remove all QA displays). Stay within loaded chunks of the candidate throughout.
No block placement, building generation, or original-save mutation.
"""
import argparse
import gzip
import json
import math
import struct
import zlib
from collections import deque
from functools import lru_cache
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
    active=keep and ((path not in ('','/Heightmaps')) or name in {
     '':{'Status','Heightmaps'},
     '/Heightmaps':{'WORLD_SURFACE'},
    }[path])
    item=self.val(v,path+'/'+name,active)
    if active:d[name]=item
   return d
  raise ValueError(t)
def readbits(words,i,bits):
  n=64//bits
  return (words[i//n] >> (i%n*bits)) & ((1<<bits)-1)


@lru_cache(maxsize=256)
def surface_map(region, cx, cz):
    path = region / f"r.{cx//32}.{cz//32}.mca"
    if not path.exists():
        return None
    with path.open("rb") as stream:
        stream.seek(4*(32*(cz%32)+cx%32))
        offset = int.from_bytes(stream.read(4), "big") >> 8
        if not offset:
            return None
        stream.seek(offset*4096)
        size, codec = struct.unpack(">IB", stream.read(5))
        if codec & 128:
            codec &= 127
            data = (region / f"c.{cx}.{cz}.mcc").read_bytes()
        else:
            if not 1 < size <= 2**24:
                raise ValueError("invalid chunk size")
            data = stream.read(size-1)
    raw = {1: gzip.decompress, 2: zlib.decompress, 3: bytes}[codec](data)
    r = R(raw)
    if r.n("B") != 10:
        raise ValueError("expected root compound")
    r.s()
    c = r.val(10)
    if c.get("Status") not in ("full", "minecraft:full"):
        return None
    return c.get("Heightmaps", {}).get("WORLD_SURFACE")


def build(site, region, pack, min_y, height, color):
    """Write display commands; keep enclosed unclaimed holes off the outside line."""
    district={tuple(c) for c in site['district']}
    lim=(min(x for x,z in district)-1,max(x for x,z in district)+1,min(z for x,z in district)-1,max(z for x,z in district)+1)
    outside={(lim[0],lim[2])}; q=deque(outside)
    while q:
     x,z=q.popleft()
     for n in [(x+1,z),(x-1,z),(x,z+1),(x,z-1)]:
      if lim[0]<=n[0]<=lim[1] and lim[2]<=n[1]<=lim[3] and n not in district and n not in outside:
       outside.add(n);q.append(n)
    outer=[]
    for (x,z),(a,d) in site['boundary_edges']:
     nbr=((x-1,z),(x,z)) if x==a else ((x,z-1),(x,z))
     if any(n in outside for n in nbr): outer.append((x*16,z*16,a*16,d*16))
    def surface(x,z):
     words = surface_map(region,x//16,z//16)
     if words is None:
      return None
     return min_y + readbits(words,(z%16)*16+x%16,height.bit_length())-1
    @lru_cache(None)
    def y(x,z):
     values=[surface(x+dx,z+dz) for dx in (-1,0,1) for dz in (-1,0,1)]
     vals=[v for v in values if v is not None]
     if not vals: raise RuntimeError(f'Missing terrain at {x},{z}')
     return max(vals)+3
    alt=max(y(x+(a-x)*i//16,z+(d-z)*i//16) for x,z,a,d in outer for i in range(17))+12
    fun=pack/'data/jj_preview/function';fun.mkdir(parents=True,exist_ok=True)
    (pack/'pack.mcmeta').write_text(json.dumps({'pack':{'pack_format':48,'description':'JJ QA: temporary native Minecraft boundary displays'}}))
    def bar(x,h,z,a,j,d,width,tag):
     dx,dy,dz=a-x,j-h,d-z
     lx=math.sqrt(dx*dx+dy*dy+dz*dz)
     # Rotate initial +X to the unit vector. All incoming segments point toward +X/+Z.
     xyz=(0,-dz/lx,dy/lx,1+dx/lx); ss=math.sqrt(sum(v*v for v in xyz))
     quat=','.join(f'{v/ss:.6f}f' for v in xyz)
     return f'summon minecraft:block_display {x:.2f} {h:.2f} {z:.2f} {{Tags:["jj_native_boundary","{tag}"],block_state:{{Name:"minecraft:{color}_concrete"}},brightness:{{block:15,sky:15}},view_range:8f,width:0f,height:0f,shadow_radius:0f,transformation:{{translation:[0f,-{width/2}f,-{width/2}f],left_rotation:[{quat}],scale:[{lx+width/2:.4f}f,{width}f,{width}f],right_rotation:[0f,0f,0f,1f]}}}}'
    lines=['kill @e[type=minecraft:block_display,tag=jj_native_boundary]']
    for x,z,a,d in outer:
     lines.append(bar(x,alt,z,a,alt,d,1.7,'jj_native_overhead'))
    for x,z,a,d in outer:
     for i in range(0,16,2):
      xx,zz=x+(a-x)*i//16,z+(d-z)*i//16
      aa,dd=x+(a-x)*(i+2)//16,z+(d-z)*(i+2)//16
      lines.append(bar(xx,y(xx,zz),zz,aa,y(aa,dd),dd,1.15,'jj_native_surface'))
    lines.append(f'tellraw @s {{"text":"JJ QA: {len(outer)} outer edges; no terrain blocks changed","color":"light_purple"}}')
    (fun/'show.mcfunction').write_text('\n'.join(lines)+'\n')
    (fun/'ground.mcfunction').write_text('kill @e[type=minecraft:block_display,tag=jj_native_overhead]\n')
    (fun/'hide.mcfunction').write_text('kill @e[type=minecraft:block_display,tag=jj_native_boundary]\n')
    report={'outer_edges':len(outer),'omitted_enclave_edges':len(site['boundary_edges'])-len(outer),'alt':alt,'right':max(max(x,a) for x,z,a,d in outer),'west_edge':min(outer),'east_edge':max(outer),'max_ground':max(v for v in [y(x,z) for x,z,_,_ in outer])}
    return report


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("territory", type=Path, help="output of jj_territory_growth.py")
    parser.add_argument("region", type=Path, help="read-only Anvil region directory")
    parser.add_argument("output", type=Path, help="fresh, detached output directory")
    parser.add_argument("--site", type=int, default=0)
    parser.add_argument("--min-y", type=int, default=-64)
    parser.add_argument("--height", type=int, default=2096)
    parser.add_argument("--color", default="pink", choices="white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black".split())
    args=parser.parse_args()
    if args.output.exists() or "saves" in args.output.resolve().parts:
        parser.error("choose a fresh output directory outside saves")
    site=json.loads(args.territory.read_text())["sites"][args.site]
    if not site["district"]:
        parser.error("candidate contains no surveyed district")
    print(json.dumps(build(site,args.region,args.output,args.min_y,args.height,args.color)))


if __name__ == "__main__":
    main()
