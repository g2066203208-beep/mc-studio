"""Draw a single provisional outer ring enclosing verified first-phase land and the west basin."""
import argparse,json,math
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
import qicheng_west_contour as src

def inside(point,ring):
    x,y=point;yes=False
    for (a,b),(c,d) in zip(ring,ring[1:]):
        if (b>y)!=(d>y) and x<((c-a)*(y-b)/(d-b)+a):yes=not yes
    return yes

def build(region,evidence,saved):
    src.X0,src.X1,src.Z0,src.Z1=-4608,-3585,11776,12799
    dry,wet,seen,st=src.scan(region)
    dry_core=set(map(tuple,evidence['chunks']))
    # Include the entire known near west basin rather than carving it out of the city.
    water={(x,z) for x,z in wet if -4230<=x<=-4135 and 12265<=z<=12406}
    floor=set(map(tuple,saved['floorCoords']))
    required=dry_core|{(x//16,z//16) for x,z in water|floor}
    full={(x//16,z//16) for x,z in seen}
    # Widen the real footprint in bands at least three chunks tall. No single-cell
    # teeth or interior exclusions: each row is a continuous span of whole chunks.
    zlo=min(z for x,z in required)-1
    zhi=max(z for x,z in required)+1
    spans=[]
    z=zlo
    while z<=zhi:
        stop=min(zhi,z+2)
        if zhi-stop<3:stop=zhi
        local=[x for x,zz in required if z<=zz<=stop]
        if not local:raise ValueError("no basis for a band")
        # Use space observed in every row of the band, with up to a one-chunk margin.
        lo=min(local);hi=max(local)
        if all((lo-1,zz) in full for zz in range(z,stop+1)):lo-=1
        if all((hi+1,zz) in full for zz in range(z,stop+1)):hi+=1
        spans.append([z,stop,lo,hi]);z=stop+1
    # Favor runs of at least two chunks at every step, unless widening is unobserved.
    for _ in range(2):
        for cur,nxt in zip(spans,spans[1:]):
            for i,sgn in ((2,-1),(3,1)):
                if abs(cur[i]-nxt[i])==1:
                    outward=min(cur[i],nxt[i]) if i==2 else max(cur[i],nxt[i])
                    narrow=cur if cur[i]!=outward else nxt
                    if all((outward,q) in full for q in range(narrow[0],narrow[1]+1)):
                        narrow[i]=outward
    cells={(x,z) for a,b,l,r in spans for z in range(a,b+1) for x in range(l,r+1)}
    assert required<=cells
    assert cells<=full, sorted(cells-full)
    edges={}
    for x,z in cells:
        for dx,dz,p,q in [(0,-1,(x,z),(x+1,z)),(1,0,(x+1,z),(x+1,z+1)),
            (0,1,(x+1,z+1),(x,z+1)),(-1,0,(x,z+1),(x,z))]:
            if (x+dx,z+dz) not in cells:
                if p in edges:raise ValueError('ambiguous corner')
                edges[p]=q
    a=min(edges);ring=[a];p=edges[a]
    while p!=a:
        if p in ring or len(ring)>len(edges):raise ValueError('not one continuous cycle')
        ring.append(p);p=edges[p]
    assert len(ring)==len(edges)
    vertices=[]
    for i,(x,z) in enumerate(ring):
        ax,az=ring[i-1];bx,bz=ring[(i+1)%len(ring)]
        if (x-ax,z-az)!=(bx-x,bz-z):vertices.append((x,z))
    simple=vertices+[vertices[0]]
    ids=list(zip(simple,simple[1:]))
    assert all((x==X) != (z==Z) for (x,z),(X,Z) in ids)
    assert all(inside(((x+.5)/16,(z+.5)/16),simple) for x,z in floor|water)
    pts=[(16*x,16*z) for x,z in simple]
    covered={(x,z) for x in range(-288,-224) for z in range(736,800) if inside((x+.5,z+.5),simple)}
    assert covered==cells and all(x%16==z%16==0 for x,z in pts)
    perimeter=round(sum(math.dist(a,b) for a,b in zip(pts,pts[1:])))
    return dict(outline=pts,segments=len(ids),nominalPerimeterBlocks=perimeter,enclosedChunks=len(covered),notFullyObserved=len(covered-full),
        phaseOneDryChunks=len(dry_core),westWaterColumnsKept=len(water),historicForestWorld=False,
        construction=False,holeCount=0,heightValidation='pending'), dry,wet,seen,floor

def draw(zones,dry,wet,seen,floor,path):
    x0,z0=-4320,12144; x1,z1=-3856,12496
    sz=(x1-x0,z1-z0); terrain=Image.new('RGB',sz,'#182428'); pix=terrain.load()
    def setp(p,c):
        x,z=p
        if x0<=x<x1 and z0<=z<z1:pix[x-x0,z-z0]=c
    for p in seen:setp(p,(56,73,65))
    for (x,z),h in dry.items():
        rr=max(0,min(55,int((h-65)*1.15)))
        shade=max(0,min(32,5*(h-dry.get((x-1,z),h))+5*(h-dry.get((x,z-1),h))))
        setp((x,z),(68+rr-shade,87+rr-shade,52+rr//2-shade))
    for p in wet:setp(p,(48,139,199))
    for p in floor:setp(p,(71,240,192))
    W,H=1040,1190
    im=Image.new('RGB',(W,H),'#101b20');g=ImageDraw.Draw(im)
    font=lambda n,b=False:ImageFont.truetype('/usr/share/fonts/opentype/noto/NotoSansCJK-'+('Bold' if b else 'Regular')+'.ttc',n)
    tx=lambda x,y,t,n=26,color='#edf5ef',b=False:g.text((x,y),t,font=font(n,b),fill=color)
    tx(46,36,'第一座村民城 · 整区块外圈',49,b=True)
    tx(48,111,'严格沿 16 × 16 区块边缘  /  规划线，未施工',27,'#a6bbb4')
    L,T=46,172;scale=948/sz[0];h=round(sz[1]*scale)
    im.paste(terrain.resize((948,h),Image.Resampling.NEAREST),(L,T))
    xy=lambda x,z:(L+round((x-x0)*scale),T+round((z-z0)*scale))
    # Faint 16-block grid makes alignment directly checkable.
    grid=Image.new('RGBA',im.size);gd=ImageDraw.Draw(grid)
    for x in range(x0,x1+1,16):
        px,_=xy(x,z0);gd.line((px,T,px,T+h),fill=(218,235,209,39),width=1)
    for z in range(z0,z1+1,16):
        _,py=xy(x0,z);gd.line((L,py,L+948,py),fill=(218,235,209,39),width=1)
    im.paste(grid,(0,0),grid)
    ring=[xy(*p) for p in zones['outline']]
    g.line(ring, fill='#152321',width=11,joint='curve')
    g.line(ring, fill='#ffc66a',width=5,joint='curve')
    xa,ya=xy(-4126,12258);xb,yb=xy(-4094,12282)
    g.rectangle((xa,ya,xb,yb),outline='#7dffda',width=3)
    x,z=xy(-4096,12288);g.ellipse((x-5,z-5,x+5,z+5),fill='#fff')
    xx,zz=xy(-4075,12272)
    g.line((xx,zz,xx-28,zz-40,xx-159,zz-40),fill='#85ffdc',width=3)
    g.rounded_rectangle((xx-239,zz-67,xx-70,zz-29),radius=7,fill='#103126')
    tx(xx-228,zz-64,'已建石砖地板',21,'#a1ffed',True)
    tx(62,T+12,'北 ↑',25,b=True)
    y=T+h+18
    for i,color,line in [(0,'#ffc66a','黄线：一条闭合区块外圈；网格：每格 16 × 16'),
         (1,'#3c99cf','蓝色：原有水面留在圈内，不填水'),
         (2,'#70ffe0','浅绿：现有地基和石砖地板；白点：选定城址')]:
        g.rounded_rectangle((48,y+49*i+10,75,y+49*i+34),radius=4,fill=color)
        tx(90,y+49*i,line,26)
    tx(48,y+164,'北侧林地、沿线地面高差和城门位置仍需实机核对。',23,'#a6bbb4')
    assert y+220<=H
    im.crop((0,0,W,y+212)).save(path,optimize=True)

if __name__=='__main__':
    p=argparse.ArgumentParser()
    for n in ('region','planning','floor','out','map'):p.add_argument(n,type=Path)
    a=p.parse_args()
    z,d,w,s,f=build(a.region,json.loads(a.planning.read_text()),json.loads(a.floor.read_text()))
    a.out.write_text(json.dumps(z,indent=2)+'\n')
    draw(z,d,w,s,f,a.map)
    print({k:v for k,v in z.items() if k!='outline'})
