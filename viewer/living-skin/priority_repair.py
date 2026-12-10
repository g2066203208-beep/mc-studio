"""Reproduce v3 priority review: 26 visually marked candidate sets and visible surface fallback."""
import csv,sys,collections,importlib
from pathlib import Path
import numpy as np
from PIL import Image
a=importlib.import_module('full-audit')
faces,rgba,eq=a.faces,a.rgba,a.eq
MARKS={80:[('H',1,3,1,1,1,2),('H',6,3,1,1,6,2),('B',1,4,2,1,1,3),('B',5,4,2,1,5,3)],283:[('H',1,3,1,1,1,2),('H',6,3,1,1,6,2)],405:[('H',0,1,2,2,2,2),('H',6,1,2,2,5,2)],623:[('H',1,6,2,1,3,6),('H',5,6,2,1,4,6)],919:[('H',1,4,2,2,3,4),('H',5,4,2,2,4,4)],1539:[('H',1,4,2,3,3,4),('H',5,4,2,3,4,4)],1615:[('H',1,4,2,1,3,4),('H',5,4,2,1,4,4)],1654:[('B',0,2,2,2,2,2),('B',6,2,2,2,5,2)],1673:[('H',1,5,2,1,3,5),('H',5,5,2,1,4,5)],1676:[('H',1,3,1,2,2,3),('H',6,3,1,2,5,3)],1702:[('H',1,4,2,1,3,4),('H',5,4,2,1,4,4)],1835:[('H',2,3,1,1,3,3),('H',5,3,1,1,4,3)],1995:[('H',0,3,3,1,3,3),('H',5,3,3,1,4,3)],1999:[('H',1,3,2,1,3,3),('H',5,3,2,1,4,3)],2006:[('H',1,2,1,1,2,2),('H',6,2,1,1,5,2)],2116:[('H',1,3,2,1,3,3),('H',5,3,2,1,4,3)],2168:[('H',2,4,1,1,3,4),('H',5,4,1,1,4,4)],2348:[('H',1,4,1,1,2,4),('H',6,4,1,1,5,4)],2428:[('H',1,4,2,1,3,4),('H',5,4,2,1,4,4)],2569:[('H',1,4,2,2,3,4),('H',5,4,2,2,4,4)],2584:[('H',0,3,3,2,3,3),('H',5,3,3,2,4,3)],2596:[('H',0,3,3,2,3,3),('H',5,3,3,2,4,3)],2607:[('H',2,2,1,2,3,2),('H',5,2,1,2,4,2)],2667:[('H',1,4,1,1,2,4),('H',6,4,1,1,5,4)],2769:[('H',1,4,2,2,3,5),('H',5,4,2,2,4,5)],2928:[('H',1,4,2,1,3,4),('H',5,4,2,1,4,4)]}
T=np.arange(240)/60
def save(f,path,w,h):
 path.parent.mkdir(parents=True,exist_ok=True);Image.fromarray(f.reshape(16,15,4*h,4*w,4).transpose(0,2,1,3,4).reshape(64*h,60*w,4)).save(path,compress_level=3)
def vis(p,face,fs):
 part,side,o,x,y,w,h=face;a=p[y:y+h,x:x+w,3]
 if o:return a>0
 of=next(q for q in fs if q[:3]==(part,side,True));return (a>0)&(p[of[4]:of[4]+h,of[3]:of[3]+w,3]<255)
def mark(p,d):
 part,x,y,w,h,lx,ly=d;bx,by,ox,oy=(8,8,40,8) if part=='H' else (20,20,20,36)
 base=p[by+y:by+y+h,bx+x:bx+x+w];outer=p[oy+y:oy+y+h,ox+x:ox+x+w]
 if np.all(outer[...,3]>0):X,Y=ox+x,oy+y;src=outer
 elif np.all(outer[...,3]==0) and np.all(base[...,3]>0):X,Y=bx+x,by+y;src=base
 else:return None
 lid=p[oy+ly,ox+lx] if p[oy+ly,ox+lx,3]>0 else p[by+ly,bx+lx]
 if lid[3]==0:return None
 src=np.repeat(np.repeat(src,4,0),4,1);phase=T%2.4;a=np.clip((phase-.7)/.085,0,1);b=np.clip((phase-.82)/.19,0,1);cl=a*a*(3-2*a)*(1-b*b*(3-2*b));cl[-1]=0
 q=np.clip((cl[:,None,None]*h-(np.arange(h*4)[None,:,None]+.5)/4)*4+.5,0,1);q[cl==0]=0;q[cl==1]=1
 f=np.broadcast_to(src,(240,*src.shape)).copy();f[...,:3]=np.rint(src[None,...,:3]*(1-q[...,None])+lid[None,None,None,:3]*q[...,None]).astype('uint8')
 return ((X,Y,w,h),f) if np.any(~eq(f,f[0])) else None
