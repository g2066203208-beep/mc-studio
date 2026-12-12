import sys,struct,zlib,gzip,json
from pathlib import Path
from collections import deque
from functools import lru_cache
B={"__file__": __file__}
src=Path(__file__).with_name('jj-landform-scan.py').read_text().split('surface={}',1)[0]
exec(compile(src,'terrain-loader','exec'),B)
p=B['p']; Reader=B['Reader']; readbits=B['readbits']; height=B['height']; miny=B['miny']
@lru_cache(None)
def chunk(x,z):
 f=p/f'r.{x//32}.{z//32}.mca'
 if not f.exists():return {},None
 with f.open('rb') as s:
  s.seek(4*(32*(z%32)+x%32));off=int.from_bytes(s.read(4),'big')
  if not off:return {},None
  s.seek((off>>8)*4096);n,comp=struct.unpack('>IB',s.read(5)); raw=s.read(n-1)
  if comp not in (1,2,3):return {},None
 r=Reader(zlib.decompress(raw) if comp==2 else gzip.decompress(raw) if comp==1 else raw);r.n('B');r.s();c=r.val(10)
 if c.get('Status') not in {'full','minecraft:full'}:return {},None
 return {s['Y']:s.get('block_states') for s in c['sections']},c.get('Heightmaps',{}).get('WORLD_SURFACE')
def yh(x,z):
 sec,surf=chunk(x//16,z//16)
 return None if not surf else miny+readbits(surf,(z%16)*16+x%16,height.bit_length())-1
def free(x,y,z):
 secs,surf=chunk(x//16,z//16);s=secs.get(y//16)
 if not s:return False
 pal=s['palette']
 i=readbits(s['data'],(y%16)*256+z%16*16+x%16,max(4,(len(pal)-1).bit_length())) if len(pal)>1 else 0
 return pal[i]['Name'] in ('minecraft:air','minecraft:cave_air','minecraft:void_air')
def cave(y):
 x0,z0=762,1274
 if not free(x0,y,z0):return {'y':y,'area':0}
 q=deque([(x0,z0)]);seen={(x0,z0)};hit=False
 while q:
  x,z=q.popleft()
  for a,b in [(x+1,z),(x-1,z),(x,z+1),(x,z-1)]:
   if abs(a-x0)>48 or abs(b-z0)>48:
    hit=True;continue
   if (a,b) not in seen and free(a,y,b):
    q.append((a,b));seen.add((a,b))
 xx=[x for x,z in seen];zz=[z for x,z in seen]
 return {'y':y,'area':len(seen),'span_x':max(xx)-min(xx)+1,'span_z':max(zz)-min(zz)+1,'reaches_probe_edge':hit}
terraces=[]
for x in range(718,775,4):
 for z in range(1002,1059,4):
  y0=yh(x,z)
  if not y0:continue
  a=[yh(x+dx,z+dz) for dx in range(-8,8) for dz in range(-8,8)]
  if None in a:continue
  if max(a)-min(a)<=5:terraces.append([x,y0,z,max(a)-min(a)])
print(json.dumps({'canyon_16x16_local_terraces':terraces,'air_plane':list(map(cave,(0,80,150,220,300,338)))},indent=1))
