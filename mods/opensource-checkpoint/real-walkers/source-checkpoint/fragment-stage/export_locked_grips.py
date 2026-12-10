"""Export the authored Nightmare clip's settled mesh (frame 1) as a compact bone-local binary.
Usage: blender -b '四阶梦魇-黑核拼身.blend' --python export.py -- /output/directory
The file holds only geometry, normals, and UVs, never skin PNGs.
"""
import bpy,sys,struct,math,re
from pathlib import Path
from mathutils import Vector
s=bpy.context.scene;s.frame_set(1);bpy.context.view_layer.update()
dest=Path(sys.argv[sys.argv.index('--')+1]);dest.mkdir(parents=True,exist_ok=True)
roles={'Head':0,'Core':1,'Right arm':2,'Left arm':3,'Right leg':4,'Left leg':5}
IDs=[0,1,1,2,3,4,5]
unit=.079

def merged(o,step,skip_detail=False):
    # All authored surfaces are voxel grid quads. Merge by signed plane and material, keeping original UV corners.
    data=o.data;ul=data.uv_layers.active;planes={}
    for p in data.polygons:
        if len(p.vertices)!=4:raise ValueError('not voxel quad')
        ps=[data.vertices[i].co.copy() for i in p.vertices];axis=max(range(3),key=lambda j:abs(p.normal[j]))
        sign=1 if p.normal[axis]>0 else -1;axes=[j for j in range(3) if j!=axis];a,b=axes
        k=(axis,sign,round(ps[0][axis],5),p.material_index)
        q=planes.setdefault(k,{});ij=[(round(v[a]/step*2),round(v[b]/step*2)) for v in ps]
        start=min(x[0] for x in ij),min(x[1] for x in ij)
        if max(x[0] for x in ij)-start[0]!=2 or max(x[1] for x in ij)-start[1]!=2:
            yield ps,[ul.data[i].uv.copy() for i in p.loop_indices] if ul else [(0.5,0.5)]*4,p.normal.copy(),p.material_index
            continue
        q[start]={u:(pnt,ul.data[l].uv.copy() if ul else (.5,.5)) for u,pnt,l in zip(ij,ps,p.loop_indices)}
    for (axis,sign,plane,mat),q in planes.items():
        while q:
            x,y=min(q);X=x+2;Y=y+2
            while (X,y) in q:X+=2
            while all((i,Y) in q for i in range(x,X,2)):Y+=2
            corn=[(x,y),(X,y),(X,Y),(x,Y)]
            coords={key:val for i in range(x,X,2) for j in range(y,Y,2) for key,val in q.pop((i,j)).items() if key in corn}
            pts=[coords[k][0] for k in corn];uv=[coords[k][1] for k in corn]
            if (pts[1]-pts[0]).cross(pts[2]-pts[0])[axis]*sign<0:pts.reverse();uv.reverse()
            n=Vector((0,0,0));n[axis]=sign;yield pts,uv,n,mat

def coord(v):
    return v.x/unit,-v.z/unit,v.y/unit

def norm(v):
    return v.x,-v.z,v.y

for j,n in enumerate(('Steve','Alex')):
    cx=(-1.24,1.24)[j]
    piv=[Vector((cx,0,24*unit)),Vector((cx,0,24*unit)),Vector((cx-5*unit,0,(22-.5*j)*unit)),Vector((cx+5*unit,0,(22-.5*j)*unit)),Vector((cx-1.9*unit,0,12*unit)),Vector((cx+1.9*unit,0,12*unit))]
    batches={}
    def emit(o,bone,layer,hand):
        if not o.data.polygons:return
        M=o.matrix_world.copy();N=M.to_3x3().inverted().transposed()
        faces=merged(o,unit) if layer<2 else (([o.data.vertices[k].co.copy() for k in p.vertices],[(.5,.5)]*4,p.normal.copy(),0) for p in o.data.polygons)
        dst=batches.setdefault((bone,layer,hand,0,0),[])
        fade=o.name.endswith(('fading tip','Short vapor end'))
        tipmax=max(v.co.z for v in o.data.vertices)
        for points,uv,normal,_ in faces:
            normal=norm((N@normal).normalized())
            def endalpha(p):
                q=max(0,min(1,p.z/tipmax)) if tipmax else 1
                return .001+max(0,1-q*1.45)**2*.89
            dst.append((*normal,*(v for p,t in zip(points,uv) for v in (*coord((M@p)-piv[bone]),t[0],endalpha(p) if fade else 1 if layer==3 else 1-t[1]))))
    parts={'头':0,'躯干':1,'右臂至手':2,'左臂至手':3,'右腿至脚':4,'左腿至脚':5}
    role={'Back of head':(0,1),'Opposite forearm':(2 if j==0 else 3,2),'Contralateral shin':(5 if j==0 else 4,5)}
    for o in bpy.data.objects:
        if o.type!='MESH':continue
        if o.name.startswith(n+'｜'):
            x,k=o.name.split('｜')[1:];emit(o,parts[x],0 if k=='内层' else 1,255)
        if o.name.startswith(n+' | ') and any(' | '+r+' | ' in o.name for r in role):
            r=o.name.split(' | ')[1];b,h=role[r];emit(o,b,3,h)
    assert len({k[2] for k in batches if k[1]==3})==3
    with (dest/(n.lower()+'.rwm')).open('wb') as f:
        f.write(struct.pack('>II',0x52574D31,len(batches)))
        for (bone,layer,hand,frag,chain),faces in sorted(batches.items()):
            if not faces:raise ValueError('Empty batch')
            f.write(struct.pack('>BBBBBH',bone,layer,hand,frag,chain,len(faces)))
            for face in faces:
                f.write(struct.pack('>3b',*(round(a*127) for a in face[:3])))
                for k in range(4):
                    x,y,z,u,v=face[3+k*5:8+k*5]
                    f.write(struct.pack('>hhhHH',round(x*128),round(y*128),round(z*128),round(max(0,min(1,u))*65535),round(max(0,min(1,v))*65535)))
    print(n, sum(map(len,batches.values())), 'quads', len(batches), 'batches')
