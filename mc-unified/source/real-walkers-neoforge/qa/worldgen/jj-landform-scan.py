import sys,struct,zlib,gzip,json
from collections import Counter
from pathlib import Path
R={}
pre=Path(__file__).with_name('terrain-coverage-audit.py').read_text().split('for f in sorted(p.glob',1)[0]
pre=pre.replace("'/sections/[]/biomes'))","'/sections/[]/biomes','/sections/[]/block_states'))").replace("{'Y','biomes'}","{'Y','biomes','block_states'}").replace("'/sections/[]/biomes':{'data','palette'}","'/sections/[]/biomes':{'data','palette'}, '/sections/[]/block_states':{'data','palette'}")
exec(compile(pre,'terrain-coverage-parser','exec'),R)
p=R['p'];readbits=R['readbits']; Reader=R['R']; miny=R['miny']; height=R['height']; air={'minecraft:air','minecraft:cave_air','minecraft:void_air'}
surface={}; cave_site=[]; biomes=Counter()
for f in sorted(p.glob('r.*.*.mca')):
 with f.open('rb') as stream:
  header=stream.read(4096)
  for off, in struct.iter_unpack('>I',header):
   if not off:continue
   stream.seek((off>>8)*4096)
   n,comp=struct.unpack('>IB',stream.read(5))
   if comp not in (1,2,3):continue
   raw=stream.read(n-1);r=Reader(zlib.decompress(raw) if comp==2 else gzip.decompress(raw) if comp==1 else raw)
   assert r.n('B')==10;r.s();ch=r.val(10)
   if ch.get('Status') not in {'full','minecraft:full'}:continue
   surf=ch.get('Heightmaps',{}).get('WORLD_SURFACE')
   if not surf:continue
   secs={s['Y']:s for s in ch['sections'] if 'block_states' in s}
   by={}
   for sy,s in secs.items():
    states=s['block_states'];pal=states['palette']
    allowed={i for i,b in enumerate(pal) if b['Name'] in air}
    if allowed: by[sy]=(len(pal),allowed,states.get('data'))
   def open_at(x,y,z):
    sec=by.get(y//16)
    if not sec:return False
    size,ids,words=sec
    return size==1 or readbits(words,(y%16)*256+z*16+x,max(4,(size-1).bit_length())) in ids
   for x in (2,6,10,14):
    for z in (2,6,10,14):
     wx=ch['xPos']*16+x;wz=ch['zPos']*16+z
     h=miny+readbits(surf,z*16+x,height.bit_length())-1
     surface[(wx,wz)]=h
     if x not in (2,10) or z not in (2,10):continue
     run=0; best=(0,0,0)
     for y in range(h-12,miny+1,-1):
      if open_at(x,y,z):run+=1
      elif run:
       hi=y+run; lo=y+1
       if run>best[0] and hi<h-13:best=(run,lo,hi)
       run=0
     if best[0]>=48:cave_site.append((best[0],wx,wz,best[1],best[2],h))
ridges=[]
for (x,z),y in surface.items():
 for dx,dz,label in ((4,0,'E/W'),(0,4,'N/S'),(4,4,'NW/SE'),(4,-4,'NE/SW')):
  for steps in (8,12,16):
   pair=[surface.get((x+dx*steps,z+dz*steps)),surface.get((x-dx*steps,z-dz*steps))]
   if None in pair:continue
   dep=min(pair)-y
   if dep>65:ridges.append((dep,x,y,z,label,steps*4,pair))
picks=[]
for item in sorted(ridges,reverse=True):
 if any((x-item[1])**2+(z-item[3])**2<100**2 for _,x,_,z,*_ in picks):continue
 picks.append(item)
 if len(picks)>=8:break
cs=[]
for item in sorted(cave_site,reverse=True):
 if any((x-item[1])**2+(z-item[2])**2<80**2 for _,x,z,*_ in cs):continue
 cs.append(item)
 if len(cs)>=8:break
print(json.dumps({'surface_points':len(surface),'low_areas':picks,'vertical_air_spans':cs},indent=1))
