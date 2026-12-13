"""Exact field-grading plan: two continuous soil benches, leaving native drainage untouched."""
import argparse,json
from pathlib import Path
from collections import Counter
import qicheng_west_contour as t
PLOTS=[(-3998,-3935,12370,12393,91),(-3998,-3935,12408,12431,93)]

def design(region):
    t.X0,t.X1,t.Z0,t.Z1=-4016,-3916,12340,12454
    surface={}
    dry,wet,seen,st=t.scan(region,surface)
    plans=[];rows=[]
    for x0,x1,z0,z1,target in PLOTS:
        heights=Counter()
        for z in range(z0,z1+1):
            for x in range(x0,x1+1):
                h=dry[x,z]
                if h<90 or abs(h-target)>2 or (x,z) in wet:raise ValueError(f'unfit column {x,z,h}')
                heights[h]+=1
                rows.append((x,z,h,target))
        plans.append({'bounds':[x0,z0,x1,z1],'goalY':target,'columns':sum(heights.values()),'nativeHeights':dict(heights),
            'maxCutFill':2,'pureVerticalEarthwork':sum(abs(h-target)*n for h,n in heights.items())})
    assert len(rows)==3072 and len({(x,z) for x,z,_,_ in rows})==3072
    return rows,{'plots':plans,'noEditBufferBetweenPlots':[12394,12407],
                 'preservedLowDryColumnsInSurvey':sum(v<=89 for v in dry.values()),'built':False}
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('region','manifest','report'):p.add_argument(key,type=Path)
    a=p.parse_args();b,s=design(a.region);a.manifest.write_text(''.join('\t'.join(map(str,z))+'\n' for z in b))
    a.report.write_text(json.dumps(s,indent=2)+'\n');print(s)
