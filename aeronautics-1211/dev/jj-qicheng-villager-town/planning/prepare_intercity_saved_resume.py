"""Resume only columns whose actual saved material, slab and headroom match."""
import csv,json,sys
from functools import lru_cache
from pathlib import Path
w=Path(sys.argv[1]);p=Path(sys.argv[3]);sys.path.insert(0,sys.argv[2])
from read_saved_block import read_chunk
reg=w/'saves/Qicheng/region'
@lru_cache(48)
def chunk(x,z):
 try:
  c=read_chunk(reg,x,z)
  return {s['Y']:s.get('block_states') for s in c['sections']} if c.get('Status')=='minecraft:full' else None
 except (ValueError,KeyError,OSError):return None
def block(c,x,y,z):
 a=c.get(y//16)
 if not a:return {'Name':'minecraft:air'}
 palette=a['palette'];n=max(4,(len(palette)-1).bit_length())
 j,k=divmod((y%16)*256+(z%16)*16+x%16,64//n)
 return palette[0 if len(palette)==1 else (a['data'][j]>>(k*n))&((1<<n)-1)]
verified=[];previous_reviewed=0;seen=set()
for row in csv.DictReader(p.open(),delimiter='\t'):
 try:x,z,h,e=map(int,(row['x'],row['z'],row['floor2'],row['border']))
 except (KeyError,ValueError,TypeError):break
 previous_reviewed+=1
 if row['outcome']!='verified' or (x,z) in seen:continue
 c=chunk(x//16,z//16)
 if c is None:continue
 slab=bool(h%2);y=(h+1)//2
 q=block(c,x,y,z)
 material=('tuff_brick_slab' if slab else 'tuff_bricks') if e else 'polished_andesite'+('_slab' if slab else '')
 if q['Name']!='minecraft:'+material or slab and q.get('Properties',{}).get('type')!='bottom':continue
 if any(not block(c,x,t,z)['Name'].endswith('air') for t in range(y+1,y+4)):continue
 if block(c,x,y-1,z)['Name'] in {'minecraft:air','minecraft:water','minecraft:lava','minecraft:cave_air'}:continue
 seen.add((x,z));verified.append(f'{x}\t{z}\t{h}\t{e}\tverified\t0\n')
(w/'planning/intercity-road-full-resume.tsv').write_text(''.join(verified))
o={'prior_audit_rows':previous_reviewed,'saved_verified_to_keep':len(verified),'route_total':35142}
(w/'evidence/intercity-saved-resume-summary.json').write_text(json.dumps(o,indent=2)+'\n')
print(o)
