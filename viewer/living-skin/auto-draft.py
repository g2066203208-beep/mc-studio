"""Independent 2985-skin review corpus; never promote drafts to production."""
import argparse,csv,json,shutil
from collections import Counter
from pathlib import Path
import numpy as np
from PIL import Image
S,F,C,R=4,240,15,16

def valid(path,w,h,strict=True):
    try:
        a=np.array(Image.open(path).convert('RGBA'))
        if a.shape!=(R*h*S,C*w*S,4):return False
        f=a.reshape(R,h*S,C,w*S,4).transpose(0,2,1,3,4).reshape(F,h*S,w*S,4)
        return (not strict or np.all(f[...,3]==f[0,...,3])) and np.any(f!=f[0])
    except (OSError,ValueError):return False

def write(f,path):
    _,h,w,_=f.shape;path.parent.mkdir(parents=True,exist_ok=True)
    Image.fromarray(f.reshape(R,C,h,w,4).transpose(0,2,1,3,4).reshape(R*h,C*w,4)).save(path,compress_level=1)

def surface(p,slim):
    aw=3 if slim else 4
    areas=[(8,0,8,8,'head'),(24,8,8,8,'head'),(40,0,8,8,'head'),(56,8,8,8,'head'),(32,20,8,12,'cloth'),(32,36,8,12,'cloth'),(12,20,4,12,'cloth'),(28,52,4,12,'cloth'),(44+aw,20,4,12,'cloth'),(36+aw,52,4,12,'cloth')]
    ranked=[]
    for x,y,w,h,k in areas:
        a=p[y:y+h,x:x+w];m=a[...,3]==255
        if m.mean()<.8:continue
        ranked.append((float(a[m,:3].std(axis=0).sum()),x,y,w,h,k))
    for _,x,y,w,h,k in sorted(ranked,reverse=True):
        a=p[y:y+h,x:x+w];X,Y=np.meshgrid((np.arange(w*S)+.5)/S,(np.arange(h*S)+.5)/S);u=X/w;v=Y/h
        orig=a[Y.astype(int),X.astype(int)];phase=np.arange(F)[:,None,None]/60*(4 if k=='head' else 2.7)+v*5+u*1.4;env=np.sin(np.pi*u)*np.sin(np.pi*v)
        sx=np.clip(X-np.sin(phase)*env*(1.15 if k=='head' else .65),0,w-.0001).astype(int);sy=np.clip(Y-np.cos(phase+.6)*env*(.28 if k=='head' else .65),0,h-.0001).astype(int)
        sample=a[sy,sx];ok=(sample[...,3]==orig[...,3])&(X>=1)&(Y>=1)&(X<w-1)&(Y<h-1)
        f=np.where(ok[...,None],sample,orig).astype('uint8')
        if np.any(f!=f[0]):return (x,y,w,h),f,k
    return None

def eye(p):
    hits=[]
    for ox in (0,32):
        for y in range(10,15):
            for h in (1,2):
                if y+h>15:continue
                for w in (1,2):
                    for x in (8,9,10):
                        q=24-x-w
                        if q-x-w<1 or q+w>16:continue
                        rs=[];score=0
                        for a in (x,q):
                            z=p[y:y+h,a+ox:a+ox+w].astype(int);lid=p[y-1,a+ox].astype(int)
                            if np.any(z[...,3]!=255) or lid[3]!=255 or (ox==0 and np.any(p[y:y+h,a+32:a+32+w,3])):break
                            d=lid[:3].mean()-z[...,:3].mean();v=np.abs(z[...,:3]-lid[:3]).sum(axis=2).mean();edge=p[y,a+ox+w if a==x else a+ox-1].astype(int)
                            if d<35 or v<90 or edge[3]!=255 or np.abs(edge[:3]-lid[:3]).sum()>100:break
                            rs.append((a+ox,y,w,h,lid));score+=d+v/3
                        if len(rs)==2:hits.append((score+8*w+6*h,rs))
    return max(hits,key=lambda x:x[0])[1] if hits else []

def blink(p,x,y,w,h,lid):
    src=np.repeat(np.repeat(p[y:y+h,x:x+w],S,0),S,1).astype(float);t=np.arange(F)/60;phase=(t+.19)%2.4
    a=np.clip((phase-.63)/.085,0,1);b=np.clip((phase-.75)/.19,0,1);cl=a*a*(3-2*a)*(1-b*b*(3-2*b));xx=(np.arange(w*S)+.5)/(w*S)*2-1;yy=(np.arange(h*S)+.5)/S
    upper=h*(cl[:,None]*.8+.18*(1-xx**2)*np.sin(np.pi*cl[:,None]));lower=h*(1-.2*cl);cov=np.clip(np.maximum(upper[:,None,:]-yy[None,:,None],yy[None,:,None]-lower[:,None,None])*S+.5,0,1);cov[cl==1]=1;cov[cl==0]=0
    return np.rint(src[None]*(1-cov[...,None])+lid[None,None,None,:]*cov[...,None]).astype('uint8')