def surface(p,fs):
 ranked=[]
 for face in fs:
  part,side,o,x,y,w,h=face
  if side=='bottom' or (part in ('head','body') and side=='front') or w<2 or h<2:continue
  a=p[y:y+h,x:x+w];m=vis(p,face,fs)
  if m.sum()<4:continue
  pairs=[]
  for yy in range(h):
   for xx in range(w):
    if not m[yy,xx]:continue
    for dx,dy in [(1,0),(0,1)]:
     qx,qy=xx+dx,yy+dy
     if qx>=w or qy>=h or not m[qy,qx] or a[yy,xx,3]!=a[qy,qx,3]:continue
     d=np.abs(a[yy,xx,:3].astype(int)-a[qy,qx,:3]).sum()
     if d>=12:pairs.append((d,xx,yy,qx,qy))
  if pairs:ranked.append((len(pairs)*np.mean([z[0] for z in pairs]),face,pairs))
 for _,face,pairs in sorted(ranked,key=lambda z:z[0],reverse=True):
  part,side,o,x,y,w,h=face;a=p[y:y+h,x:x+w];src=np.repeat(np.repeat(a,4,0),4,1);f=np.broadcast_to(src,(240,*src.shape)).copy();used=set()
  for _,xx,yy,qx,qy in sorted(pairs,reverse=True):
   if (xx,yy) in used or (qx,qy) in used:continue
   used.update([(xx,yy),(qx,qy)]);q=(.5-.5*np.cos(T*2*np.pi/4))*.8;q[-1]=0
   sl=(slice(yy*4,(yy+1)*4),xx*4+3) if qx!=xx else (yy*4+3,slice(xx*4,(xx+1)*4))
   orig=f[(0,*sl,slice(0,3))].astype(float);dest=a[qy,qx,:3].astype(float);weight=q.reshape((240,)+(1,)*orig.ndim)
   f[(slice(None),*sl,slice(0,3))]=np.rint(orig[None]*(1-weight)+dest*weight).astype('uint8')
  if np.any(~eq(f,f[0])):return (x,y,w,h),f
 return None
def run(root,queue,out):
 out.mkdir(parents=True,exist_ok=True);rows=(root/'manifest.tsv').read_text().splitlines();ids=[int(r['id']) for r in csv.DictReader(queue.open(),delimiter='\t') if r['priority']=='0'];report=[]
 for i in ids:
  id,model,state,old=rows[i+1].split('\t');p=rgba(root/'skin'/f'{i}.png');fs=faces(model=='slim');rects=[];assets=[];kind='unresolved'
  if i in MARKS:
   hits=[mark(p,d) for d in MARKS[i]]
   if all(h is not None for h in hits):assets=hits;kind='eye-blink-reviewed-draft'
  if not assets:
   v=surface(p,fs)
   if v:assets=[v];kind='visible-surface-draft'
  if assets:
   for j,(r,f) in enumerate(assets):
    x,y,w,h=r;src=np.repeat(np.repeat(p[y:y+h,x:x+w],4,0),4,1);assert np.all(f[...,3]==src[...,3]) and np.all(eq(f[0],src)) and np.all(eq(f[-1],src)) and np.any(~eq(f,f[0]));save(f,out/'patch'/id/f'{j}.png',w,h);rects.append(','.join(map(str,r)))
   rows[i+1]='\t'.join([id,model,kind,';'.join(rects)])
  report.append([id,model,kind,len(rects),state])
 (out/'manifest.tsv').write_text('\n'.join(rows)+'\n');(out/'priority-results.tsv').write_text('id\tmodel\tresult\tpatches\tprevious\n'+'\n'.join('\t'.join(map(str,r)) for r in report)+'\n');print(dict(collections.Counter(r[2] for r in report)))
if __name__=='__main__':run(*map(Path,sys.argv[1:]))
