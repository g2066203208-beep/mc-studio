"""Check geometry and correct standard-piano accidental pattern on saved file."""
import bpy
sc=next(s for s in bpy.data.scenes if s.name.startswith('02 Electronic'))
keys={o['midi']:o for o in sc.objects if 'midi' in o}
assert set(keys)==set(range(21,109))
assert len(set(o.data for o in keys.values()))==88
assert sum(o['natural'] for o in keys.values())==52
assert sum(not o['natural'] for o in keys.values())==36
assert all(o['natural']==(i%12 not in {1,3,6,8,10}) for i,o in keys.items())
assert all(keys[i].location.x<keys[i+1].location.x for i in range(21,108))
assert all(o.dimensions.y>keys[22].dimensions.y for o in keys.values() if o['natural'])
assert all(o.location.z>keys[21].location.z for o in keys.values() if not o['natural'])
case=next(o for o in sc.objects if o.name=='Dark wrapped structural shell')
assert abs(case.dimensions.x-1.302)<.0001
assert len([s for s in bpy.data.scenes if s.name.startswith('01 Grand Piano')])==1
assert not any('arrive_frame' in o or 'catch_band' in o for o in sc.objects)
print('A0–C8: 88 independent keys, 52 white / 36 black, authentic groups, chassis width 1.302 m; decorative only.')
