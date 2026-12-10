"""Audit every 240-frame draft patch against the unchanged 64x64 original; generate repairs separately."""
import argparse,csv,json,collections
from pathlib import Path
import numpy as np
from PIL import Image

def faces(slim):
 out=[]
 for part,x,y,ox,oy,w,h,d in [('head',0,0,32,0,8,8,8),('body',16,16,16,32,8,12,4),('right_arm',40,16,40,32,3 if slim else 4,12,4),('left_arm',32,48,48,48,3 if slim else 4,12,4),('right_leg',0,16,0,32,4,12,4),('left_leg',16,48,0,48,4,12,4)]:
  for o,X,Y in [(False,x,y),(True,ox,oy)]:
   for side,a,b,c,e in [('top',X+d,Y,w,d),('bottom',X+d+w,Y,w,d),('right',X,Y+d,d,h),('front',X+d,Y+d,w,h),('left',X+d+w,Y+d,d,h),('back',X+2*d+w,Y+d,w,h)]:out.append((part,side,o,a,b,c,e))
 return out

def rgba(p):return np.array(Image.open(p).convert('RGBA'))
def eq(a,b):return np.all((a==b)|((a[...,3:4]==0)&(b[...,3:4]==0)),axis=-1)
def frames(a,w,h):return a.reshape(16,4*h,15,4*w,4).transpose(0,2,1,3,4).reshape(240,4*h,4*w,4)
def save(f,p,w,h):
 p.parent.mkdir(parents=True,exist_ok=True)
 Image.fromarray(f.reshape(16,15,4*h,4*w,4).transpose(0,2,1,3,4).reshape(64*h,60*w,4)).save(p,compress_level=3)
