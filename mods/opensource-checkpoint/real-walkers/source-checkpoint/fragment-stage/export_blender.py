"""Export the authored Nightmare clip's settled mesh (frame 87) as a compact bone-local binary.
Usage: blender -b '四阶梦魇-黑核拼身.blend' --python export.py -- /output/directory
The file holds only geometry, normals, and UVs, never skin PNGs.
"""
import bpy,sys,struct,math,re
from pathlib import Path
from mathutils import Vector
s=bpy.context.scene;s.frame_set(87);bpy.context.view_layer.update()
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
    cx=(-1.56,1.56)[j]
    piv=[Vector((cx,0,24*unit)),Vector((cx,0,24*unit)),Vector((cx-5*unit,0,(22-.5*j)*unit)),Vector((cx+5*unit,0,(22-.5*j)*unit)),Vector((cx-1.9*unit,0,12*unit)),Vector((cx+1.9*unit,0,12*unit))]
    batches={}
    def emit(o,bone,layer,role=255,fracture=0,chain=0):
        M=o.matrix_world.copy();N=M.to_3x3().inverted().transposed();step=unit if layer<2 else .04
        for points,uv,normal,index in merged(o,step):
            material=2 if layer==0 and index else layer
            key=bone,material,role,fracture,chain
            dst=batches.setdefault(key,[])
            normal=norm((N@normal).normalized())
            fade_tip=o.name.startswith(('tapered fingertip','thumb tip'))
            tip_height=max((v.co.z for v in o.data.vertices),default=.16)
            def alpha(p):
                return max(.025,1-.975*max(0,min(1,p.z/tip_height))) if fade_tip and tip_height>0 else 1.
            dst.append((*normal,*(v for p,t in zip(points,uv) for v in (*coord((M@p)-piv[bone]),t[0],alpha(p) if material==3 else 1-t[1]))))
    for o in bpy.data.objects:
        if o.type!='MESH':continue
        hit=re.fullmatch(re.escape(n)+r' · (Head|Core|Right arm|Left arm|Right leg|Left leg) / (\d+) / (skin|outer)',o.name)
        if hit:emit(o,roles[hit[1]],0 if hit[3]=='skin' else 1,fracture=int(hit[2]));continue
    col=bpy.data.collections[n+' · core and seven hands']
    chain_index=0
    for o in col.objects:
        if o.type!='MESH':continue
        if o.name.startswith('Obsidian pixel core'):emit(o,1,4);continue
        if o.name.startswith('Core seam particles'):emit(o,1,5);continue
        if o.name.startswith('floating shadow link'):
            h,i=divmod(chain_index,9);chain_index+=1
            emit(o,IDs[h],6,h,chain=i+1);continue
        p=o
        while p and not re.match(re.escape(n)+r' · hand \d+ holds ',p.name):p=p.parent
        if p:
            h=int(re.search(r'hand (\d+)',p.name)[1])-1
            emit(o,IDs[h],3,h)
    assert chain_index==63
    assert {k[2] for k in batches if k[1]==3}==set(range(7))
    with (dest/(n.lower()+'.rwm')).open('wb') as f:
        f.write(struct.pack('>II',0x52574D31,len(batches)))
        for (bone,layer,hand,frag,chain),faces in sorted(batches.items()):
            f.write(struct.pack('>BBBBBH',bone,layer,hand,frag,chain,len(faces)))
            for face in faces:
                f.write(struct.pack('>3b',*(round(a*127) for a in face[:3])))
                for k in range(4):
                    x,y,z,u,v=face[3+k*5:8+k*5]
                    f.write(struct.pack('>hhhHH',round(x*128),round(y*128),round(z*128),round(max(0,min(1,u))*65535),round(max(0,min(1,v))*65535)))
    print(n,[(i,sum(len(v) for k,v in batches.items() if k[1]==i)) for i in range(7)])
