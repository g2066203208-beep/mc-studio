#!/usr/bin/env python3
"""Read-only native template audit and lossless two-chunk split. Drafts, not finished buildings."""
import argparse, collections, copy, hashlib, json
from pathlib import Path
import nbtlib
from nbtlib import Compound, Int, List, File
ROOT=Path('projects/aerogarage-townscape')
SOURCE=ROOT/'pack/data/aerogarage/structure/townscape_20261206.nbt'
EXPECTED='d131e555116e685b194c2aed8c2bcf9a16e78b730dffe6a7dc5f49866226ab09'
AIR={'minecraft:air','minecraft:cave_air','minecraft:void_air'}
def pos(b):return tuple(map(int,b['pos']))
def digest(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def state(b,palette):return palette[int(b['state'])]
def name(b,palette):return str(state(b,palette)['Name'])
def state_json(b,palette):
 s=state(b,palette);return {'id':str(s['Name']),'properties':{str(k):str(v) for k,v in s.get('Properties',{}).items()}}
def run(out):
 assert digest(SOURCE)==EXPECTED,'Original hash changed'
 n=nbtlib.load(SOURCE);assert tuple(map(int,n['size']))==(32,16,16)
 assert 'palette' in n and 'palettes' not in n
 assert not n.get('entities'), 'Entity relocation needs explicit migration'
 palette=n['palette'];blocks=n['blocks'];at={pos(b):b for b in blocks}
 assert len(at)==len(blocks)
 solid={p:b for p,b in at.items() if name(b,palette) not in AIR}
 out.mkdir(parents=True,exist_ok=True)
 report={'source_sha256':EXPECTED,'source_size':list(map(int,n['size'])),'world_origin':[16,70,0],'stored_positions':len(blocks),'non_air':len(solid),'entities':sum('nbt'in b for b in blocks),'plots':[]}
 # Coordinate adjacency is evidence of contact, not proof that faces are attached.
 seam=[]
 for y in range(16):
  for z in range(16):
   a=solid.get((15,y,z));b=solid.get((16,y,z))
   if a is not None and b is not None:
    seam.append({'y':y,'z':z,'left':state_json(a,palette),'right':state_json(b,palette)})
 report['seam_contacts']=seam
 report['seam_contacts_by_height']=dict(sorted(collections.Counter(x['y'] for x in seam).items()))
 restored={}
 for label,x0 in [('west',0),('east',16)]:
  chosen=[b for b in blocks if x0<=pos(b)[0]<x0+16]
  # Preserve full root metadata, palette state indexes, typed block entity NBT and air.
  part=copy.deepcopy(n);part['size']=List[Int]([16,16,16]);part['blocks']=List[Compound]()
  for b in chosen:
   c=copy.deepcopy(b);x,y,z=pos(b);c['pos']=List[Int]([x-x0,y,z]);part['blocks'].append(c)
  file=out/f'{label}_chunk_draft.nbt';part.save(file,gzipped=True)
  verify=nbtlib.load(file);assert list(map(int,verify['size']))==[16,16,16]
  for b in verify['blocks']:
   p=pos(b);orig=(p[0]+x0,p[1],p[2]);c=copy.deepcopy(b);c['pos']=List[Int](orig);assert c==at[orig],f'NBT changed {orig}';assert orig not in restored;restored[orig]=c
  local={p:b for p,b in solid.items() if x0<=p[0]<x0+16}
  byy=collections.Counter(p[1] for p in local)
  floor=[{'x':x-x0,'z':z,'id':name(local[(x,0,z)],palette)} for x in range(x0,x0+16) for z in range(16) if (x,0,z)in local]
  border=[{'pos':[x-x0,y,z],**state_json(b,palette)} for (x,y,z),b in sorted(local.items()) if x in (x0,x0+15) and y>0]
  heights=[[max((y for y in range(16) if (x+x0,y,z)in local),default=-1) for x in range(16)] for z in range(16)]
  specials=[{'pos':[x-x0,y,z],**state_json(b,palette),'block_entity':str(b.get('nbt',{}).get('id',''))} for (x,y,z),b in sorted(local.items()) if 'nbt'in b or any(t in name(b,palette) for t in ('door','stairs','bed','refrigerator','sign','seat','tablecloth'))]
  report['plots'].append({'id':label,'world_origin':[16+x0,70,0],'size':[16,16,16],'sha256':digest(file),'non_air':len(local),'stored_positions':len(chosen),'block_entities':sum('nbt'in b for b in chosen),'ground_occupied':len(floor),'ground_materials':dict(collections.Counter(x['id'] for x in floor)),'ground_missing':[[x,z] for z in range(16) for x in range(16) if (x+x0,0,z) not in local],'height_counts':dict(sorted(byy.items())),'material_counts':dict(collections.Counter(name(b,palette) for b in local.values()).most_common()),'boundary_above_ground':border,'height_map':heights,'specials':specials})
 assert restored==at and sum(p['block_entities'] for p in report['plots'])==27
 report['roundtrip_exact']=True
 (out/'audit.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
 print('SOURCE',json.dumps({k:report[k] for k in ('source_size','non_air','stored_positions','entities','seam_contacts_by_height','roundtrip_exact')}))
 for p in report['plots']:
  print('PLOT',json.dumps({k:p[k] for k in ('id','world_origin','size','non_air','stored_positions','block_entities','ground_occupied','ground_materials','height_counts')},ensure_ascii=False))
  print('HEIGHT_MAP',p['id']);print('\n'.join(' '.join(f'{y:2d}' for y in row) for row in p['height_map']))
  print('SPECIALS',p['id'],json.dumps(p['specials'],ensure_ascii=False))
 print('SEAM',json.dumps(seam,ensure_ascii=False))
 print('PASS split into two exactly 16x16 plots; recombination preserves every typed block and block entity')
 return report
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--out',type=Path,default=Path('dist/townscape-chunk-plots'));run(p.parse_args().out)
