"""Join the three solved bypasses into a continuous graded intercity spine."""
import json,math,sys
from pathlib import Path
p=Path(sys.argv[1])
original=json.loads((p/'qicheng-mechanical-road-grading.json').read_text())
detours=json.loads((p/'qicheng-cart-detours-routed.json').read_text())['detours']
source=[(*v['pos'],v['grade_y']) for v in original['proposed_grade']]
index={(x,z):i for i,(x,z,_) in enumerate(source)}
for d in sorted(detours,key=lambda d:index[tuple(d['start'])],reverse=True):
    i,j=(index[tuple(d[k])] for k in ('start','end'))
    path=list(map(tuple,d['nodes']))
    assert 0<=i<j and path[0]==source[i] and path[-1]==source[j]
    source[i:j+1]=path
chain=0.; rows=[]
for a,b in zip(source,source[1:]):
    length=math.dist(a[:2],b[:2])
    assert 0<length<=12 and abs(a[2]-b[2])<=1, (a,b)
    rows.append([round(chain,3),*a])
    chain+=length
rows.append([round(chain,3),*source[-1]])
result=dict(status='candidate central spine; actual city-gate links and placement unverified',
 length=round(chain,1), count=len(rows), stations_chainage_xyz=rows)
(p/'intercity-central-spine-graded.json').write_text(json.dumps(result,separators=(',',':'))+'\n')
print({k:v for k,v in result.items() if k!='stations_chainage_xyz'})
