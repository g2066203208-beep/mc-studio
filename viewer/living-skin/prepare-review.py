"""Build separate public review dataset. Never promote automatic drafts to verified eyes."""
import csv,importlib,json,shutil,sys
from pathlib import Path
from collections import Counter
root,qa,out,tmp=map(Path,sys.argv[1:])
tmp.mkdir(parents=True,exist_ok=True)
draft=tmp/'draft';first=tmp/'audit';after=first/'after';priority=tmp/'priority';final=tmp/'final'
auto=importlib.import_module('auto-draft');audit=importlib.import_module('full-audit');repair=importlib.import_module('priority_repair');merge=importlib.import_module('merge_priority')
auto.run(root,qa,draft,0,2985)
audit.audit(draft,first,root,repair=True);audit.audit(draft,after,root,overlay=first/'repaired-patches')
for p in (first/'repaired-patches').rglob('*.png'):
 dest=draft/'patch'/p.relative_to(first/'repaired-patches');shutil.copy2(p,dest)
repair.run(draft,after/'repair-queue.tsv',priority)
merge.run(draft,priority,out)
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
