#!/usr/bin/env python3
"""Emergency stop requested by repository owner. Cancel all outstanding runs at request time.
Preserve source files, artifacts, and completed history. This controller is excluded until it exits.
Do not cancel newly submitted jobs created after this stop request."""
import concurrent.futures, json, os, subprocess, time
repo=os.environ["GITHUB_REPOSITORY"]
self_id=int(os.environ["GITHUB_RUN_ID"])
def api(path,*args):
 r=subprocess.run(["gh","api",path,*args],capture_output=True,text=True,timeout=45)
 if r.returncode:raise RuntimeError(r.stderr.strip())
 return json.loads(r.stdout) if r.stdout.strip() else {}
cutoff=api(f"repos/{repo}/actions/runs/{self_id}")["created_at"]
states=("queued","in_progress","pending","waiting","requested")
def outstanding():
 out={}
 for state in states:
  for page in range(1,101):
   batch=api(f"repos/{repo}/actions/runs?status={state}&per_page=100&page={page}")["workflow_runs"]
   for r in batch:
    if r["id"]!=self_id and r["created_at"]<=cutoff:out[r["id"]]=r
   if len(batch)<100:break
 return out
def cancel(item):
 rid,r=item
 try:
  api(f"repos/{repo}/actions/runs/{rid}/cancel","--method","POST")
  return rid,"accepted"
 except Exception as e:
  return rid,str(e)
seen=set()
for attempt in range(12):
 pending=outstanding()
 print(f"EMERGENCY_STOP_SCAN {attempt+1}: {len(pending)} outstanding at cutoff {cutoff}",flush=True)
 if not pending:
  print("EMERGENCY_STOP_VERIFIED_ZERO_OUTSTANDING",flush=True)
  break
 todo=[(rid,r) for rid,r in pending.items() if rid not in seen or attempt%3==0]
 with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
  for rid,result in pool.map(cancel,todo):
   print("CANCEL",rid,result,flush=True)
   if result=="accepted":seen.add(rid)
 time.sleep(10)
else:
 remaining=outstanding()
 if remaining:
  print("UNRESOLVED",json.dumps([(i,r["status"]) for i,r in remaining.items()]),flush=True)
  raise SystemExit(1)
 print("EMERGENCY_STOP_VERIFIED_ZERO_OUTSTANDING",flush=True)
