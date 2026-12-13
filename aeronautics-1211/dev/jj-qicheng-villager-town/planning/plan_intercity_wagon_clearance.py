"""Find continuous five-wide body clearance and only propose local shoulder repairs."""
from collections import Counter
from functools import lru_cache
from itertools import count
from pathlib import Path
import heapq,json,math,sys
w=Path(sys.argv[1]);sys.path.insert(0,sys.argv[2])
from read_saved_block import read_chunk
e=w/'evidence';r=w/'saves/Qicheng/region'
paved={}
for l in (e/(sys.argv[3] if len(sys.argv)>3 else 'intercity-verified-paving.tsv')).read_text().splitlines():
 x,z,h=map(int,l.split());paved[x,z]=h
@lru_cache(160)
def c(x,z):
 try:return {s['Y']:s.get('block_states') for s in read_chunk(r,x,z)['sections']}
 except (OSError,KeyError,ValueError):return {}
def block(x,y,z):
 a=c(x//16,z//16).get(y//16)
 if not a:return ('minecraft:air',False)
 p=a['palette']; n=max(4,(len(p)-1).bit_length())
 j,k=divmod((y%16)*256+(z%16)*16+x%16,64//n)
 v=p[0 if len(p)==1 else (a['data'][j]>>(k*n))&((1<<n)-1)]
 return (v['Name'],v.get('Properties',{}).get('waterlogged')=='true')
def ground(n):return n in ('grass_block','dirt','coarse_dirt','stone','andesite','granite','diorite','tuff','sand','gravel','mud','clay','moss_block','rooted_dirt','podzol','calcite','dripstone_block','sandstone')
def clear(n):return n.endswith('air') or n.endswith('_leaves') or n in ('short_grass','tall_grass','fern','large_fern','dandelion','poppy','azure_bluet','oxeye_daisy','cornflower','blue_orchid','allium','lilac','rose_bush','peony','sunflower','pink_petals','brown_mushroom','red_mushroom','dead_bush','snow','vine','lily_pad','sugar_cane','orange_tulip','pink_tulip','red_tulip','white_tulip')
def road(n):return n in ('polished_andesite','polished_andesite_slab','tuff_bricks','tuff_brick_slab')
@lru_cache(60000)
def acceptable(x,z,h):
 old=paved.get((x,z))
 if old is not None and abs(old-h)<=1:return (0,0)
 if not (-8655<=x<=-4100 and 12160<=z<=12850):return None
 if old is not None and abs(old-h)>2:return None
 y=(h+1)//2; wet=False; traced=False
 for k in range(y-5,y+5):
  n,logged=block(x,k,z)
  if not n.startswith('minecraft:'):return None
  n=n[10:]; liquid=logged or n in ('water','seagrass','tall_seagrass','bubble_column')
  if liquid:
   if k>=y:return None
   wet=True;traced=True
  elif ground(n) or road(n):
   if k>y+3:return None
   if k<=y:traced=True
  elif not clear(n) and k>=y-1:return None
 if not traced:return None
 return (7 if old is None else 4,int(wet))
steps=((1,0),(-1,0),(0,1),(0,-1))
@lru_cache(60000)
def center_height(x,z):
 direct=paved.get((x,z))
 if direct is not None:return direct
 near=[]
 for dx in range(-6,7):
  for dz in range(-6,7):
   a=paved.get((x+dx,z+dz))
   d=dx*dx+dz*dz
   if a is not None and d<=36:near.append((d,a))
 for _,h in sorted(near):
  if acceptable(x,z,h) is not None:return h
 return None
starts=[(x,z)for x,z in paved if -4091<=x<=-4085 and z==12465]
end={(x,z)for x,z in paved if -8673<=x<=-8666 and 12598<=z<=12602}
target=min(end,key=lambda q:math.dist(q,(-8670,12600)))
def estimate(x,z):return abs(x-target[0])+abs(z-target[1])-4
queue=[];cost={};prev={};needed={};serial=count()
for x,z in starts:
 t=x,z,0,1;cost[t]=0;heapq.heappush(queue,(estimate(x,z),next(serial),0,t))
done=None
while queue:
 _,_,d,t=heapq.heappop(queue)
 if d!=cost[t]:continue
 x,z,px,pz=t
 if (x,z) in end:done=t;break
 for dx,dz in steps:
  if px*dx+pz*dz<0:continue
  u,v=x+dx,z+dz
  h=center_height(u,v)
  if h is None or abs(h-center_height(x,z))>1:continue
  requirements=[];extra=0
  center=acceptable(u,v,h)
  if center is None:continue
  if (u,v) not in paved:requirements.append((u,v,h,center[1]));extra+=center[0]
  lanes={(u-i*dz,v+i*dx) for i in (-2,-1,1,2)}
  if px*dx+pz*dz==0:
   lanes.update((u-i*pz,v+i*px) for i in (-1,1))
  for a,b in lanes:
   radial=max(abs(a-u),abs(b-v))
   existing=paved.get((a,b))
   if existing is not None and abs(existing-h)<=radial:continue
   ok=acceptable(a,b,h)
   if ok is None:break
   score,wet=ok
   if score:requirements.append((a,b,h,wet));extra+=score
  else:
   q=(u,v,dx,dz);value=d+1+extra+(.18 if (dx,dz)!=(px,pz) else 0)
   if value>=cost.get(q,float('inf')):continue
   prev[q]=t;cost[q]=value;needed[q]=requirements
   heapq.heappush(queue,(value+estimate(u,v),next(serial),value,q))
if done is None:
 print('No viable five-wide route even with local shoulder adjustments;',len(cost),'steering states;',
       'westmost',min((x,z) for x,z,dx,dz in cost))
 raise SystemExit(2)
wants={};p=[];t=done
while t in prev:
 p.append(t[:2])
 for a,b,h,wet in needed[t]:
  wants.setdefault((a,b),[]).append((h,wet))
 t=prev[t]
p.append(t[:2]);p.reverse()
fix=[];conflicts=[]
for (x,z),v in wants.items():
 hi,lo=max(h for h,b in v)-1,min(h for h,b in v)+1
 if hi>lo:conflicts.append([x,z,v]);continue
 desired=sorted(h for h,b in v)[len(v)//2]
 h=max(hi,min(lo,desired))
 if acceptable(x,z,h) is None:
  options=[k for k in range(hi,lo+1) if acceptable(x,z,k) is not None]
  if not options:conflicts.append([x,z,v]);continue
  h=min(options,key=lambda k:abs(k-desired))
 wet=acceptable(x,z,h)[1]
 fix.append([x,z,h,1,wet,int((x,z) in paved)])
assert len(fix)<1200, 'proposed widening should be small and local'
(e/'intercity-shoulder-clearance-plan.json').write_text(json.dumps(dict(
 path_nodes=len(p),repair_cells=len(fix),conflicting_requirements=conflicts,
 note='finishing pass only, geometry not an actual wagon run'),indent=2)+'\n')
(w/'planning/intercity-road-repair5.tsv').write_text(''.join('\t'.join(map(str,q))+'\n' for q in fix))
(e/'intercity-wagon-shoulder-guideline.json').write_text(json.dumps([[i,x,z,center_height(x,z)] for i,(x,z) in enumerate(p)],separators=(',',':'))+'\n')
print(len(p),len(fix),len(conflicts))
