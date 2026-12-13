"""Independently inspect actual road floor, slab orientation and clearance in Anvil."""
from collections import Counter
from functools import lru_cache
from pathlib import Path
import csv,json,sys
root,helpers=Path(sys.argv[1]),sys.argv[2]
mode=sys.argv[3]
assert mode in ('pilot','full')
sys.path.insert(0,helpers)
from read_saved_block import read_chunk
@lru_cache(64)
def chunk(x,z):
 return {s['Y']:s.get('block_states') for s in read_chunk(root/'saves/Qicheng/region',x,z)['sections']}
def block(x,y,z):
 s=chunk(x//16,z//16).get(y//16)
 if not s:return {'Name':'minecraft:air'}
 p=s['palette']
 if len(p)==1:return p[0]
 b=max(4,(len(p)-1).bit_length())
 j,i=divmod((y%16)*256+(z%16)*16+x%16,64//b)
 return p[(s['data'][j]>>(i*b))&((1<<b)-1)]
rows=list(csv.DictReader((root/f'evidence/intercity-road-{mode}-audit.tsv').open(),delimiter='\t'))
issues=[]; materials=Counter(); total=Counter()
for r in rows:
 x,z,h,e=map(int,(r['x'],r['z'],r['floor2'],r['border']))
 total[r['outcome']]+=1
 if r['outcome']!='verified':continue
 slab=bool(h%2); y=(h+1)//2
 expected='minecraft:'+('tuff_brick_slab' if slab else 'tuff_bricks') if e else 'minecraft:polished_andesite'+('_slab' if slab else '')
 got=block(x,y,z)
 if got['Name']!=expected or slab and got.get('Properties',{}).get('type')!='bottom':
  issues.append([x,y,z,expected,got]);continue
 for yy in range(y+1,y+4):
  here=block(x,yy,z)['Name']
  if here not in ('minecraft:air','minecraft:cave_air','minecraft:void_air'):
   issues.append([x,yy,z,'clear',here]);break
 floor=block(x,y-1,z)['Name']
 if floor in ('minecraft:air','minecraft:cave_air','minecraft:void_air','minecraft:water','minecraft:lava'):
  issues.append([x,y-1,z,'supported pavement',floor])
 materials[expected]+=1
out={'mode':mode,'columns':len(rows),'checks':dict(total),'material':dict(materials),'anvil_issues':issues}
(root/f'evidence/intercity-road-{mode}-anvil-verified.json').write_text(json.dumps(out,indent=2)+'\n')
print({k:v for k,v in out.items() if k!='anvil_issues'})
print('first issues:',issues[:6])
if issues:raise SystemExit(1)
