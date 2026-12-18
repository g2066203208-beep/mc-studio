from pathlib import Path
import io,struct,zlib,sys,functools
import argparse
args=argparse.ArgumentParser(description="Read-only checks for anchored fixtures and paired Minecraft blocks")
args.add_argument("save",type=Path)
args.add_argument("--chunks",nargs=4,type=int,metavar=("MIN_X","MAX_X","MIN_Z","MAX_Z"),required=True)
args.add_argument("--floor",type=int,default=75)
args.add_argument("--height",type=int,default=48)
args.add_argument("--strict",action="store_true")
cfg=args.parse_args()
world=cfg.save
if not (world/'region').is_dir():args.error("missing save region directory")
x0,x1,z0,z1=cfg.chunks
if x1<x0 or z1<z0 or (x1-x0+1)*(z1-z0+1)>5000 or not 1<=cfg.height<=128:args.error("invalid coverage")
class N:
 def __init__(self,b):self.f=io.BytesIO(b)
 def get(self,k): return struct.unpack('>'+k,self.f.read(struct.calcsize('>'+k)))[0]
 def s(self):return self.f.read(self.get('H')).decode('utf8','replace')
 def v(self,t):
  if t in (1,2,3,4,5,6):return self.get({1:'b',2:'h',3:'i',4:'q',5:'f',6:'d'}[t])
  if t==7:return self.f.read(self.get('i'))
  if t==8:return self.s()
  if t==9:
   j,n=self.get('B'),self.get('i');return [self.v(j) for _ in range(n)]
  if t==10:
   a={}
   while (j:=self.get('B'))!=0:
    k=self.s();a[k]=self.v(j)
   return a
  if t in (11,12):
   n=self.get('i');k='i' if t==11 else 'Q';return struct.unpack('>'+k*n,self.f.read(n*struct.calcsize('>'+k)))
  raise ValueError(t)
@functools.cache
def section(cx,cz):
 f=world/'region'/f'r.{cx//32}.{cz//32}.mca'
 if not f.is_file(): return {}
 with f.open('rb') as s:
  s.seek(4*((cx&31)+32*(cz&31)))
  off=int.from_bytes(s.read(3),'big')
  if not off:return {}
  s.seek(off*4096); ln=int.from_bytes(s.read(4),'big');kind=s.read(1)
  if kind!=b'\x02':return {}
  n=N(zlib.decompress(s.read(ln-1)));t=n.get('B');n.s()
  return {i['Y']:i['block_states'] for i in n.v(t).get('sections',[]) if 'block_states' in i}
def block(x,y,z):
 s=section(x>>4,z>>4).get(y>>4)
 if not s:return 'minecraft:air'
 p=s['palette']
 if len(p)==1:return p[0]['Name']
 bits=max(4,(len(p)-1).bit_length());n=64//bits
 ix=(y&15)*256+(z&15)*16+(x&15)
 return p[(s['data'][ix//n]>>((ix%n)*bits))&((1<<bits)-1)]['Name']
from collections import Counter,defaultdict
from functools import lru_cache
def st(x,y,z):
 s=section(x>>4,z>>4).get(y>>4)
 if not s:return {'Name':'minecraft:air'}
 p=s['palette']
 if len(p)==1:return p[0]
 bits=max(4,(len(p)-1).bit_length());n=64//bits
 ix=(y&15)*256+(z&15)*16+(x&15)
 return p[(s['data'][ix//n]>>((ix%n)*bits))&((1<<bits)-1)]
AIR={'air','cave_air','void_air','water','lava'}
direction={'north':(0,-1),'south':(0,1),'west':(-1,0),'east':(1,0)}
flags=defaultdict(list); counts=Counter(); coverage=0
def name(s):return s['Name'].removeprefix('minecraft:')
def phys(x,y,z):return name(st(x,y,z))
def support(d,typ):
 k=name(d);p=d.get('Properties',{})
 if k in AIR:return 'air'
 if k.endswith('_slab') and p.get('type')!=typ and p.get('type')!='double':return k+':'+p.get('type','?')
 return None
def ev(x,y,z,d):
 k=name(d);p=d.get('Properties',{})
 def warn(kind,details):flags[kind].append((x,y,z,k,details))
 if k.endswith('_door'):
  counts['door halves']+=1
  dy=1 if p.get('half')=='lower' else -1
  cand=st(x,y+dy,z)
  if name(cand)!=k or cand.get('Properties',{}).get('half')==p.get('half'):
   warn('unpaired-door',name(cand))
  if dy==1:
   b=support(st(x,y-1,z),'top')
   if b:warn('door-base',b)
 if k.endswith('_bed'):
  counts['bed halves']+=1
  dx,dz=direction[p['facing']]
  if p['part']=='head':dx,dz=-dx,-dz
  cand=st(x+dx,y,z+dz)
  if name(cand)!=k or cand.get('Properties',{}).get('part')==p.get('part'):
   warn('unpaired-bed',name(cand))
  if phys(x,y-1,z) in AIR:warn('bed-base','air')
 if k=='chain' and p.get('axis')=='y':
  counts['upright chains']+=1
  if phys(x,y+1,z) in AIR:warn('chain-anchor','air')
 if k.endswith('lantern'):
  counts['lanterns']+=1
  above=p.get('hanging')=='true'
  b=support(st(x,y+(1 if above else -1),z),'bottom' if above else 'top')
  if b:warn('lantern-ceiling' if above else 'lantern-base',b)
  elif above and name(st(x,y+1,z)).endswith('_stairs') and st(x,y+1,z).get('Properties',{}).get('half')=='top':warn('review-stair-underside',name(st(x,y+1,z)))
 if k.startswith('potted_') or k=='flower_pot':
  counts['potted plants']+=1
  b=support(st(x,y-1,z),'top')
  if b:warn('pot-base',b)
 if k.endswith('_pressure_plate') or k.endswith('_candle') or k=='candle':
  counts['surface props']+=1
  below=phys(x,y-1,z)
  if below in AIR:warn('prop-base',below)
for cz in range(z0,z1+1):
 for cx in range(x0,x1+1):
  sec=section(cx,cz);coverage+=bool(sec)
  for sy in range((cfg.floor+1)//16,(cfg.floor+cfg.height)//16+1):
   s=sec.get(sy)
   if not s or len(s['palette'])==1:continue
   palette=s['palette']
   select={i:v for i,v in enumerate(palette) if name(v).endswith(('_bed','_door','lantern','_pressure_plate','_candle')) or name(v).startswith('potted_') or name(v) in ('flower_pot','candle','chain')}
   if not select:continue
   bits=max(4,(len(palette)-1).bit_length());n=64//bits; mask=(1<<bits)-1
   for i in range(4096):
    d=select.get((s['data'][i//n]>>((i%n)*bits))&mask)
    if d is not None and cfg.floor<((sy<<4)+(i>>8))<=cfg.floor+cfg.height:ev((cx<<4)+(i&15),(sy<<4)+(i>>8),(cz<<4)+((i>>4)&15),d)
print('COVERAGE',coverage,'COUNTS',dict(counts))
for k,l in sorted(flags.items()):print(k,len(l),l[:26])

if cfg.strict and (flags or coverage!=(x1-x0+1)*(z1-z0+1)):sys.exit(1)
