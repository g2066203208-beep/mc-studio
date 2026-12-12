"""Find and stage a multi-pad, terrain-following foundation in the existing JJ QA save."""
import heapq, json, math
from collections import deque,defaultdict
from pathlib import Path

from scipy import ndimage as nd
import numpy as np

DATA=Path('jj-city-savanna-qa-bound.json')
STABLE={'snow_block','stone','dripstone_block','coarse_dirt','podzol','grass_block','mossy_cobblestone','packed_ice','copper_ore','iron_ore','ice'}
DIRS=((1,0),(-1,0),(0,1),(0,-1))
LIFT=12 # max four blocks of foundation, measured from top of natural ground
data=json.loads(DATA.read_text())
district=set(map(tuple,data['district']))
r0={(x,z):(y,a,b) for x,z,y,a,b in data['columns']}
def stable(p):
 y,a,b=r0[p]
 return (b if a in ('short_grass','dandelion','poppy') else a) in STABLE
def filter_region(cx,cz):
 return {p:r0[p][0]-(r0[p][1] in ('short_grass','dandelion','poppy')) for p in r0 if abs(p[0]-cx)<=65 and abs(p[1]-cz)<=65
         and (p[0]//16,p[1]//16) in district and stable(p)}
def near(x,z):
 return [(x+dx,z+dz) for dx,dz in DIRS]
def bed3(x,z):
 return [(x+dx,z+dz) for dx in [-1,0,1] for dz in [-1,0,1]]
def steps(start,lanes,g):
 q=[(0,*start,0)]; costs={(*start,0):0}; prev={(*start,0):None}
 best={}
 while q:
  d,x,z,y,last=heapq.heappop(q); cur=(x,z,y,last)
  if costs.get(cur)!=d:continue
  best.setdefault((x,z,y),cur)
  for a,b in near(x,z):
   for k in lanes.get((a,b),()):
    if abs(k-y)>1 or k!=y and last:continue
    n=(a,b,k,int(k!=y)); w=d+12+(k!=y)*4+int(k-2*(g[a,b]+1))
    if w<costs.get(n,1e20):
     costs[n]=w;prev[n]=cur;heapq.heappush(q,(w,*n))
 return best,prev,costs
def build_suggest(cx,cz):
 g=filter_region(cx,cz)
 lanes={}
 for x,z in g:
  adj=bed3(x,z)
  if not all(p in g for p in adj):continue
  low,high=min(g[p] for p in adj),max(g[p] for p in adj)
  seq=range(2*(high+1)+1,2*(low+1)+LIFT+1)
  if seq:lanes[x,z]=seq
 if not lanes:return
 pads=[]
 for h in range(min(g.values())+1,max(g.values())+4):
  ar=np.zeros((131,131),dtype=bool)
  for (x,z),y in g.items():
   if h-7<=y<=h-2:ar[z-cz+65,x-cx+65]=True
  fit=nd.binary_opening(ar,structure=np.ones((5,5)))
  labels,n=nd.label(fit); nums=np.bincount(labels.ravel())
  for i in range(1,n+1):
   if nums[i]<70:continue
   zz,xx=np.where(labels==i)
   # Cap each pad across its major direction rather than fuse the whole city flat.
   full={(int(x)+cx-65,int(z)+cz-65) for x,z in zip(xx,zz)}
   ctr=(int(xx.mean())+cx-65,int(zz.mean())+cz-65)
   full={p for p in full if math.dist(ctr,p)<=24}
   if len(full)<70:continue
   options=[(*p,2*h) for p in full if 2*h in lanes.get(p,())]
   if options:
    pads.append((full,2*h,ctr,options))
 pads.sort(key=lambda p:len(p[0]),reverse=True)
 variants=[]
 for p0 in pads[:15]:
  root=min(p0[3],key=lambda e:math.dist(e[:2],p0[2]))
  reached,prev,costs=steps(root,lanes,g)
  if len(reached)<128:continue
  picks=[(p0,[root])]
  occupancy=set(p0[0]); center_deck={root[:2]:root[2]}
  options=[]
  for p in pads:
   if p is p0 or math.dist(p[2],p0[2])<11:continue
   ends=[reached[e] for e in p[3] if e in reached]
   if not ends:continue
   n=min(ends,key=costs.get); path=[]
   while n is not None:
    path.append(n[:3]);n=prev[n]
   path.reverse()
   if len(path)<9 or len(path)>180:continue
   result=(len(p[0])-len(path)*.45,p,path)
   options.append(result)
  for _,p,path in sorted(options,key=lambda x:x[0],reverse=True):
   if len(picks)>=7:break
   if any(math.dist(p[2],old[2])<11 for old,_ in picks):continue
   if len(occupancy & p[0])>len(p[0])/5:continue
   if any((x,z) in center_deck and center_deck[x,z]!=h for x,z,h in path):continue
   if any((x,z) in p[0] and p[1]!=h and abs(p[1]-h)>1 for (x,z),h in center_deck.items()):continue
   
   picks.append((p,path)); occupancy|=p[0]
   center_deck.update({(x,z):h for x,z,h in path})
  if len(picks)<3:continue
  # Use paths as the authority at transitions; pads fill outside that strip.
  surface={};priority={}
  def place(p,y,rank,kind):
   if p not in g or not 2*(g[p]+1)+1<=y<=2*(g[p]+1)+LIFT:return
   if rank<priority.get(p,999):
    priority[p]=rank;surface[p]=(y,kind)
  for p,path in picks:
   for x,z,y in path:
    for a,b in bed3(x,z):place((a,b),y,abs(a-x)+abs(b-z),'road')
  for i,(p,path) in enumerate(picks):
   for pos in p[0]:place(pos,p[1],10,f'pad{i}')
  # Recheck true adjacent floor tops after all strips and pads overlap.
  start=root[:2];seen={start};walk=deque(seen)
  while walk:
   x,z=walk.popleft()
   for pos in near(x,z):
    if pos not in seen and pos in surface and abs(surface[pos][0]-surface[x,z][0])<=1:
     seen.add(pos);walk.append(pos)
  complete=defaultdict(int)
  for p,(_,kind) in surface.items():
   if p in seen:complete[kind]+=1
  keep=sum(v>=50 for k,v in complete.items() if k.startswith('pad'))
  if keep<3:continue
  variants.append((len(seen),keep,root,{p:surface[p] for p in seen},complete))
 return max(variants,key=lambda q:q[:2]) if variants else None

options=[]
for cx,cz in [(1920,-11058),(1920,-11047),(1900,-11058),(1950,-11058)]:
 p=build_suggest(cx,cz)
 if p:options.append((p,(cx,cz)))
 print((cx,cz),None if not p else (p[0],p[1],p[2],dict(p[4])),flush=True)
if not options:raise SystemExit('No connected multi-pad foundation passed')
best,(cx,cz)=max(options,key=lambda x:x[0][:2]);n,k,root,surface,complete=best
Path('jj-city-savanna-floor.json').write_text(json.dumps({'survey_center':[cx,cz],'root':root,'floors':[[*p,y,typ] for p,(y,typ) in sorted(surface.items())],
 'counts':complete,'bounds':[min(x for x,z in surface),min(z for x,z in surface),max(x for x,z in surface),max(z for x,z in surface)]},indent=1))