def audit(root,out,original,repair=False,overlay=None):
 out.mkdir(parents=True,exist_ok=True)
 lines=(root/'manifest.tsv').read_text().splitlines()
 assert lines[0]=='LS-CORPUS-1\t60\t240\t15\t4' and len(lines)==2986
 counts=collections.Counter();flags=collections.Counter();skins=[];patches=[];alpha=[];loops=[]
 for idx,line in enumerate(lines[1:]):
  id,model,state,regions=line.split('\t');i=int(id);assert i==idx;fs=faces(model=='slim');p=rgba(root/'skin'/f'{i}.png');issues=set();mask=np.zeros((64,64),bool);n=visible=head=0
  if original and (root/'skin'/f'{i}.png').read_bytes()!=(original/'skin'/f'{i}.png').read_bytes():issues.add('source_mismatch')
  for j,r in enumerate(regions.split(';') if regions else []):
   x,y,w,h=map(int,r.split(','));n+=1;ff=[]
   if not(0<=x<64 and 0<=y<64 and w>0 and h>0 and x+w<=64 and y+h<=64):issues.add('bad_bounds');continue
   face=next((f for f in fs if f[3]<=x and f[4]<=y and x+w<=f[3]+f[5] and y+h<=f[4]+f[6]),None)
   if not face:ff.append('cross_uv_face')
   if mask[y:y+h,x:x+w].any():ff.append('overlap')
   mask[y:y+h,x:x+w]=True
   srcfile=root/'patch'/id/f'{j}.png'
   if overlay and (overlay/id/f'{j}.png').exists():srcfile=overlay/id/f'{j}.png'
   try:a=rgba(srcfile)
   except OSError:issues.add('bad_png');continue
   if a.shape!=(64*h,60*w,4):issues.add('bad_dimensions');continue
   f=frames(a,w,h);src=np.repeat(np.repeat(p[y:y+h,x:x+w],4,0),4,1)
   if not np.all(f[...,3]==src[...,3]):
    ff.append('alpha_mismatch')
    if repair:
     c=f.copy();c[...,3]=src[...,3];c=np.where(src[None,...,3:4]==0,src[None],c)
     if np.any(~eq(c,c[0])) and np.any(np.all(eq(c,src),axis=(1,2))):
      save(c,out/'repaired-patches'/id/f'{j}.png',w,h);alpha.append([i,j]);f=c
   neutral=int(np.sum(np.all(eq(f,src),axis=(1,2))))
   if not neutral:ff.append('no_neutral_frame')
   moving=np.any(~eq(f,f[0]),axis=0);m=np.ones((4*h,4*w),bool);part=side='unknown';outer=False
   if not moving.any():ff.append('constant_patch')
   if face:
    part,side,outer,fx,fy,fw,fh=face
    if not outer:
     of=next(q for q in fs if q[:3]==(part,side,True));ox=of[3]+x-fx;oy=of[4]+y-fy;m=~np.repeat(np.repeat(p[oy:oy+h,ox:ox+w,3]==255,4,0),4,1)
     if moving.any() and not (moving&m).any():ff.append('fully_occluded')
     elif (moving&~m).any():ff.append('partly_occluded')
    head+=part=='head' and side=='front'
   visible+=bool((moving&m).any());g=f.astype(np.int16);seam=float(np.abs(g[-1]-g[0]).mean());peak=float(np.abs(np.diff(g,axis=0)).mean(axis=(1,2,3)).max())
   if seam>4 and seam>1.75*peak:ff.append('loop_jump')
   issues.update(ff);patches.append([i,j,model,state,part,side,int(outer),r,int(moving.sum()),neutral,round(seam,3),';'.join(ff)])
   if repair and set(ff)&{'loop_jump','no_neutral_frame'} and np.all(f[...,3]==src[...,3]):
    t=np.arange(240);q=np.minimum(np.minimum(t,239-t)/18,1);q=.5-.5*np.cos(np.pi*q)
    c=np.rint(src[None]+(f.astype(float)-src[None])*q[:,None,None,None]).astype(np.uint8)
    assert np.all(c[...,3]==src[...,3]) and np.all(eq(c[0],src)) and np.all(eq(c[-1],src))
    if np.any(~eq(c,c[0])):save(c,out/'repaired-patches'/id/f'{j}.png',w,h);loops.append([i,j])
  if not n:issues.add('missing_motion')
  if n and not visible:issues.add('no_visible_motion')
  if state in ('candidate-eye','fallback-eye'):
   issues.add('semantic_eye_review')
   if not head:issues.add('no_front_head_eye')
  if state.startswith('surface-only'):issues.add('eyes_unmarked')
  if state=='production-alpha-review':issues.add('prior_alpha_review')
  for k in issues:flags[k]+=1
  counts['skins']+=1;counts['patches']+=n;counts['with_visible_motion']+=bool(visible);counts['no_flags']+=not issues;counts['production_no_flags']+=state.startswith('production') and not issues
  pri=0 if issues&{'missing_motion','no_visible_motion','alpha_mismatch','cross_uv_face','overlap','bad_png','bad_dimensions','source_mismatch','bad_bounds'} else 1 if 'eyes_unmarked' in issues else 2 if issues else 3
  skins.append([i,model,state,n,visible,pri,';'.join(sorted(issues))])
 def write(name,header,rows):
  with (out/name).open('w',newline='') as f:
   wr=csv.writer(f,delimiter='\t');wr.writerow(header);wr.writerows(rows)
 h=['id','model','state','patch_count','visible_count','priority','flags']
 write('skin-audit.tsv',h,skins);write('repair-queue.tsv',h,sorted([r for r in skins if r[-1]],key=lambda r:(r[-2],r[0])))
 write('patch-audit.tsv',['id','patch','model','state','part','side','outer','region','changed_subpixels','neutral_frames','seam_mean','flags'],patches)
 write('alpha-repairs.tsv',['id','patch'],alpha);write('loop-repairs.tsv',['id','patch'],loops)
 report={'counts':dict(counts),'flagged_skins_by_issue':dict(flags),'alpha_repair_patches':len(alpha),'loop_repair_patches':len(loops),'loop_repair_skins':len({r[0] for r in loops}),'priority_counts':dict(collections.Counter(str(r[5]) for r in skins))}
 (out/'audit-summary.json').write_text(json.dumps(report,indent=2)+'\n');print(json.dumps(report,indent=2))
 return report
if __name__=='__main__':
 a=argparse.ArgumentParser();a.add_argument('root',type=Path);a.add_argument('out',type=Path);a.add_argument('--original',type=Path);b=a.parse_args()
 audit(b.root,b.out,b.original,repair=True);audit(b.root,b.out/'after',b.original,overlay=b.out/'repaired-patches')
