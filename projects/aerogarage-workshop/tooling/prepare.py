#!/usr/bin/env python3
"""Generate a disposable flat creative world and versioned construction stages."""
import json, os, shutil, sys
from pathlib import Path
import nbtlib as n
from nbtlib import Compound as C, String as S, Int as I, Long as L, Byte as B, List as A
root=Path(__file__).resolve().parents[3]
instance=Path(sys.argv[1]).resolve()
out=Path(sys.argv[2]).resolve()
world=instance/'saves'/'AeroGarageWorkshop'
if world.exists(): raise SystemExit('Refusing to overwrite an existing world')
world.mkdir(parents=True)
out.mkdir(parents=True,exist_ok=True)
# Original exported building remains unmodified.
source=root/'projects/aerogarage-townscape/pack'
for folder in ('structure','structures'):
    p=world/'generated'/'aerogarage'/folder
    p.mkdir(parents=True)
    shutil.copy2(source/'data/aerogarage/structure/townscape_20261206.nbt',p/'townscape_20261206.nbt')
flat=C({'type':S('minecraft:flat'),'settings':C({'biome':S('minecraft:plains'),'lakes':B(0),'features':B(0),'structure_overrides':A[S]([]),'layers':A[C]([C({'height':I(1),'block':S('minecraft:bedrock')}),C({'height':I(132),'block':S('minecraft:dirt')}),C({'height':I(1),'block':S('minecraft:grass_block')})])})})
def noise(settings,biome):
    return C({'type':S('minecraft:noise'),'settings':S(settings),'biome_source':biome})
dims=C({'minecraft:overworld':C({'type':S('minecraft:overworld'),'generator':flat}),
'minecraft:the_nether':C({'type':S('minecraft:the_nether'),'generator':noise('minecraft:nether',C({'type':S('minecraft:multi_noise'),'preset':S('minecraft:nether')}))}),
'minecraft:the_end':C({'type':S('minecraft:the_end'),'generator':noise('minecraft:end',C({'type':S('minecraft:the_end')}))})})
data=C({'DataVersion':I(3955),'Version':C({'Name':S('1.21.1'),'Id':I(3955),'Series':S('main'),'Snapshot':B(0)}),'version':I(19133),
'LevelName':S('AeroGarageWorkshop'),'LastPlayed':L(0),'GameType':I(1),'allowCommands':B(1),'hardcore':B(0),'Difficulty':B(0),
'SpawnX':I(35),'SpawnY':I(70),'SpawnZ':I(-14),'SpawnAngle':n.Float(0),'Time':L(6000),'DayTime':L(6000),'initialized':B(1),
'WorldGenSettings':C({'seed':L(20261206),'generate_features':B(0),'bonus_chest':B(0),'dimensions':dims}),
'DataPacks':C({'Enabled':A[S]([S('vanilla'),S('mod_data')]),'Disabled':A[S]([])}),'enabled_features':A[S]([S('minecraft:vanilla')]),
'GameRules':C({k:S(v) for k,v in {'doDaylightCycle':'false','doWeatherCycle':'false','doMobSpawning':'false','doFireTick':'false','spawnRadius':'0','commandBlockOutput':'false'}.items()})})
n.File({'Data':data},gzipped=True).save(world/'level.dat')
# All design instructions are ordinary native /fill, /setblock and /place.
# Coordinates are guarded: extension never modifies original x16..47/z0..15.
stages=[]; current=[]; expected={}
def stage(name, camera):
    global current
    if current: stages.append(current)
    current=['FRAME '+name,'CMD tp @a '+camera]
def cmd(value): current.append('CMD '+value)
def fill(x1,y1,z1,x2,y2,z2,block):
    assert 50<=x1<=x2<=73 and 69<=y1<=y2<=85 and -2<=z1<=z2<=19
    assert (x2-x1+1)*(y2-y1+1)*(z2-z1+1)<=32768
    cmd(f'fill {x1} {y1} {z1} {x2} {y2} {z2} {block}')
    for x in range(x1,x2+1):
        for y in range(y1,y2+1):
            for z in range(z1,z2+1): expected[(x,y,z)]=block.split('[')[0]
