"""Stage a reversible test-only ridge neighborhood, using the surveyed route elevations."""
from pathlib import Path
from collections import defaultdict,deque
import json

j=json.loads(Path('jj-city-walk-plan.json').read_text())
t=json.loads(Path('jj-city-terrain.json').read_text())
district=set(map(tuple,t['district']))
def owned(x,z):return (x//16,z//16) in district
survey={(x,z):(y,a,b) for x,z,y,a,b in t['columns']}
ground={p:y-(a=='snow') for p,(y,a,b) in survey.items()}
decks={}
rank={}
def pad_point(x,z,y,score,style):
    key=(x,z)
    if not owned(x,z): raise ValueError(f'build outside district: {key}')
    if key not in rank or score<rank[key]:
        if y < 2*(ground[key]+1)+1 or y > 2*(ground[key]+1)+6:
            raise ValueError(f'unsafe deck at {key}: {y} on {ground[key]}')
        decks[key]=(y,style)
        rank[key]=score
for name,rr in j['routes'].items():
    for x,z,y in rr:
        for dx in (-1,0,1):
            for dz in (-1,0,1):pad_point(x+dx,z+dz,y,10+abs(dx)+abs(dz),'street')
for label,cx,cz,y,r in [('plaza',830,1118,3440,4),('north_pad',831,1106,3438,2),('lookout',799,1118,3452,2)]:
    for dx in range(-r,r+1):
        for dz in range(-r,r+1):
            key=(cx+dx,cz+dz)
            if y>=2*(ground[key]+1)+1:
                pad_point(*key,y,0,label)

# Half-slab aprons join the two raised platforms to the approach.
for x in range(830,833):
    pad_point(x,1114,3439,-1,'street')
for z in range(1117,1120):
    pad_point(801,z,3451,-1,'street')
destinations={'plaza':(830,1118),'north_pad':(831,1106),'lookout':(799,1118)}
placed={}
def setblock(x,y,z,block):
    if not owned(x,z): raise ValueError('out of bounds')
    placed[(x,y,z)]=block

for (x,z),(h,style) in decks.items():
    y=(h-1)//2
    for gy in range(ground[(x,z)]+1,y):
        setblock(x,gy,z,'minecraft:tuff_bricks')
    full={'street':'spruce_planks','plaza':'polished_andesite','north_pad':'spruce_planks','lookout':'spruce_planks'}[style]
    half='polished_andesite_slab' if style=='plaza' else 'spruce_slab'
    setblock(x,y,z,'minecraft:'+((half+'[type=bottom]') if h%2 else full))

# Re-check the rasterized route after assigning foundation floor heights. A graph edge
# is a physical move between floor tops, not a link between sites on a map.
def free(p):
    x,z=p
    h=decks[p][0]
    return all((x,y,z) not in placed for y in range((h+1)//2,(h+1)//2+3))
root=destinations['plaza']
prev={root:None}
queue=deque([root])
while queue:
    x,z=queue.popleft()
    for a,b in ((x+1,z),(x-1,z),(x,z+1),(x,z-1)):
        p=(a,b)
        if p in prev or p not in decks or not free(p):continue
        if abs(decks[p][0]-decks[x,z][0])<=1:
            prev[p]=(x,z);queue.append(p)
verified={}
for name,end in destinations.items():
    if end not in prev: raise ValueError(f'cannot walk to {name} on the generated floor')
    p=end; path=[]
    while p is not None:
        path.append([*p,decks[p][0]])
        p=prev[p]
    verified[name]=path[::-1]

# Every above-ground write either replaces the original (single) snow layer
# or occupies air. Missing or unexpected blocks in a test world stop each write.
# Undo is generated only for those known originals, in reverse placement order.
pack=Path('run/saves/JJ Nations QA/datapacks/jj_city_pilot')
target=pack/'data/jj_city/function'; target.mkdir(parents=True,exist_ok=True)
(pack/'pack.mcmeta').write_text(json.dumps({'pack':{'pack_format':48,'description':'JJ ridge test: foundation and floor only'}}))
go=[];undo=[];check=['scoreboard objectives add jjcityverify dummy','scoreboard players set JJFloor jjcityverify 0']
for (x,y,z),block in placed.items():
    surface,material,_=survey[x,z]
    if y<=ground[x,z]:raise ValueError('would remove solid terrain')
    layers=t['snow_layers'].get(f'{x},{z}',1)
    orig=f'minecraft:snow[layers={layers}]' if y==surface and material=='snow' else 'minecraft:air'
    command=f'execute if block {x} {y} {z} {orig} run setblock {x} {y} {z} {block}'
    go.append(command)
    check.append(f'execute if block {x} {y} {z} {block} run scoreboard players add JJFloor jjcityverify 1')
    undo.insert(0,f'execute if block {x} {y} {z} {block} run setblock {x} {y} {z} {orig}')
go.append('tellraw @s {"text":"JJ pilot placed over surveyed ground; QA only","color":"gold"}')
(target/'build.mcfunction').write_text('\n'.join(go)+'\n')
check+=['tellraw @s [{"text":"JJ floor blocks verified: "},{"score":{"name":"JJFloor","objective":"jjcityverify"}}]','scoreboard objectives remove jjcityverify']
(target/'verify.mcfunction').write_text('\n'.join(check)+'\n')
(target/'undo.mcfunction').write_text('\n'.join(undo)+'\n')
report={'destination_paths':verified,'deck_tiles':len(decks),'commands':len(placed),'world_edits_now':False,
        'external_approach':False,'box':[min(x for x,y,z in placed),min(y for x,y,z in placed),min(z for x,y,z in placed),
                        max(x for x,y,z in placed),max(y for x,y,z in placed),max(z for x,y,z in placed)]}
Path('jj-city-pilot-placement.json').write_text(json.dumps(report,indent=1))
print({**report,'destination_paths':{k:len(v)-1 for k,v in verified.items()}})
