#!/usr/bin/env python3
"""Project each exact Godone rank halo into the same square coin model."""
import json, os, re, shutil, subprocess, tempfile
from pathlib import Path
from PIL import Image, ImageDraw

root=Path(__file__).resolve().parent.parent
res=root/'src/main/resources/assets/realwalkers'
source=(root/'src/main/java/dev/realwalkers/AngelRankHalo.java').read_text()
start=source.index('   private static AngelRankHalo.Kit[] make()')
end=source.index('   private static void mesh(',start)
pure=source[start:end].replace('AngelRankHalo','HaloExtract')
norm=re.search(r'private static final int\[\]\[\] NORMAL = .*?;',source).group()
java='''import java.util.*;
import java.util.Map.Entry;
@SuppressWarnings({"unchecked","rawtypes"})
class HaloExtract {
'''+norm+pure+'''
record Cell(int x,int y,int z){}
record Face(Cell p,int side,int color){}
record Kit(List<Face> main,List<Face> orbit){}
public static void main(String[] args){
  var kits=make();
  for(int i=1;i<=6;i++){
     for(Face f:kits[i].main)if(f.side==0)System.out.println(i+" A "+f.p.x+" "+f.p.z);
     for(Face f:kits[i].orbit)if(f.side==0)System.out.println(i+" B "+f.p.x+" "+f.p.z);
     if(i==6)for(Face f:star())if(f.side==0)System.out.println(i+" S "+f.p.x+" "+f.p.z);
  }
}
}
'''
java_bin=Path(os.environ["JAVA_HOME"])/'bin/java' if os.environ.get("JAVA_HOME") else shutil.which('java')
with tempfile.TemporaryDirectory() as td:
    src=Path(td)/'HaloExtract.java';src.write_text(java)
    lines=subprocess.check_output([str(java_bin),str(src)],text=True).splitlines()
masks=[{} for _ in range(6)]
for line in lines:
    i,layer,x,z=line.split()
    masks[int(i)-1][(int(x),int(z))]=layer
assert [len(m) for m in masks]==[36,48,41,48,100,127], [len(m) for m in masks]

# The decal itself is deliberately 8x8. No digits, border, or custom metal texture.
# For the unchanged five icons, every lit pixel is a projection of their exact
# existing Godone halo; the authored exception is the fourth-tier crown.
crown=(
 "........",
 "...##...",
 "#..##..#",
 "##.##.##",
 ".######.",
 ".######.",
 "..####..",
 "........",
)
grids=[]
for i,mask in enumerate(masks,1):
    if i==4:
        cells={(x,y):'A' for y,row in enumerate(crown) for x,value in enumerate(row) if value=='#'}
    else:
        cells={}
        order={'A':1,'B':2,'S':3}
        for (x,z),layer in mask.items():
            key=(4+(x*5+8)//17,4+(z*5+8)//17)
            if order[layer]>order.get(cells.get(key),0):cells[key]=layer
    grids.append(cells)
assert len({frozenset(m) for m in grids})==6
assert all(all(0<=x<8 and 0<=y<8 for x,y in m) for m in grids)

models=res/'models/item';models.mkdir(parents=True,exist_ok=True)
textures=res/'textures/item';textures.mkdir(parents=True,exist_ok=True)
def dump(path,o):path.write_text(json.dumps(o,indent=2)+'\n')
def box(lo,hi,tex):
    return dict(**{'from':lo,'to':hi},faces={name:{'uv':[0,0,16,16],'texture':'#'+tex}
           for name in ('up','down','east','west','north','south')})
faces=box([4,4,7.25],[12,12,8.75],'native_metal')
north={'from':[4,4,7.24],'to':[12,12,7.24],'faces':{'north':{'uv':[0,0,16,16],'texture':'#front'}}}
south={'from':[4,4,8.76],'to':[12,12,8.76],'faces':{'south':{'uv':[0,0,16,16],'texture':'#back'}}}
dump(models/'angel_coin.json',dict(ambientocclusion=False,textures={'particle':'#native_metal'},
     elements=[faces,north,south],display={
     'gui':dict(rotation=[13,160,-3],translation=[0,0,0],scale=[1.10]*3),
     'ground':dict(rotation=[0,0,0],translation=[0,2,0],scale=[0.50]*3),
     'firstperson_righthand':dict(rotation=[0,150,0],translation=[0,2,0],scale=[0.43]*3),
     'firstperson_lefthand':dict(rotation=[0,210,0],translation=[0,2,0],scale=[0.43]*3),
     'thirdperson_righthand':dict(rotation=[0,110,0],translation=[0,2,0],scale=[0.41]*3),
     'thirdperson_lefthand':dict(rotation=[0,250,0],translation=[0,2,0],scale=[0.41]*3),
     'fixed':dict(rotation=[0,0,0],translation=[0,0,0],scale=[1]*3)}))

native=('copper_block','iron_block','gold_block','emerald_block','diamond_block','netherite_block')
# Our decal contributes only a few high contrast pixels; the resource pack
# controls the native block underneath and every side of the thin coin.
for n,mask in enumerate(grids,1):
    palette={'A':(255,245,205,255),'B':(229,215,163,255),'S':(255,255,245,255)}
    overlay=Image.new('RGBA',(8,8))
    for x,y in mask:
        if y+1<8 and (x,y+1) not in mask:
            overlay.putpixel((x,y+1),(24,22,29,230))
    for (x,y),layer in mask.items():overlay.putpixel((x,y),palette[layer])
    overlay.save(textures/f'angel_coin_{n}_front_overlay.png')
    dump(models/f'angel_coin_{n}.json',dict(parent='realwalkers:item/angel_coin',textures={
       'front':f'realwalkers:item/angel_coin_{n}_front_overlay',
       'back':f'realwalkers:item/angel_coin_{n}_front_overlay',
       'native_metal':f'minecraft:block/{native[n-1]}'}))
print('Six unique 8x8 decals, no numerals:',[len(m) for m in grids])
