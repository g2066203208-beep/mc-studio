import sys,struct,zlib,gzip,json
from collections import Counter
from pathlib import Path
from zipfile import ZipFile
z=ZipFile(sys.argv[1]); v=ZipFile(sys.argv[2]); p=Path(sys.argv[3])
pack=json.loads(z.read('data/minecraft/dimension/overworld.json'))
dim=json.loads(z.read('data/minecraft/dimension_type/overworld.json'))
noise=json.loads(z.read('data/minecraft/worldgen/noise_settings/overworld.json'))
listed={x['biome'] for x in pack['generator']['biome_source']['biomes']}
nonoverworld={'the_void','nether_wastes','soul_sand_valley','crimson_forest','warped_forest','basalt_deltas','the_end','end_highlands','end_midlands','small_end_islands','end_barrens'}
vanilla={'minecraft:'+Path(f).stem for f in v.namelist() if f.startswith('data/minecraft/worldgen/biome/')and f.endswith('.json') and Path(f).stem not in nonoverworld}
counts=Counter(); sample=Counter(); examples={}; chosen=Counter(); degraded=Counter(); palette_below=Counter()
miny=dim['min_y']; height=dim['height']; mask64=(1<<64)-1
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
    active=keep and ((path not in ('','/sections/[]','/Heightmaps','/sections/[]/biomes')) or name in {
     '':{'xPos','zPos','Status','Heightmaps','sections'},
     '/sections/[]':{'Y','biomes'},
     '/Heightmaps':{'WORLD_SURFACE','OCEAN_FLOOR'},
     '/sections/[]/biomes':{'data','palette'}
    }[path])
    item=self.val(v,path+'/'+name,active)
    if active:d[name]=item
   return d
  raise ValueError(t)
def readbits(words,i,bits):
  n=64//bits
  return (words[i//n] >> (i%n*bits)) & ((1<<bits)-1)
for f in sorted(p.glob('r.*.*.mca')):
 with f.open('rb') as stream:
  header=stream.read(4096)
  for off, in struct.iter_unpack('>I',header):
   if not off:continue
   stream.seek((off>>8)*4096)
   rawlen,comp=struct.unpack('>IB',stream.read(5))
   if comp not in {1,2,3}:degraded[f'compression {comp}']+=1;continue
   data=stream.read(rawlen-1)
   if comp==2:data=zlib.decompress(data)
   if comp==1:data=gzip.decompress(data)
   r=R(data);assert r.n('B')==10;r.s();chunk=r.val(10)
   if chunk.get('Status') not in {'full','minecraft:full'}:degraded['not-full']+=1;continue
   surf=chunk.get('Heightmaps',{}).get('WORLD_SURFACE')
   if not surf:degraded['missing heightmap']+=1;continue
   secs={s['Y']:s['biomes'] for s in chunk['sections'] if 'biomes' in s}
   for sec in secs.values():
    for n in sec['palette']:palette_below[n]+=1
   counts['full_chunks']+=1
   for x,z in [(2,2),(2,10),(10,2),(10,10)]:
    y=miny+readbits(surf,z*16+x,height.bit_length())-1
    sec=secs.get(y//16)
    if not sec:degraded['surface section missing']+=1;continue
    names=sec['palette'];v=0
    if len(names)>1:v=readbits(sec['data'],(y%16//4)*16+(z//4)*4+x//4,(len(names)-1).bit_length())
    name=names[v];sample[name]+=1;chosen['min']=min(chosen.get('min',y),y);chosen['max']=max(chosen.get('max',y),y)
    chosen['near_sea']+=int(y<=noise['sea_level']+40)
    examples.setdefault(name,(chunk['xPos']*16+x,y,chunk['zPos']*16+z))
print(json.dumps({'configured':len(listed),'vanilla_count':len(vanilla),'vanilla_not_listed':sorted(vanilla-listed),'extra':sorted(listed-vanilla),'counts':counts,'surface_samples':sum(sample.values()),'surface':sample,'height_and_near_sea':chosen,'palette_only':sorted(palette_below.keys()-sample.keys()),'examples':examples,'missing':degraded,'dimension':[miny,miny+height],'sea':noise['sea_level']},ensure_ascii=False,indent=2))
