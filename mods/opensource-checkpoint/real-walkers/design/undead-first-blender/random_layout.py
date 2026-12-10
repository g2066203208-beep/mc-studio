"""Stable per-seed torn profiles, with minimum 3D separation on the base cuboids."""
from math import dist
from random import Random

MIN_GAP=2.4 # base-skin pixels, measured between occupied sample centers
FOUR=[(-1,0),(1,0),(0,-1),(0,1)]
def points(w,h,r,ribs):
 # A stepped curving tear, not a checkerboard or full rectangle.
 cells=set()
 slope=r.choice((-1,1))*r.uniform(.11,.26)
 bias=r.uniform(-.32,.32)
 for y in range(h):
  t=y/(h-1)
  ctr=(w-1)/2+bias+(t-.5)*slope*(w-1)+r.uniform(-.40,.40)
  span=(w-1)*(.44+.47*(1-abs(2*t-1)))*.5
  for x in range(w):
   if abs(x-ctr)<=(span+.43+(r.uniform(-.26,.26))):cells.add((x,y))
 if not cells:return None
 connected={min(cells)}
 visit=list(connected)
 for x,y in visit:
  for dx,dy in FOUR:
   p=(x+dx,y+dy)
   if p in cells and p not in connected:connected.add(p);visit.append(p)
 cells=connected
 if len(cells)<max(10,int(w*h*.43)) or len(cells)>=w*h-1:return None
 bone_candidates={p for p in cells if sum((p[0]+dx,p[1]+dy) in cells for dx,dy in FOUR)>=3 and 0<p[1]<h-1}
 for x in range(w):
  col=(w//2+x)%w
  if sum(i==col for i,j in bone_candidates)>=3:break
 else:return None
 bone={(x,y) for x,y in bone_candidates if x==col}
 if ribs:
  bone.update((x,y) for x,y in bone_candidates if y%2==0 and abs(x-col)<=1)
 vals={}
 for x,y in cells:
  rim=not all((x+dx,y+dy) in cells for dx,dy in FOUR)
  vals[(x,y)]=('h' if (x+y)%4!=0 else 'b') if (x,y) in bone else (r.choice('rrds') if rim else r.choice('dds'))
 return vals

def coord(part,face,ij):
 pos,dims=part
 w,d,h=dims;i,j=(ij[0]+.5,ij[1]+.5)
 if face=='F':q=(i-w/2,-d/2,h/2-j)
 elif face=='B':q=(w/2-i,d/2,h/2-j)
 elif face=='R':q=(-w/2,d/2-i,h/2-j)
 else:q=(w/2,-d/2+i,h/2-j)
 return tuple(a+b for a,b in zip(pos,q))

def layout(seed,parts):
 r=Random(seed)
 for _ in range(35):
  mirror=r.choice((False,True))
  f=r.choice(('F','B'));other='B' if f=='F' else 'F'
  slots=[(1,(f,),5,6,6,8),(0,('R','L','F','B'),4,5,4,6),
         (2,('R','B') if f=='F' else ('R',),3,4,4,6),
         (3,('L',),3,4,4,6),
         (4 if mirror else 5,(other,),3,4,4,6),
         (5 if mirror else 4,('L','R'),3,4,4,6)]
  blocked=[]; allcuts=[{} for _ in parts];faces=[]
  for k,allowed,minw,maxw,minh,maxh in slots:
   body,d=parts[k]
   for _ in range(220):
    face=r.choice(allowed);fw=d[0] if face in 'FB' else d[1];fh=d[2]
    ww=r.randint(minw,min(maxw,fw));hh=r.randint(minh,min(maxh,fh))
    x=r.randint(0,fw-ww)
    if k==0 and face=='F':x=0 if mirror else fw-ww
    y=r.randint(1,max(1,fh-hh-1))
    if k in (2,3):y=r.randint(1,4) if (k==2)==mirror else r.randint(4,fh-hh)
    patch=points(ww,hh,r,k==1)
    if not patch:continue
    patch={(a+x,b+y):v for (a,b),v in patch.items()}
    coords=[coord(parts[k],face,q) for q in patch]
    if any(dist(v,q)<MIN_GAP for v in coords for q in blocked):continue
    allcuts[k][face]=patch;blocked+=coords;faces.append(face)
    break
   else: break
  if len(faces)==len(slots) and set(faces)==set('FBRL') and faces.count('F')<=2:return allcuts
 raise ValueError('Could not place a separated layout for seed '+str(seed))

def audit(seed,parts):
 cuts=layout(seed,parts);assert cuts==layout(seed,parts)
 occupied=[]; smallest=999.;bones=[]
 for part,cf in zip(parts,cuts):
  assert len(cf)==1
  for face,p in cf.items():
   xyz=[coord(part,face,q) for q in p]
   smallest=min([smallest]+[dist(v,o) for v in xyz for o in occupied])
   occupied.extend(xyz);bones.append(sum(v in 'hb' for v in p.values()))
 assert smallest>=MIN_GAP and min(bones)>=3
 return smallest
