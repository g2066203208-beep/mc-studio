"""Verify actual paved heights, overhead, and uninterrupted on-road alternatives."""
from collections import Counter
from functools import lru_cache
from pathlib import Path
import csv,heapq,json,math,sys
w=Path(sys.argv[1]);sys.path.insert(0,sys.argv[2])
from read_saved_block import read_chunk
e=w/'evidence'; reg=w/'saves/Qicheng/region'
assert (e/'intercity-road-full-proof.txt').is_file() and (e/'intercity-road-repair-proof.txt').is_file()
@lru_cache(96)
def c(x,z):
 return {s['Y']:s.get('block_states') for s in read_chunk(reg,x,z)['sections']}
def block(x,y,z):
 a=c(x//16,z//16).get(y//16)
 if not a:return {'Name':'minecraft:air'}
 p=a['palette']; n=max(4,(len(p)-1).bit_length())
 j,k=divmod((y%16)*256+(z%16)*16+x%16,64//n)
 return p[0 if len(p)==1 else (a['data'][j]>>(k*n))&((1<<n)-1)]
def read(stage):
 return {(int(r['x']),int(r['z'])):r for r in csv.DictReader((e/f'intercity-road-{stage}-audit.tsv').open(),delimiter='\t')}
before=read('full');after=read('repair');finish=read('repair2') if (e/'intercity-road-repair2-proof.txt').is_file() else {}
extra=read('repair3') if (e/'intercity-road-repair3-proof.txt').is_file() else {}
last=read('repair4') if (e/'intercity-road-repair4-proof.txt').is_file() else {}
shoulder=read('repair5') if (e/'intercity-road-repair5-proof.txt').is_file() else {}
saved={};invalid=Counter(); still=[]
for (x,z) in dict.fromkeys([*before,*finish,*extra,*last,*shoulder]):
 row=before.get((x,z))
 q=x,z
 a=after.get(q)
 f=finish.get(q);r3=extra.get(q);r4=last.get(q);r5=shoulder.get(q)
 candidates=[r for r in (r5,r4,r3,f,a,row) if r and r['outcome']=='verified']
 if not candidates:
  most=r5 or r4 or r3 or f or a or row
  still.append([x,z,most['outcome']]);continue
 ok=False
 for r in candidates:
  h,edge=map(int,(r['floor2'],r['border']))
  y=(h+1)//2;slab=h%2==1
  want=('tuff_brick_slab' if slab else 'tuff_bricks') if edge else 'polished_andesite'+('_slab' if slab else '')
  actual=block(x,y,z)
  if actual['Name']!='minecraft:'+want or slab and actual.get('Properties',{}).get('type')!='bottom':
   continue
  if any(block(x,t,z)['Name'] not in ('minecraft:air','minecraft:cave_air','minecraft:void_air') for t in range(y+1,y+4)):
   continue
  saved[q]=h
  ok=True;break
 if not ok:invalid['saved block or headroom differs']+=1
def test(required_shoulder):
 start_candidates=((x,z) for x,z in saved if -4091<=x<=-4085 and z==12465)
 end_candidates={(x,z) for x,z in saved if -8673<=x<=-8666 and 12598<=z<=12602}
 # The cart margin checks two opposite shoulder paths at each new step;
 # this is geometric clearance only, not proof that a wagon has driven it.
 def margin(q,dx,dz):
  x,z=q
  return all((x-i*dz,z+i*dx) in saved and abs(saved[x-i*dz,z+i*dx]-saved[q])<=1 for i in range(-required_shoulder,required_shoulder+1))
 starts=list(start_candidates)
 if not starts or not end_candidates:return None,0,None
 target=min(end_candidates,key=lambda p:math.dist(p,(-8670,12600)))
 Q=[]; dist={p:0 for p in starts}; prev={}
 for p in starts:heapq.heappush(Q,(math.dist(p,target),p))
 while Q:
  _,p=heapq.heappop(Q)
  if p in end_candidates:
   path=[p]
   while p in prev:p=prev[p];path.append(p)
   return path[::-1],len(dist),None
  for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
   v=p[0]+dx,p[1]+dz
   if v not in saved or abs(saved[v]-saved[p])>1 or not margin(v,dx,dz):continue
   alt=dist[p]+1
   if alt>=dist.get(v,float('inf')):continue
   dist[v]=alt;prev[v]=p;heapq.heappush(Q,(alt+math.dist(v,target),v))
 return None,len(dist),min(dist,key=lambda p:p[0])
walk,n,ahead=test(0);corridor,m,wagenfront=test(2);minimum,small,smallfront=test(1)
o={'saved_pavement_with_headroom':len(saved),'audited_candidates':len(set(before)|set(finish)|set(extra)|set(last)|set(shoulder)),
   'missing_or_protected':len(still),'anvil_conflicts':dict(invalid),
   'pure_pavement_connected_for_walking':bool(walk),'pavement_nodes_reached_walking':n,'first_walk_frontier':ahead,
   'five_wide_margin_path_exists':bool(corridor),'three_wide_margin_path_exists':bool(minimum),'three_wide_reached_nodes':small,'three_wide_end_of_reach':smallfront,'margin_nodes_reached':m,'first_cart_clearance_frontier':wagenfront,
   'walk_nodes':len(walk or []),'margin_nodes':len(corridor or []),'blocked_examples':still[:60],
   'real_walk_or_cart_test_passed':False}
(e/'intercity-repaired-saved-surface.json').write_text(json.dumps(o,indent=2)+'\n')
# Only write geometry candidates. The benchmark still requires a native check
# and an explicit approved manifest; connectivity alone does not attest gameplay.
if walk or corridor:
 def rows(q):
  return [[i,x,z,saved[x,z]] for i,(x,z) in enumerate(q)] if q else None
 (e/'intercity-native-path-candidates.json').write_text(json.dumps(dict(
     walk=rows(walk), margin=rows(corridor), minimum=rows(minimum), geometry_only=True))+'\n')
(e/'intercity-verified-paving.tsv').write_text(''.join(f'{x}\t{z}\t{h}\n' for (x,z),h in saved.items()))
print({k:v for k,v in o.items() if k!='blocked_examples'})