def b(x,y,z,block):
    assert 50<=x<=73 and 69<=y<=85 and -2<=z<=19
    cmd(f'setblock {x} {y} {z} {block}')
    expected[(x,y,z)]=block.split('[')[0]
def m(block): return 'minecraft:'+block
stage('00-original','31 91 -30 facing 31 76 8')
cmd('gamemode spectator @a');cmd('time set noon');cmd('weather clear');cmd('gamerule doMobSpawning false')
cmd('forceload add 0 -32 95 31')
# Loading is separated from placement to allow server chunk loading.
stage('01-original-import','31 88 -22 facing 31 76 8')
cmd('place template aerogarage:townscape_20261206 16 70 0')
current += ['CHECK 33 71 7 create:white_seat','CHECK 46 71 7 create:white_seat']
stage('02-foundation','62 88 -19 facing 62 71 8')
fill(50,69,-2,73,69,19,m('stone_bricks'))
fill(51,70,0,72,70,18,m('grass_block'))
fill(53,70,2,70,70,16,m('polished_andesite'))
fill(54,71,3,69,71,15,m('spruce_planks'))
fill(52,70,-2,71,70,1,m('smooth_stone'))
fill(54,70,17,69,70,18,m('gravel'))
# Split ground floor: foyer/living and kitchen/bath.
stage('03-masonry','62 87 -20 facing 62 75 8')
for y0,y1 in [(72,75),(77,80)]:
    for x in (54,69): fill(x,y0,3,x,y1,15,m('bricks'))
    for z in (3,15): fill(54,y0,z,69,y1,z,m('bricks'))
    for x in (54,69):
        for z in (3,15): fill(x,y0,z,x,y1,z,m('stripped_dark_oak_log'))
    for x in (57,58,64,65):
        fill(x,y0+1,3,x,y0+2,3,m('glass'))
        fill(x,y0+1,15,x,y0+2,15,m('glass'))
    for z in (7,8,12):
        for x in (54,69): fill(x,y0+1,z,x,y0+2,z,m('glass'))
fill(54,76,3,69,76,15,m('dark_oak_planks'))
fill(55,76,4,58,76,10,m('air')) # actual stairwell aperture
fill(54,81,3,69,81,15,m('dark_oak_planks'))
for y in (72,73): b(61,y,3,m('air'))
b(61,72,3,m('spruce_door')+'[facing=south,half=lower,hinge=left,open=false,powered=false]')
b(61,73,3,m('spruce_door')+'[facing=south,half=upper,hinge=left,open=false,powered=false]')
for y in (72,73): b(62,y,15,m('air'))
b(62,72,15,m('spruce_door')+'[facing=north,half=lower,hinge=left,open=false,powered=false]')
b(62,73,15,m('spruce_door')+'[facing=north,half=upper,hinge=left,open=false,powered=false]')
# Stairs: five rises, each supported, unobstructed, west-side landing.
for i in range(4):
    y=72+i; z=5+i
    if i: fill(56,72,z,57,y-1,z,m('spruce_planks'))
    fill(56,y,z,57,y,z,m('spruce_stairs')+'[facing=south,half=bottom,shape=straight]')
fill(56,76,9,57,76,11,m('spruce_planks'))
# V04: replace the fifth stair (which overshot the floor) with a level landing.
# Guard the open edge without blocking the landing exit.
for z in (4,5,6,7,8): b(55,77,z,m('spruce_fence'))
for z in (4,5,6,7,8): b(58,77,z,m('spruce_fence'))
# Interior partitions and usable 2-block openings.
for y0 in (72,77):
    fill(63,y0,4,63,y0+3,14,m('smooth_sandstone'))
    fill(63,y0,8,63,y0+1,9,m('air'))
    fill(64,y0,11,68,y0+3,11,m('smooth_sandstone'))
    fill(66,y0,11,66,y0+1,11,m('air'))
