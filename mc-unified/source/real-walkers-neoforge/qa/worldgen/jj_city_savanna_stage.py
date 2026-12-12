"""Only stage the QA foundation and floor; leave the existing village, trees and terrain alone."""
import json
from pathlib import Path
from collections import Counter,deque

t=json.loads(Path('jj-city-savanna-qa-bound.json').read_text())
g={(x,z):(y,a,b) for x,z,y,a,b in t['columns']}
f=json.loads(Path('jj-city-savanna-floor.json').read_text())
strict={'grass_block','dirt','coarse_dirt','podzol','stone','sandstone'}
plants={'short_grass','dandelion','poppy'}
block={}
for x,z,deck,kind in f['floors']:
    assert z>=-11118 and (x,z) in g
    y,a,b=g[x,z]
    base=y-(a in plants)
    assert (b if a in plants else a) in strict
    gy=(deck-1)//2
    assert gy>=base+1 and gy<=base+6
    for k in range(base+1,gy):
        block[x,k,z]=('sandstone',('minecraft:'+a) if k==y and a in plants else 'minecraft:air')
    top=['smooth_sandstone','cut_sandstone','smooth_sandstone','cut_sandstone','smooth_sandstone','cut_sandstone','smooth_sandstone']
    if deck%2: material='smooth_sandstone_slab[type=bottom]'
    elif kind=='road': material='sandstone'
    else: material=top[int(kind[3:])]
    block[x,gy,z]=material,'minecraft:'+a if gy==y and a in plants else 'minecraft:air'
assert len(block)<28000
path=Path('run/saves/JJ Nations QA/datapacks/jj_savanna_floors')
d=path/'data/jj_savanna/function'; d.mkdir(parents=True,exist_ok=True)
(path/'pack.mcmeta').write_text(json.dumps({'pack':{'pack_format':48,'description':'Multi-block QA foundation only'}}))
go=[];verify=['scoreboard objectives add jjsavcheck dummy','scoreboard players set JJSavFloor jjsavcheck 0']
undo=[]
for (x,y,z),(expected,original) in block.items():
    go.append(f'execute if block {x} {y} {z} {original} run setblock {x} {y} {z} minecraft:{expected}')
    # A plant can disappear from passive block updates before its turn.
    # Air at that exact expected plant column is also safe; never replace any new solid.
    if original!='minecraft:air':
        go.append(f'execute if block {x} {y} {z} minecraft:air run setblock {x} {y} {z} minecraft:{expected}')
    verify.append(f'execute if block {x} {y} {z} minecraft:{expected} run scoreboard players add JJSavFloor jjsavcheck 1')
    undo.append(f'execute if block {x} {y} {z} minecraft:{expected} run setblock {x} {y} {z} {original}')
verify.extend(['tellraw @s [{"text":"JJ_SAVANNA_VERIFIED "},{"score":{"name":"JJSavFloor","objective":"jjsavcheck"}}]','scoreboard objectives remove jjsavcheck'])
for n,lines in [('build',go),('verify',verify),('undo',reversed(undo))]:
    (d/(n+'.mcfunction')).write_text('\n'.join(lines)+'\n')
floor={(x,z):v for x,z,v,_ in f['floors']}
x,z,h=f['root']
# Pick the longest straight walk in the central network for the survival capture.
strides=[]
for x0,z0 in floor:
 for dx,dz,angle in [(1,0,-90),(0,1,0)]:
    k=0; rate=0
    while (x0+(k+1)*dx,z0+(k+1)*dz) in floor:
        u=floor[x0+k*dx,z0+k*dz]; v=floor[x0+(k+1)*dx,z0+(k+1)*dz]
        if abs(u-v)>1:break
        k+=1;rate+=abs(u-v)
    if k>=9:strides.append((k,-rate,x0,z0,floor[x0,z0]/2,angle))
if not strides:raise ValueError("no straight walk in city pad network")
n,_,wx,wz,wy,yaw=max(strides)
report={'tiles':len(f['floors']),'counts':f['counts'],'blocks':len(block),'bounds':f['bounds'],
 'camera':{'x':(f['bounds'][0]+f['bounds'][2])/2,'z':(f['bounds'][1]+f['bounds'][3])/2,'y':max(y for x,y,z in block)+75},
 'walk':{'x':wx+.5,'z':wz+.5,'y':wy,'yaw':yaw,'clear_tiles':n}}
Path('jj-city-savanna-placement.json').write_text(json.dumps(report,indent=2)); print(json.dumps(report))
