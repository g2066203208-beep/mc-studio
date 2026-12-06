#!/usr/bin/env python3
"""Versioned, guarded edits to Java structure NBT. Never overwrite the original."""
import argparse, copy, hashlib, json, pathlib, re
import nbtlib
from nbtlib import Compound, List, Int, String

ID = re.compile(r'^[a-z0-9_.-]+:[a-z0-9_./-]+$')
def digest(p): return hashlib.sha256(p.read_bytes()).hexdigest()
def state_key(s): return (str(s['Name']),tuple(sorted((str(k),str(v)) for k,v in s.get('Properties',{}).items())))
def state_for(spec):
    name=spec['id']; props=spec.get('state',{})
    if not ID.fullmatch(name) or not isinstance(props,dict) or any(not isinstance(v,str) or not re.fullmatch(r'[a-z0-9_]+',k) or not re.fullmatch(r'[a-z0-9_-]+',v) for k,v in props.items()): raise ValueError('Invalid block state')
    c=Compound({'Name':String(name)})
    if props:c['Properties']=Compound({k:String(v) for k,v in props.items()})
    return c
def apply_patch(source,patch,out):
    if source.resolve()==out.resolve():raise ValueError('Never overwrite source')
    if digest(source)!=patch['base_sha256']:raise ValueError('Base NBT checksum mismatch')
    n=nbtlib.load(source)
    if 'palette' not in n or 'palettes' in n:raise ValueError('Only single-palette structure templates supported')
    size=tuple(map(int,n['size']));palette=n['palette'];blocks=n['blocks']
    indexes={tuple(map(int,b['pos'])):b for b in blocks}
    if len(indexes)!=len(blocks):raise ValueError('Duplicate positions')
    keys={state_key(s):i for i,s in enumerate(palette)}
    changed=[]
    seen=set()
    for edit in patch['edits']:
        pos=tuple(edit['pos'])
        if len(pos)!=3 or any(type(v) is not int or v<0 or v>=size[i] for i,v in enumerate(pos)) or pos in seen:raise ValueError('Invalid/duplicate edit coordinate')
        seen.add(pos);old=indexes.get(pos)
        old_state=palette[int(old['state'])] if old is not None else Compound({'Name':String('minecraft:air')})
        if state_key(old_state)!=state_key(state_for(edit['expect'])):raise ValueError('Expected original block mismatch: '+str(pos))
        if old is not None and 'nbt' in old:raise ValueError('Refusing to replace a block entity without a dedicated migration')
        new=state_for(edit['set']);key=state_key(new)
        if key not in keys:keys[key]=len(palette);palette.append(new)
        if old is None:
            old=Compound({'pos':List[Int](pos),'state':Int(keys[key])});blocks.append(old);indexes[pos]=old
        else:old['state']=Int(keys[key])
        changed.append(list(pos))
    out.parent.mkdir(parents=True,exist_ok=True)
    n.save(out,gzipped=True)
    return {'base_sha256':patch['base_sha256'],'result_sha256':digest(out),'changed_positions':changed,'data_version':int(n['DataVersion'])}
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('source',type=pathlib.Path);p.add_argument('patch',type=pathlib.Path);p.add_argument('out',type=pathlib.Path);a=p.parse_args()
    print(json.dumps(apply_patch(a.source,json.loads(a.patch.read_text()),a.out),indent=2))
