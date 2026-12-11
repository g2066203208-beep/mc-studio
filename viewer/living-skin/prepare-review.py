"""Build separate public review dataset. Never promote automatic drafts to verified eyes."""
import csv,importlib,json,shutil,sys
from pathlib import Path
from collections import Counter

# Exact atlas-bound visual decisions: never infer a pupil from a dark surround.
import hashlib
import numpy as np
from PIL import Image
PUPILLESS = {
    2861: ('03728425a1b2cdbdfe7cb992d4cca664a680ddc0ddf2487960a14e9d04369cd2', 'blink', [(9,12,2,1,9,10),(13,12,2,1,13,10)], 'confirmed white eyes only: y=11 black brow is not pupil; mouth y=14 unchanged; 240 frames x 2 verified'),
    193: ('26b7b2b534bc4a940a584846d8e35d90398801b45912f707270216c1e3919066', 'blink', [(9,12,2,1,9,11),(13,12,2,1,13,11)], 'white mask eye slits; black surround and suit markings are not pupils'),
    263: ('84d08c0ce6a5d4822c3161c9be3b6201fbbf3ec584225924a0e8c9f269e41eb0', 'blink', [(9,12,2,1,9,11),(13,12,2,1,13,11)], 'Herobrine white eyes; head-top dark motif is not an eye'),
    246: ('0d682f8217a0b6887501e66aa89e367a3cb7cd43247c47ccae7ee45659b075d4', 'protect', [], 'mechanical illuminated visor; boot and armor markings are not pupils'),
    277: ('70dd5c8ceae0c8e08a2c8cbbea0cf2e1cd4a5e727ace434f7e0fd103c25376b3', 'protect', [], 'mechanical illuminated visor; chest decoration is not an eye'),
}
def pupil_free_frames(p, x,y,w,h,lx,ly):
    src=np.repeat(np.repeat(p[y:y+h,x:x+w],4,0),4,1)
    lid=p[ly,lx].astype(float)
    assert np.all(src[...,3]==255) and lid[3]==255
    assert np.all(p[y:y+h,x+32:x+32+w,3]==0), 'occluded eye'
    t=np.arange(240); phase=t%120
    close=np.clip((phase-35)/6,0,1); op=np.clip((phase-44)/12,0,1)
    c=close**2*(3-2*close)*(1-op**2*(3-2*op))
    yy=(np.arange(4*h)+.5)/4; xx=(np.arange(4*w)+.5)/(4*w)*2-1
    upper=h*(c[:,None]*.8+.18*(1-xx**2)*np.sin(np.pi*c[:,None])); lower=h*(1-.2*c)
    a=np.clip(np.maximum(upper[:,None,:]-yy[None,:,None],yy[None,:,None]-lower[:,None,None])*4+.5,0,1)
    a[c==0]=0; a[c==1]=1
    f=np.rint(src[None]*(1-a[...,None])+lid[None,None,None,:]*a[...,None]).astype('uint8')
    assert np.array_equal(f[0],src) and np.array_equal(f[-1],src)
    assert np.all(f[...,3]==src[...,3]) and np.any(f!=src)
    assert np.all(f[c==0]==src) and np.all(f[c==1]==lid)
    assert np.all(f>=np.minimum(src,lid)) and np.all(f<=np.maximum(src,lid))
    return f

def apply_pupilless(out, ids=None, production=False):
    lines=(out/'manifest.tsv').read_text().splitlines(); decisions=[]
    for i,(digest,mode,rects,reason) in PUPILLESS.items():
        if ids is not None and i not in ids: continue
        p=np.array(Image.open(out/'skin'/f'{i}.png').convert('RGBA'))
        assert hashlib.sha256(p.tobytes()).hexdigest()==digest, f'atlas identity mismatch: {i}'
        row=lines[i+1].split('\t'); assert int(row[0])==i
        folder=out/'patch'/str(i); shutil.rmtree(folder,ignore_errors=True)
        if mode=='blink':
            folder.mkdir(parents=True)
            for j,r in enumerate(rects):
                x,y,w,h,*_=r; f=pupil_free_frames(p,*r)
                Image.fromarray(f.reshape(16,15,4*h,4*w,4).transpose(0,2,1,3,4).reshape(64*h,60*w,4)).save(folder/f'{j}.png')
            row[2]='reviewed:pupilless:'+str(i) if production else 'pupilless-blink-reviewed-draft'; row[3]=';'.join(','.join(map(str,r[:4])) for r in rects)
        else:
            row[2]='protected-mechanical-visor'; row[3]=''
        lines[i+1]='\t'.join(row); decisions.append(f'{i}\t{digest}\t{mode}\t{row[3]}\t{reason}')
    (out/'manifest.tsv').write_text('\n'.join(lines)+'\n')
    (out/'pupilless-decisions.tsv').write_text('id\trgba_sha256\tdecision\tregions\treason\n'+'\n'.join(decisions)+'\n')
    print('PUPILLESS_EXACT_ATLAS_REVIEW',len(decisions),flush=True)

root,qa,out,tmp=map(Path,sys.argv[1:])
tmp.mkdir(parents=True,exist_ok=True)
draft=tmp/'draft';first=tmp/'audit';after=first/'after';priority=tmp/'priority';final=tmp/'final'
auto=importlib.import_module('auto-draft');audit=importlib.import_module('full-audit');repair=importlib.import_module('priority_repair');merge=importlib.import_module('merge_priority')
# Correct the existing production animation before building either catalog.
apply_pupilless(root, {2861}, production=True)
auto.run(root,qa,draft,0,2985)
audit.audit(draft,first,root,repair=True);audit.audit(draft,after,root,overlay=first/'repaired-patches')
for p in (first/'repaired-patches').rglob('*.png'):
 dest=draft/'patch'/p.relative_to(first/'repaired-patches');shutil.copy2(p,dest)
repair.run(draft,after/'repair-queue.tsv',priority)
merge.run(draft,priority,out)
apply_pupilless(out)
audit.audit(out,final,root)
records=list(csv.DictReader((final/'skin-audit.tsv').open(),delimiter='\t'))
assert len(records)==2985 and all(int(r['id'])==i for i,r in enumerate(records))
invalid={'alpha_mismatch','loop_jump','no_neutral_frame','cross_uv_face','overlap','bad_png','bad_dimensions','source_mismatch','bad_bounds','constant_patch','fully_occluded','partly_occluded','no_visible_motion','missing_motion'}
ready=[r for r in records if int(r['visible_count'])>0 and not (set(r['flags'].split(';'))&invalid)]
assert len(ready)>=2000, f'Full draft review failed: {len(ready)}'
(out/'animated-ready.tsv').write_text('id\tregions\tstatus\n'+'\n'.join(f"{r['id']}\t{r['patch_count']}\t{r['state']}" for r in ready)+'\n')
stats={'source':2985,'visible_and_technical_pass':len(ready),'states':dict(Counter(r['state'] for r in records)),'review_required':True}
(out/'production.json').write_text(json.dumps(stats,ensure_ascii=False,indent=2)+'\n')
shutil.copy2(final/'skin-audit.tsv',out/'skin-audit.tsv')
print('FULL_REVIEW_READY',json.dumps(stats,ensure_ascii=False),flush=True)
