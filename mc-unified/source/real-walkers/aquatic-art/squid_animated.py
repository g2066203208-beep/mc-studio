"""Full replacement squid head with independent mantle, fins and eight hinged arms."""
import bpy, math
from mathutils import Vector

def pivot(k,name,local,parent):
    o=bpy.data.objects.new(name,None);k.col.objects.link(o);o.parent=parent
    o.location=local;o.empty_display_size=.23;return o

def attach(o,parent,origin):
    o.parent=parent;o.location=-Vector(origin)
    o['original_pixels']=True
    return o

def animate(obj,fn,phase=0):
    for frame in range(1,50,4):
        t=math.tau*(frame-1)/48
        obj.rotation_euler=fn(t+phase)
        obj.keyframe_insert(data_path="rotation_euler",frame=frame,group=obj.name)

def gear(k,voxels):
    headpos=(0,0,24)
    root=pivot(k,"头部控制｜鱿鱼",headpos,k.root)
    root['replaces_vanilla_head']=True
    phase=.44 if k.slim else 0
    animate(root,lambda t:(.085*math.sin(t),.065*math.sin(t*2),.17*math.sin(t)),phase)
    # Thick lower cephalopod face flowing into a rear-tapered mantle, not a cap.
    ink="182A3B";dark="223B4D";mid="385265";light="546D80";edge="708899"
    c={}
    profile=[(-5,3,24,29),(-4,4,24,31),(-3,4,24,33),(-2,5,24,34),
             (-1,5,24,34),(0,5,24,35),(1,5,24,35),(2,5,24,35),
             (3,4,25,35),(4,4,26,35),(5,3,27,35),(6,2,28,35),(7,2,29,34),(8,1,30,34)]
    for y,r,lo,hi in profile:
      for z in range(lo,hi+1):
       w=r-(1 if z in (lo,hi) and r>=4 else 0)
       for x in range(-w,w):
        shade=dark if z<27 else mid if z<32 else light
        if y>=3 and (x*7+y*2+z)%9==0:shade=mid if z>=32 else dark
        if abs(x+.5)>w-.6 and z in (27,28):shade=light
        c[x,y,z]=shade
    for side in (-1,1):
      # Original squid eye colors, a large white sclera and asymmetric iris.
      for a in range(1,5):
       x=a if side>0 else -1-a
       for z in (26,27,28,29,30):
        if (a,z) in ((1,26),(4,26),(1,30),(4,30)):continue
        color=ink if a==4 or z==30 else "DDE5E4"
        if (a in (2,3) and z in (27,28)):color="101D29"
        if a==2 and z==28:color="F7F8EE"
        c[x,-6 if a<4 else -5,z]=color
      for a in (0,1):
        x=a if side>0 else -1-a;c[x,-6,24]=ink
    attach(voxels(k,"鱿鱼整头｜眼与后尖体节",c),root,headpos)
    for side in (-1,1):
      g={};origin=(side*4,2,30)
      fin=pivot(k,"左鳍关节" if side>0 else "右鳍关节",Vector(origin)-Vector(headpos),root)
      for y,r in [(-1,0),(0,1),(1,2),(2,3),(3,3),(4,3),(5,2),(6,1)]:
        for x in range(4,5+r):
          for z in (29,30):
            if x==4+r and z==29:continue
            a=x if side>0 else -x-1
            g[a,y,z]=edge if x==4+r else light if z==30 else mid
      attach(voxels(k,"鱿鱼｜左薄鳍" if side>0 else "鱿鱼｜右薄鳍",g),fin,origin)
      animate(fin,lambda t:(0,side*(.14+.29*math.sin(t*2)),side*.10*math.sin(t)),phase+side*.28)
    # Four front-visible and four staggered rear slender arms. Keys are
    # offset per arm so the tips do not twitch together or cross the torso.
    for i in range(8):
      side=-1 if i<4 else 1;j=i%4
      x=side*(1+j);a=x if side>0 else x-1
      y=-5-(j%2);base=(x,y,24)
      arm=pivot(k,f"触腕 {i+1:02d}｜根",Vector(base)-Vector(headpos),root)
      u={(a,y,23):mid,(a,y,22):mid,(a,y,21):dark,
         (a,y-1,22):light,(a,y-1,21):mid}
      attach(voxels(k,f"鱿鱼触腕 {i+1:02d} 上段",u),arm,base)
      joint=(x,y-.5,21.4);lower=pivot(k,f"触腕 {i+1:02d}｜末",Vector(joint)-Vector(base),arm)
      v={(a,y-1,20):mid,(a,y-1,19):dark,(a,y-2,18+(j%2)):light}
      if j%2==0:v[a,y-2,17]=mid
      attach(voxels(k,f"鱿鱼触腕 {i+1:02d} 末段",v),lower,joint)
      animate(arm,lambda t,s=side,j=j:(.25+.28*math.sin(t*2),s*(.10+j*.075)+.18*math.sin(t),s*.16*math.sin(t)),phase+i*.59)
      animate(lower,lambda t,s=side:(.22+.35*math.sin(t*2+.92),s*.15*math.sin(t),.07*math.cos(t)),phase+i*.59)
