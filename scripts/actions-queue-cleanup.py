#!/usr/bin/env python3
"""Cancel only superseded queued push runs, or exact duplicate no-input proof dispatches.
Never cancel active jobs, the Pages deployment, unique commits of manual proof runs, or other workflows.
Default is dry-run. Uses the workflow's own scoped GitHub token via gh."""
import argparse,collections,json,os,subprocess
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--apply',action='store_true');args=p.parse_args()
repo=os.environ['GITHUB_REPOSITORY']
def api(path,*extra):
 r=subprocess.run(['gh','api',path,*extra],check=True,capture_output=True,text=True)
 return json.loads(r.stdout) if r.stdout.strip() else None
def runs(status):
 result=[];page=1
 while True:
  v=api(f'repos/{repo}/actions/runs?status={status}&per_page=100&page={page}')
  part=v['workflow_runs'];result.extend(part)
  if len(part)<100:break
  page+=1
 return result
# These automatic builds supersede older pushes on the same branch.
push_paths={'.github/workflows/build.yml','.github/workflows/living-skin-production.yml','.github/workflows/handson-appliance-proof.yml'}
# These dispatch-only proofs have no dispatch inputs in the inspected branch.
manual_paths={'.github/workflows/handson-delight-reference.yml','.github/workflows/handson-cookery-proof.yml','.github/workflows/handson-compat.yml','.github/workflows/handson-chest.yml'}
def key(r):
 path=r['path'].split('@')[0];branch=r.get('head_branch');event=r.get('event')
 if not branch:return None
 if event=='push' and path in push_paths:return (path,branch,event)
 if event=='workflow_dispatch' and branch=='feature/handson-chest' and path in manual_paths:return(path,branch,event,r['head_sha'])
 return None
queued=runs('queued');active=runs('in_progress')+runs('pending')
newest={}
for r in queued+active:
 k=key(r)
 if k and (k not in newest or (r['created_at'],r['id'])>(newest[k]['created_at'],newest[k]['id'])):newest[k]=r
candidates=[r for r in queued if key(r) and newest[key(r)]['id']!=r['id']]
print('QUEUE_COUNTS',len(queued),len(active),'SUPERSEDED_QUEUED',len(candidates),flush=True)
cancelled=0
for r in candidates:
 rid=r['id'];current=api(f'repos/{repo}/actions/runs/{rid}')
 if current['status']!='queued' or current['head_sha']!=r['head_sha']:continue
 print(('CANCEL' if args.apply else 'WOULD_CANCEL'),rid,r['name'],r['head_branch'],r['head_sha'][:12],flush=True)
 if args.apply:
  try:api(f'repos/{repo}/actions/runs/{rid}/cancel','--method','POST');cancelled+=1
  except subprocess.CalledProcessError as ex:print('CANCEL_SKIPPED',rid,ex.stderr,flush=True)
print('QUEUE_CLEANUP_CANCELLED',cancelled,flush=True)
