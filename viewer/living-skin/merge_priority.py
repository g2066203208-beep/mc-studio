"""Apply existing priority repair assets and remove motion hidden by opaque outer UV texels.
Inputs: corrected draft corpus, priority repair directory containing manifest and patch sheets, output directory.
Does not overwrite source images or promote drafts."""
import csv,json,collections,shutil,os,sys
from pathlib import Path
import numpy as np
from PIL import Image
import importlib
_audit=importlib.import_module('full-audit')
faces,rgba,eq=_audit.faces,_audit.rgba,_audit.eq
def save(f,path,w,h):
 path.parent.mkdir(parents=True,exist_ok=True)
 Image.fromarray(f.reshape(16,15,4*h,4*w,4).transpose(0,2,1,3,4).reshape(64*h,60*w,4)).save(path,compress_level=3)
def run(root,priority,out):
 out.mkdir(parents=True,exist_ok=True)
 for sub in ['skin','patch']:
  if not (out/sub).exists():shutil.copytree(root/sub,out/sub,copy_function=os.link)
 manifest=(priority/'manifest.tsv').read_text().splitlines();report=[];counts=collections.Counter()
 changes={int(r['id']):r for r in csv.DictReader((priority/'priority-results.tsv').open(),delimiter='\t') if r['result']!='unresolved'}
 for i,line in enumerate(manifest[1:]):
  id,model,state,regions=line.split('\t');p=rgba(root/'skin'/f'{id}.png');fs=faces(model=='slim');folder=out/'patch'/id
  if i in changes:
   if folder.exists():shutil.rmtree(folder)
   shutil.copytree(priority/'patch'/id,folder);counts['priority_merged']+=1
  old=regions.split(';') if regions else [];new=[];kept=[];affected=False
  for j,r in enumerate(old):
   x,y,w,h=map(int,r.split(','));f0=next((f for f in fs if f[3]<=x and f[4]<=y and x+w<=f[3]+f[5] and y+h<=f[4]+f[6]),None)
   a=rgba(folder/f'{j}.png');f=a.reshape(16,4*h,15,4*w,4).transpose(0,2,1,3,4).reshape(240,4*h,4*w,4);src=np.repeat(np.repeat(p[y:y+h,x:x+w],4,0),4,1)
   if f0 and not f0[2]:
    part,side,_,fx,fy,fw,fh=f0;of=next(q for q in fs if q[:3]==(part,side,True));ox=of[3]+x-fx;oy=of[4]+y-fy;hidden=np.repeat(np.repeat(p[oy:oy+h,ox:ox+w,3]==255,4,0),4,1)
    if np.any((~eq(f,f[0]))&hidden):
     affected=True;f=f.copy();f[:,hidden]=src[hidden];counts['masked_patches']+=1
     if not np.any(~eq(f,f[0])):counts['removed_fully_hidden_patches']+=1;report.append([id,j,'removed_fully_hidden',r]);continue
     report.append([id,j,'masked_hidden_texels',r])
   new.append(r);kept.append((f,w,h))
  if affected:
   counts['occlusion_repaired_skins']+=1
   if folder.exists():shutil.rmtree(folder)
   for j,(f,w,h) in enumerate(kept):save(f,folder/f'{j}.png',w,h)
   if not new:state='no-motion-needs-manual'
   manifest[i+1]='\t'.join((id,model,state,';'.join(new)))
 (out/'manifest.tsv').write_text('\n'.join(manifest)+'\n')
 (out/'visibility-repairs.tsv').write_text('id\tpatch\taction\tregion\n'+'\n'.join('\t'.join(map(str,r)) for r in report)+'\n')
 (out/'merge-summary.json').write_text(json.dumps(dict(counts),indent=2)+'\n');print(dict(counts),flush=True)
if __name__=='__main__':run(*map(Path,sys.argv[1:]))
