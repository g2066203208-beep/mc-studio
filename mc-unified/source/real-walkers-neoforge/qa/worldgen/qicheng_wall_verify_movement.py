"""Check raw client samples against the intended, actually saved course without editing the trace."""
import argparse,json,math
from pathlib import Path

def audit(path,manifest,waypoints):
    deck={(int(x),int(z)) for x,z,d,h,p,c in
          (q.split() for q in manifest.read_text().splitlines()) if 2<=int(d)<=5}
    pts=[(int(a)+.5,int(b)+.5) for a,b in (q.split() for q in waypoints.read_text().splitlines())]
    valid=[]
    for line in path.open():
        v=line.strip().split()
        if len(v)!=5:continue # current file may be appended to mid-read
        valid.append((int(v[0]),float(v[1]),float(v[2]),float(v[3]),v[4]=='true'))
    if len(valid)<2:return {'samples':len(valid)}
    traversed=[];k=0;off=0;fall=0;walk=0;maxhop=0
    for row,last in zip(valid,[(0,pts[0][0],117,pts[0][1],True)]+valid):
        _,x,y,z,ground=row
        if (math.floor(x),math.floor(z)) not in deck:off+=1
        if abs(y-117)>1e-5 or not ground:fall+=1
        jump=math.dist((x,y,z),last[1:4]);walk+=jump;maxhop=max(maxhop,jump)
        if k<len(pts) and math.dist((x,z),pts[k])<=.82:
            traversed.append([round(x,3),round(z,3)]);k+=1
    closure=math.dist(valid[-1][1:4],valid[0][1:4])
    return dict(samples=len(valid),cornerCheckpoints=max(0,k-1),nativeDistance=round(walk,3),maxConsecutiveStep=round(maxhop,3),
                routeOutsideDeckSamples=off,offLevelOrAirSamples=fall,closureError=round(closure,3),visited=traversed,
                verified=k==9 and walk>=1214 and maxhop<1.25 and off==0 and fall==0 and closure<=.85)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('trace','manifest','waypoints'):p.add_argument(k,type=Path)
    p.add_argument('--output',type=Path)
    a=p.parse_args();d=audit(a.trace,a.manifest,a.waypoints);s=json.dumps(d,indent=2)+'\n'
    if a.output:a.output.write_text(s)
    print(s,end='')
