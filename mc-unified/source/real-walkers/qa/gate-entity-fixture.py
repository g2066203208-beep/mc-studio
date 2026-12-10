#!/usr/bin/env python3
"""Generate a narrowly scoped datapack for a disposable Minecraft 1.21.1 portal fixture."""
from pathlib import Path
import json,sys,uuid,struct
p=Path(sys.argv[1]);p.mkdir(parents=True,exist_ok=False)
root=p/'data/gateqa/function';root.mkdir(parents=True)
tags=p/'data/minecraft/tags/function';tags.mkdir(parents=True)
(p/'pack.mcmeta').write_text(json.dumps({'pack':{'pack_format':48,'description':'Temporary cloud gate entity verification'}})+'\n')
(tags/'tick.json').write_text('{"values":["gateqa:tick"]}\n')
def put(name,lines): (root/(name+'.mcfunction')).write_text('\n'.join(lines)+'\n')
types=[
 ('item','item',.72,.34,318.02,128.54,'Item:{id:"minecraft:amethyst_shard",count:5},Age:99s,PickupDelay:32767s,NoGravity:1b'),
 ('arrow','arrow',.28,.34,318.47,128.20,'NoGravity:1b,damage:3.75d,pickup:2b,crit:1b'),
 ('fall','falling_block',.5,.5,318.27,129.25,'BlockState:{Name:"minecraft:red_sand"},DropItem:0b,Time:1,CancelDrop:1b'),
 ('rabbit','rabbit',.63,.66,318.05,128.73,'NoGravity:1b,PersistenceRequired:1b,Health:2.5f,RabbitType:4,DeathLootTable:"minecraft:empty",Rotation:[35f,0f]'),
]
if '--live-rabbit-only' in sys.argv:
    types=[types[-1]]
dims={'up':('minecraft:overworld','angel_cloud_gate:heaven'),'down':('angel_cloud_gate:heaven','minecraft:overworld')}
tick=['execute unless data storage gateqa:state armed run return 0']
for cycle,(src,dst) in dims.items():
    sy,dy=(319,128) if cycle=='up' else (127,319)
    put(cycle,[f'execute in {src} positioned 0.5 {sy} 0.5 run function gateqa:{cycle}_spawn'])
    commands=[f'data modify storage gateqa:state {cycle} set value {{}}',
              'data modify storage gateqa:state armed set value 1b']
    for i,(kind,ent,x,z,hup,hdown,rest) in enumerate(types):
        name='gateqa_'+cycle+'_'+kind
        u=uuid.UUID(f'029e5a52-3f66-46eb-9865-000000000{10+i+(0 if cycle=="up" else 10):03d}')
        uid=','.join(str(v) for v in struct.unpack('>4i',u.bytes))
        v=(.47,.43,.55,.51)[i]*(1 if cycle=='up' else -1)
        y=hup if cycle=='up' else hdown
        commands.extend([
           f'data modify storage gateqa:state {cycle}.{kind} set value []',
           f'summon minecraft:{ent} {x} {y} {z} {{UUID:[I;{uid}],Tags:["dot_gate_entity_qa","{name}"],Motion:[0.0d,{v}d,0.0d],{rest}}}',
           f'data modify storage gateqa:state {cycle}.before_{kind} set from entity @e[tag={name},limit=1]',
        ])
        tick.append(f'execute in {dst} positioned 0.5 {dy} 0.5 as @e[tag={name},tag=!gateqa_seen,distance=..8] run function gateqa:{cycle}_{kind}')
        put(cycle+'_'+kind,[
            f'data modify storage gateqa:state {cycle}.{kind} append from entity @s',
            f'data modify storage gateqa:state {cycle}.source_has_{kind} set value 0b',
            f'execute in {src} positioned 0.5 {sy} 0.5 if entity @e[tag={name},distance=..8] run data modify storage gateqa:state {cycle}.source_has_{kind} set value 1b',
            'tag @s add gateqa_seen',
            'data merge entity @s {Motion:[0.0d,0.0d,0.0d],NoGravity:1b}',
        ])
    if cycle=='up':
        commands+=['summon minecraft:item 1.50 318.20 0.5 {Tags:["dot_gate_entity_qa","gateqa_up_control"],NoGravity:1b,PickupDelay:32767s,Motion:[0.0d,0.42d,0.0d],Item:{id:"minecraft:stick",count:1}}']
        tick+=['execute in angel_cloud_gate:heaven positioned 0.5 128 0.5 if entity @e[tag=gateqa_up_control,distance=..8] run data modify storage gateqa:state control_crossed set value 1b']
    put(cycle+'_spawn',commands)
put('tick',tick)
put('cleanup',[
    'execute in minecraft:overworld run kill @e[tag=dot_gate_entity_qa]',
    'execute in angel_cloud_gate:heaven run kill @e[tag=dot_gate_entity_qa]',
    'data remove storage gateqa:state armed',
])

put('prepare',[
    'execute in minecraft:overworld run forceload add 0 0',
    'execute in angel_cloud_gate:heaven run forceload add 0 0',
    'execute in angel_cloud_gate:heaven if block 0 127 0 air run setblock 0 127 0 angel_cloud_gate:cloud_pane',
    'execute in minecraft:overworld if block 0 319 0 air run setblock 0 319 0 angel_cloud_gate:cloud_pane',
])
put('resetworld',[
    'function gateqa:cleanup',
    'execute in angel_cloud_gate:heaven if block 0 127 0 angel_cloud_gate:cloud_pane run setblock 0 127 0 air',
    'execute in minecraft:overworld if block 0 319 0 angel_cloud_gate:cloud_pane run setblock 0 319 0 air',
    'execute in minecraft:overworld if block 0 317 0 minecraft:red_sand run setblock 0 317 0 air',
    'execute in angel_cloud_gate:heaven run forceload remove 0 0',
    'execute in minecraft:overworld run forceload remove 0 0',
])
