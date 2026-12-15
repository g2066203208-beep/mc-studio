"""Pure Godone road preflight. The caller supplies known block and protection queries."""
from collections import defaultdict
from dataclasses import dataclass

AIR = frozenset(('air','cave_air','void_air','light'))
LIQUID = frozenset(('water','lava'))

@dataclass(frozen=True)
class Result:
    cuts: frozenset
    supports: frozenset
    rejected: frozenset

def preflight(points, block_at, protected_at, cuttable,
              half_width=2, headroom=3, max_support=10):
    """Points (x,z,y2); y2 is walk surface in half block units on centerline.
    block_at returns unnamespaced block ID or None for unknown. Protected cells
    may stay, never be cut or covered. Returns no changes to the world.
    """
    if len(points) < 2 or min(half_width,headroom,max_support) < 1:
        raise ValueError('invalid road cross-section')
    cells = defaultdict(set)
    bends = set()
    rejected, cuts, supports = set(),set(),set()
    last_step=-2
    for i,(x,z,y) in enumerate(points):
        axes = set()
        for j in (i-1,i+1):
            if 0 <= j < len(points):
                X,Z,Y = points[j]
                dx,dz=abs(X-x),abs(Z-z)
                if dx+dz != 1:
                    rejected.add(('noncardinal_centerline',i))
                    continue
                axes.add((dz,dx))
        if i and (dy:=abs(y-points[i-1][2])):
            if dy>1 or i-last_step<2:
                rejected.add(('grade',i))
            last_step=i
        for dx,dz in axes:
            for k in range(-half_width,half_width+1):
                cells[x+k*dx,z+k*dz].add(y)
        if len(axes)>1:
            bends.add(i)
            for dx in range(-half_width,half_width+1):
                for dz in range(-half_width,half_width+1):
                    if dx*dx+dz*dz<=half_width*half_width:
                        cells[x+dx,z+dz].add(y)
    for (x,z),ys in cells.items():
        low,high=min(ys),max(ys)
        if high-low>1:
            rejected.add(('unresolved_cross_section',x,z))
            continue
        floor=high//2
        for h in range(floor+1,(high+1)//2+headroom+1):
            p=(x,h,z)
            b=block_at(*p)
            if b in AIR: continue
            if b is None or b in LIQUID or protected_at(*p) or not cuttable(b):
                rejected.add(('headroom',*p,b))
            else:
                cuts.add(p)
        p=x,floor,z
        b=block_at(*p)
        # Liquid is never converted into foundation. Bridge design must provide
        # a separate span approval with supports outside its protected water.
        if b in LIQUID or b is None:
            rejected.add(('foundation',*p,b))
            continue
        for depth in range(max_support+1):
            pos=x,floor-depth,z
            b=block_at(*pos)
            if b is None or b in LIQUID:
                rejected.add(('foundation',*pos,b))
                break
            if b not in AIR: break
            if protected_at(*pos) or depth==max_support:
                rejected.add(('unsupported',*pos))
                break
            supports.add(pos)
    return Result(frozenset(cuts),frozenset(supports),frozenset(rejected))

def swept_vehicle_cells(poses, bodies, max_advance=.2, max_yaw_deg=3):
    """Conservative horizontal vehicle sweep for a known rig, not inferred dimensions.

    poses: (x,z,yaw_radians) from actual route. Each bodies tuple is
    (side_offset,forward_offset,half_width,half_length); add wagon and
    each horse using measured dimensions. Returns a set of (x,z) blocks.
    Use each driver's forward and reverse steering trace separately.
    """
    from math import ceil, cos, floor, hypot, pi, sin
    if not poses or not bodies or min(max_advance,max_yaw_deg)<=0:
        raise ValueError('need a measured rig, route and positive step budget')
    for _,_,w,l in bodies:
        if min(w,l)<=0:
            raise ValueError('body geometry must have positive dimensions')
    rho=max(hypot(s,f)+hypot(w,l) for s,f,w,l in bodies)
    cells=set()
    def emit(x,z,a,pad):
        c,s=cos(a),sin(a)
        H=(abs(c)+abs(s))/2
        for so,fo,w,l in bodies:
            w+=pad;l+=pad
            cx,cz=x+so*c+fo*s,z-so*s+fo*c
            ex,ez=abs(c)*w+abs(s)*l,abs(s)*w+abs(c)*l
            for bx in range(floor(cx-ex),floor(cx+ex)+1):
                for bz in range(floor(cz-ez),floor(cz+ez)+1):
                    dx,dz=bx+.5-cx,bz+.5-cz
                    if abs(dx)>ex+.5 or abs(dz)>ez+.5:continue
                    if abs(dx*c-dz*s)<=w+H and abs(dx*s+dz*c)<=l+H:
                        cells.add((bx,bz))
    if len(poses)==1:
        emit(*poses[0],0)
    for (x,z,a),(X,Z,A) in zip(poses,poses[1:]):
        da=(A-a+pi)%(2*pi)-pi
        advance=hypot(X-x,Z-z)
        n=max(1,ceil(advance/max_advance),ceil(abs(da)*180/pi/max_yaw_deg))
        pad=(advance+rho*abs(da))/n
        for j in range(n+1):
            f=j/n
            emit(x+(X-x)*f,z+(Z-z)*f,a+da*f,pad)
    return frozenset(cells)