stage('04-interiors','67.5 74 10 facing 66 73 4')
# Ground floor kitchen, living room and bathroom.
for x in range(65,69): b(x,72,4,m('smooth_quartz'))
b(66,72,4,m('smoker')+'[facing=south]'); b(68,72,4,m('cauldron'))
b(68,73,4,m('lantern'));b(65,72,5,m('barrel')+'[facing=up]')
for x in (65,66): b(x,72,8,m('spruce_fence'));b(x,73,8,m('spruce_pressure_plate'))
b(68,72,8,'create:white_seat');b(64,72,8,'create:white_seat')
b(65,72,13,m('white_concrete'));b(65,73,13,m('cauldron'));b(68,72,14,m('smooth_quartz_stairs')+'[facing=north]')
b(60,72,12,m('spruce_stairs')+'[facing=north]');b(61,72,12,m('spruce_stairs')+'[facing=north]')
b(60,72,10,m('brown_carpet'));b(61,72,10,m('brown_carpet'))
b(59,72,14,m('bookshelf'));b(60,72,14,m('bookshelf'))
b(61,75,8,m('lantern')+'[hanging=true]');b(66,75,8,m('lantern')+'[hanging=true]')
# Upper floor bedrooms, wardrobes, writing desk and bathroom.
for x in (65,67):
    b(x,77,5,m('white_bed')+'[facing=south,part=foot]');b(x,77,6,m('white_bed')+'[facing=south,part=head]')
b(68,77,4,m('barrel')+'[facing=south]');b(64,77,4,m('bookshelf'))
b(59,77,14,m('barrel')+'[facing=north]');b(60,77,14,m('bookshelf'))
b(61,77,13,m('spruce_fence'));b(61,78,13,m('spruce_pressure_plate'));b(61,77,12,'create:white_seat')
b(68,77,14,m('cauldron'));b(65,77,13,m('smooth_quartz'))
b(61,80,9,m('lantern')+'[hanging=true]');b(66,80,8,m('lantern')+'[hanging=true]')
stage('05-roof-garden','77 91 -12 facing 62 76 8')
# Pitched roof with timber ridge and inset dormer-like clerestory band.
for z in range(2,17):
    if z in (2,16):
        fill(53,81,z,70,81,z,m('dark_oak_planks'))
    for x in range(53,71):
        rise=min(x-53,70-x,3)
        y=81+rise
        b(x,y,z,m('deepslate_tile_stairs')+'[facing='+('east' if x<62 else 'west')+',half=bottom,shape=straight]' if rise<3 else m('deepslate_tile_slab')+'[type=top]')
for z in (3,15):
    fill(56,82,z,67,82,z,m('stripped_dark_oak_log')+'[axis=x]')
    fill(57,83,z,66,83,z,m('bricks'))
    fill(60,83,z,63,83,z,m('glass'))
# V02 exterior envelope: close the visible daylight gaps below the raised roof.
# Continuous solid backing under the sloped tiles, including the front/rear gables.
for z in range(2,17):
    for x in range(53,71):
        rise=min(x-53,70-x,3)
        if rise:
            fill(x,81,z,x,80+rise,z,m('dark_oak_planks'))
# Restore the glazed clerestory and its brick surround after backing the roof.
for z in (3,15):
    fill(57,83,z,66,83,z,m('bricks'))
    fill(60,83,z,63,83,z,m('glass'))
# Articulated stone window surrounds and a sheltered entrance, outside the wall.
for y0 in (72,77):
    for x in (57,64):
        fill(x-1,y0+1,2,x-1,y0+2,2,m('polished_andesite'))
        fill(x+2,y0+1,2,x+2,y0+2,2,m('polished_andesite'))
        fill(x-1,y0,2,x+2,y0,2,m('stone_brick_slab')+'[type=top]')
        fill(x-1,y0+3,2,x+2,y0+3,2,m('stone_brick_slab')+'[type=bottom]')
