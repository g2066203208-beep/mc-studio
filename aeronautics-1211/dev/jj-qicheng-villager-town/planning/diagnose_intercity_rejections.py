"""Classify worksite guards from the saved road and native block palettes."""
from collections import Counter
from functools import lru_cache
from pathlib import Path
import csv,json,sys
r=Path(sys.argv[1]);sys.path.insert(0,sys.argv[2])
from read_saved_block import read_chunk
e=r/'evidence'
if not (e/'intercity-road-full-proof.txt').is_file():raise SystemExit('wait for normal construction save')
reg=r/'saves/Qicheng/region'
@lru_cache(128)
def chunk(x,z):
    return {s['Y']:s.get('block_states') for s in read_chunk(reg,x,z)['sections']}
def item(x,y,z):
    h=chunk(x//16,z//16).get(y//16)
    if not h:return 'minecraft:air'
    p=h['palette']; n=max(4,(len(p)-1).bit_length())
    j,k=divmod((y%16)*256+(z%16)*16+(x%16),64//n)
    return p[0 if len(p)==1 else (h['data'][j]>>(n*k))&((1<<n)-1)]['Name']
report=[]; summary=Counter()
for row in csv.DictReader((e/'intercity-road-full-audit.tsv').open(),delimiter='\t'):
    if row['outcome']=='verified':continue
    x,z,h=map(int,(row['x'],row['z'],row['floor2']))
    y=(h+1)//2
    names=[item(x,t,z) for t in range(y-6,y+7)]
    traits={p.split(':',1)[-1] for p in names}
    if row['outcome']=='protected_-2':kind='animal_or_player'
    elif traits&{'water','lava'}:kind='fluid'
    elif any(p.endswith(('_log','_wood','_roots','_stem')) for p in traits):kind='tree_or_timber'
    elif not set(names).issubset({'minecraft:'+p for p in ('air','cave_air','void_air','grass_block','dirt','coarse_dirt','stone','andesite','granite','diorite','tuff','sand','gravel','mud','clay','moss_block','rooted_dirt','podzol','calcite','dripstone_block','sandstone','short_grass','tall_grass','fern','large_fern','sunflower','snow','polished_andesite','tuff_bricks','polished_andesite_slab','tuff_brick_slab')}):
        kind='needs_material_review'
    else:kind='grade_or_support'
    summary[kind]+=1
    report.append({'xyz':[x,y,z],'guard':row['outcome'],'class':kind,'palette':sorted(set(names))})
out={'counts':dict(summary),'blocked_columns':report}
(e/'intercity-protected-column-diagnostics.json').write_text(json.dumps(out,ensure_ascii=False,indent=2)+'\n')
print(summary)
