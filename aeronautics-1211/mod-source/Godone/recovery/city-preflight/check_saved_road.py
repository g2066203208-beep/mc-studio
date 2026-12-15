"""Read-only audit of saved NeoForge 1.21.1 Anvil road floor, grade and headroom.

Usage: python check_saved_road.py SAVE_DIR COMPLETED_ROUTE_JSON
Exit 1 indicates an anomaly. This command does not place blocks or load a Minecraft world.
"""
import struct,zlib,gzip,json,sys,collections
from pathlib import Path
class Reader:
 def __init__(self,b):self.b=b;self.i=0
 def n(self,f):
  x=struct.unpack_from('>'+f,self.b,self.i)[0];self.i+=struct.calcsize(f);return x
 def raw(self,n): x=self.b[self.i:self.i+n];self.i+=n;return x
 def str(self): return self.raw(self.n('H')).decode('utf-8',errors='replace')
 def read(self,t):
  if t in range(1,7):return self.n(('b','h','i','q','f','d')[t-1])
  if t==7:return self.raw(self.n('i'))
  if t==8:return self.str()
  if t==9:
   k=self.n('B');n=self.n('i');return [self.read(k) for _ in range(n)]
  if t==10:
   a={}
   while (k:=self.n('B'))!=0:
    name=self.str();a[name]=self.read(k)
   return a
  if t in (11,12):
   n=self.n('i');return [self.n('i' if t==11 else 'Q') for _ in range(n)]
  raise ValueError(t)
 def root(self):
  k=self.n('B');self.str();return self.read(k)
def chunk(root,x,z):
 name=f'r.{x//32}.{z//32}.mca';p=root/'region'/name
 if not p.is_file(): return None
 with p.open('rb') as f:
  f.seek(((z%32)*32+(x%32))*4);v=f.read(4)
  if len(v)!=4:return None
  sec=int.from_bytes(v[:3],'big');cnt=v[3]
  if not sec or not cnt:return None
  f.seek(sec*4096);n,typ=struct.unpack('>IB',f.read(5));assert 0<n<=4096*cnt-4,(x,z,n,cnt)
  b=f.read(n-1)
  if typ==1:b=gzip.decompress(b)
  elif typ==2:b=zlib.decompress(b)
  elif typ!=3:raise ValueError(('unsupported compression',typ))
  return Reader(b).root()
def getpacked(a,bits,i):
 pp=64//bits;return (a[i//pp]>>(bits*(i%pp)))&((1<<bits)-1)
from functools import lru_cache
def audit(root, manifest):
    data=json.loads(manifest.read_text())
    if data.get('status') != 'COMPLETE': raise ValueError('not a completed road manifest')
    route=data['route']
    if not 1500<=len(route)<=18000: raise ValueError('length outside guarded bounds')
    @lru_cache(maxsize=12)
    def sections(cx,cz):
        c=chunk(root,cx,cz)
        if not c or c.get('Status') not in ('minecraft:full','full'):return None
        return {s['Y']:s.get('block_states',{}) for s in c['sections']}
    def get(x,y,z):
        sec=sections(x//16,z//16)
        if sec is None:return None
        st=sec.get(y//16,{})
        palette=st.get('palette')
        if not palette:return 'minecraft:air'
        ix=getpacked(st['data'],max(4,(len(palette)-1).bit_length()),(y%16)*256+(z%16)*16+x%16) if 'data' in st else 0
        return palette[ix]['Name']
    summary=collections.Counter(); anomalies=[]
    for i,p in enumerate(route):
        x,y,z=(p[k] for k in ('x','floor','z'))
        if p.get('distance')!=i:raise ValueError(f'non-sequential route record {i}')
        if i:
            q=route[i-1]
            if abs(x-q['x'])+abs(z-q['z'])!=1 or abs(y-q['floor'])>1:
                anomalies.append([i,'geometry_jump',x,y,z])
        allowed=data.get('validatedNativePavementRange',[5,len(route)-5]);expected=allowed[0]<=i<=allowed[1]
        b=get(x,y,z)
        summary[f'floor:{b}']+=1
        if expected and b not in ('minecraft:coarse_dirt','minecraft:stone_bricks'):
            anomalies.append([i,'expected_pavement',str(b),x,y,z])
        for clearance in (1,2):
            air=get(x,y+clearance,z)
            if air not in ('minecraft:air','minecraft:cave_air','minecraft:void_air','minecraft:light'):
                anomalies.append([i,'physical_clearance_review',str(air),x,y+clearance,z])
    return dict(length=len(route), floorMaterials=dict(summary), anomalyCount=len(anomalies), firstAnomalies=anomalies[:80])
if __name__=='__main__':
    result=audit(Path(sys.argv[1]),Path(sys.argv[2]));print(json.dumps(result,indent=2))
    sys.exit(bool(result['anomalyCount']))