for x in (59,63):
    fill(x,72,1,x,74,1,m('stripped_dark_oak_log'))
fill(58,75,0,64,75,2,m('deepslate_tile_slab')+'[type=bottom]')
b(61,74,1,m('lantern')+'[hanging=true]')
for y in range(82,86): b(67,y,12,m('bricks'))
b(67,85,12,m('campfire')+'[lit=true,signal_fire=false]')
# Porch, edging, flowerbeds, boundary fence, modded mechanical detail.
fill(59,71,1,64,71,2,m('smooth_stone_slab')+'[type=bottom]')
for x in (55,68): b(x,71,1,m('dark_oak_fence'));b(x,72,1,m('lantern'))
for x in (52,71):
    for z in (4,6,8,10,12,14,16): b(x,71,z,m('flower_pot'))
for x in range(53,71): b(x,71,19,m('spruce_fence'))
b(62,71,19,m('spruce_fence_gate')+'[facing=north]')
b(52,71,17,'create:andesite_casing');b(71,71,17,'create:andesite_casing')
# V03: connect the raised front terrace to the surrounding ground and landscape
# the narrow side yards. Keep the entrance and existing house intact.
for x in range(59,65):
    b(x,70,-2,m('stone_brick_stairs')+'[facing=south,half=bottom,shape=straight]')
for x in (52,71):
    for z in (4,6,8,10,12,14,16):
        b(x,71,z,m('potted_fern' if z%4==0 else 'potted_red_tulip'))
for x in (51,72):
    for z in (5,6,9,10,13,14):
        b(x,71,z,m('azalea_leaves')+'[persistent=true]')
# Rear patio with a clear route from the back door to the gate.
fill(59,70,16,65,70,18,m('stone_bricks'))
for x in (56,68):
    b(x,71,17,m('spruce_fence')); b(x,72,17,m('lantern'))
for x in (56,57,58):
    b(x,71,18,m('spruce_stairs')+'[facing=north,half=bottom,shape=straight]')
stage('06-upper-floor','67.5 79 10 facing 66 78 5')
stage('07-street-front','62 76 -17 facing 62 76 5')
stage('08-aerial','46 101 -29 facing 45 75 7')
# V04 live state assertions: stairs rise south, landing and headroom remain clear.
for i in range(4):
    for x in (56,57):
        current.append(f'STATE {x} {72+i} {5+i} facing=south')
        current.append(f'STATE {x} {72+i} {5+i} half=bottom')
        for dy in (1,2): current.append(f'CHECK {x} {72+i+dy} {5+i} minecraft:air')
for x in (56,57):
    for z in (9,10,11):
        for y in (77,78): current.append(f'CHECK {x} {y} {z} minecraft:air')
# Validate every planned position by live registry ID (not merely command count).
for (x,y,z),block in sorted(expected.items()):
    # Air over floors may change into mod-free decorations only by explicit instructions.
    current.append(f'CHECK {x} {y} {z} {block}')
current.append('EXPORT')
stages.append(current)
(out/'plan.txt').write_text('\n'.join(line for s in stages for line in s)+'\n')
(out/'design-summary.json').write_text(json.dumps({'project':'AeroGarage Workshop v04','original_origin':[16,70,0],'extension_origin':[50,69,-2],'extension_size':[24,17,22],'planned_positions':len(expected),'phases':[s[0].split()[1] for s in stages]},indent=2))
# New disposable test only: do not modify the locked config in Git.
opts=instance/'options.txt'
if opts.exists():
    lines=opts.read_text().splitlines()
    values={'pauseOnLostFocus':'false','onboardAccessibility':'false','tutorialStep':'none'}
    opts.write_text('\n'.join([line for line in lines if line.split(':',1)[0] not in values]+[k+':'+v for k,v in values.items()])+'\n')
