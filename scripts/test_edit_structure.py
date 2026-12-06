import copy,json,pathlib,tempfile,sys,hashlib
import nbtlib
from nbtlib import Compound,String
from edit_structure import apply_patch,digest,state_key
base=pathlib.Path('projects/aerogarage-townscape/pack/data/aerogarage/structure/townscape_20261206.nbt')
n=nbtlib.load(base);oldhash=digest(base)
# A real edit of a COPY of the existing native building, not a user design change.
candidate=next(b for b in n['blocks'] if 'nbt' not in b and str(n['palette'][int(b['state'])]['Name']) not in ('minecraft:air','minecraft:structure_void','minecraft:cave_air'))
pos=list(map(int,candidate['pos']));old=n['palette'][int(candidate['state'])]
spec={'id':str(old['Name']),'state':{str(k):str(v) for k,v in old.get('Properties',{}).items()}}
new={'id':'minecraft:stone_bricks' if spec['id']!='minecraft:stone_bricks' else 'minecraft:bricks'}
patch={'base_sha256':oldhash,'edits':[{'pos':pos,'expect':spec,'set':new}]}
with tempfile.TemporaryDirectory() as tmp:
    dest=pathlib.Path(tmp)/'townscape-edit.nbt';result=apply_patch(base,patch,dest);r=nbtlib.load(dest)
    assert digest(base)==oldhash
    assert n['entities']==r['entities'] and n['size']==r['size'] and n['DataVersion']==r['DataVersion']
    before={tuple(map(int,b['pos'])):(state_key(n['palette'][int(b['state'])]),b.get('nbt')) for b in n['blocks']}
    after={tuple(map(int,b['pos'])):(state_key(r['palette'][int(b['state'])]),b.get('nbt')) for b in r['blocks']}
    assert before.keys()==after.keys()
    assert [p for p in before if before[p]!=after[p]]==[tuple(pos)]
    assert sum(b.get('nbt') is not None for b in r['blocks'])==27
    try:apply_patch(base,{**patch,'base_sha256':'wrong'},dest)
    except ValueError:pass
    else:raise AssertionError('Bad base accepted')
    print('PASS native edit copy: exactly one changed block, all 27 block entity NBT payloads preserved, original unchanged')
    print(json.dumps({'position':pos,'before':spec,'after':new,**result}))
