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
# Batch 007: 20 whole-atlas reviewed human white-eye skins; 240 frames per eye validated locally.
# Ambiguous or multi-face bodies excluded. Preserve all pixels outside the two eye regions.
PUPILLESS_BATCH_007 = {
    517: ('a618de3fa714455b9aa79ab55eeb3df9e203f55fcf56f4f91542a1efc8f5ac14', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    977: ('41e367ef03a36e004cb173e640c2ebaf5f5d1dda9e1c8295f6b292452e0252ee', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    1602: ('bcb98e220a5fa0b3ed169c0aadc8909c25fe43893e59c9a787ddc3c25630cada', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    1713: ('34c8b94585a90b65d7c58535de33c8bbdea00f7b7d6d8230ce3a1f3335106416', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    1755: ('7fd72442c2b5ca018265ab4e6f7f577dbe793fba252d9ccefcb71d00defa70c5', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    1819: ('80f3c6c7cbe9a86d12b79ed22c6ff2391d63bc32780af57e3c03068e655488e2', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    1962: ('c1d597c2599d1bf8b1ad3b9cbf8e16cc8f9c51964b924bb4b9be7054ac3806e4', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    1996: ('341ded7d977385f5b1611706964b6971ce83b4638c9f9e69b1607fc5fe1cdf19', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2005: ('f2312b85bf4c2bc4c1ec423c16ed5a1c170865deab73512a1c1efe2e63c57c58', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2010: ('c1d597c2599d1bf8b1ad3b9cbf8e16cc8f9c51964b924bb4b9be7054ac3806e4', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2103: ('a618de3fa714455b9aa79ab55eeb3df9e203f55fcf56f4f91542a1efc8f5ac14', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2110: ('c1d597c2599d1bf8b1ad3b9cbf8e16cc8f9c51964b924bb4b9be7054ac3806e4', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2122: ('3c628623951e5cff036aa38388d2ee52cbac22568193e32f3e760f9db68bc9d1', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2134: ('4baa788e359d9c89e405e3049ee1321177b9390cea53e78ac8c47fbe3d501fc3', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2218: ('2707f696b91156a9a33ed89322a31aa977749367d9b9f539da07ac374194e617', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2490: ('ddfa0e43f5d5f79b0b4a2104f2d3767729bafc5d6e6b0125aa688814fe977699', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2666: ('f2312b85bf4c2bc4c1ec423c16ed5a1c170865deab73512a1c1efe2e63c57c58', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2819: ('ca33daf167c73adf991cf86c079f98dab9257dc2cb44d6b5650d3a5a3f5d8ddd', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2893: ('e217d684fc386e3b5995310c302345cdbd7def4c92fda77d42b53ff1f4908dd3', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
    2917: ('53558134e7d3d632eb525d314d809163da1fdcb0cf7566d1791cac7dccd3d0d9', 'blink', [(9,12,2,1,11,12),(13,12,2,1,12,12)], 'white pupil-free human eyes; original bridge skin lids; full atlas and open/mid/closed frames inspected'),
}
PUPILLESS.update(PUPILLESS_BATCH_007)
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
apply_pupilless(root, {2861} | set(PUPILLESS_BATCH_007), production=True)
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