def run(root,qa,out,start,end):
    out.mkdir(parents=True,exist_ok=True);(out/'patch').mkdir(exist_ok=True)
    if not (out/'skin').exists():shutil.copytree(root/'skin',out/'skin')
    report={int(r['id']):r for r in csv.DictReader((qa/'eye-production-review.tsv').open(),delimiter='\t')};lines=(root/'manifest.tsv').read_text().splitlines();assert len(lines)==2986
    results=[]
    for line in lines[1+start:1+end]:
        i,model,old,regions=line.split('\t');i=int(i);folder=out/'patch'/str(i);p=np.array(Image.open(root/'skin'/f'{i}.png').convert('RGBA'));state='production-asset';rects=[]
        if regions:
            rects=[tuple(map(int,r.split(','))) for r in regions.split(';')];sources=[root/'patch'/str(i)/f'{j}.png' for j in range(len(rects))]
            if not all(valid(a,w,h,False) for a,(_,_,w,h) in zip(sources,rects)):raise ValueError(f'bad existing {i}')
            if not all(valid(a,w,h) for a,(_,_,w,h) in zip(sources,rects)):state='production-alpha-review'
            folder.mkdir(exist_ok=True);[shutil.copy(a,folder/f'{j}.png') for j,a in enumerate(sources)]
        else:
            state='candidate-eye';defs=report.get(i,{}).get('all_eye_rectangles','');cand=[tuple(map(int,v.split(':')[0].split(',')[:4])) for v in defs.split(';') if v];sources=[qa/'candidate-previews'/'patch'/str(i)/f'{j}.png' for j in range(len(cand))]
            if 'protect' not in old and cand and len(cand)<=24 and all(valid(a,w,h) for a,(_,_,w,h) in zip(sources,cand)):
                rects=cand;folder.mkdir(exist_ok=True);[shutil.copy(a,folder/f'{j}.png') for j,a in enumerate(sources)]
            elif 'protect' not in old:
                state='fallback-eye'
                for x,y,w,h,lid in eye(p):
                    f=blink(p,x,y,w,h,lid)
                    if np.any(f!=f[0]):write(f,folder/f'{len(rects)}.png');rects.append((x,y,w,h))
            if not rects:
                r=surface(p,model=='slim')
                if r:rect,f,k=r;rects=[rect];write(f,folder/'0.png');state='surface-only-'+k
                else:state='no-motion-needs-manual'
        for j,(_,_,w,h) in enumerate(rects):
            if not valid(folder/f'{j}.png',w,h,state!='production-alpha-review'):raise ValueError(f'invalid draft {i}/{j}')
        ds=';'.join(','.join(map(str,r)) for r in rects);results.append(f'{i}\t{model}\t{state}\t{ds}')
    (out/f'part-{start:04}.tsv').write_text('\n'.join(results)+'\n');print('DRAFT_CHUNK',start,end,dict(Counter(l.split('\t')[2] for l in results)),flush=True)
    rows=[]
    for f in sorted(out.glob('part-*.tsv')):rows.extend(f.read_text().splitlines())
    if len(rows)==2985 and all(int(r.split('\t')[0])==i for i,r in enumerate(rows)):
        counts=Counter(r.split('\t')[2] for r in rows);patches=sum(len(r.split('\t')[3].split(';')) for r in rows if r.split('\t')[3]);(out/'manifest.tsv').write_text(lines[0]+'\n'+'\n'.join(rows)+'\n');(out/'review.tsv').write_text('id\tmodel\tstate\tregions\tneeds_review\n'+'\n'.join(r+'\t'+str(int(r.split('\t')[2]!='production-asset')) for r in rows)+'\n');stats={'source':2985,'states':dict(counts),'animated':2985-counts['no-motion-needs-manual'],'patches':patches,'production_assets':counts['production-asset']};(out/'stats.json').write_text(json.dumps(stats,indent=2)+'\n');print(json.dumps(stats),flush=True)
if __name__=='__main__':
    a=argparse.ArgumentParser();a.add_argument('root',type=Path);a.add_argument('qa',type=Path);a.add_argument('out',type=Path);a.add_argument('--start',type=int,default=0);a.add_argument('--end',type=int,default=2985);b=a.parse_args();run(b.root,b.qa,b.out,b.start,b.end)
