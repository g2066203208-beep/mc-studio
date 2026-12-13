"""Only promote a physically audited five-wide path to an attempted native benchmark."""
import json,sys
from pathlib import Path
e=Path(sys.argv[1])
x=json.loads((e/'intercity-repaired-saved-surface.json').read_text())
minimum='--native-minimum' in sys.argv
assert x['pure_pavement_connected_for_walking'] and (x['three_wide_margin_path_exists'] if minimum else x['five_wide_margin_path_exists']), 'still has unresolved flank clearance'
g=json.loads((e/'intercity-native-path-candidates.json').read_text())
route=g['minimum' if minimum else 'margin']
assert 4700<=route[-1][0]<=6100
assert route[0][2]==12465 and 12598<=route[-1][2]<=12602
assert all(abs(x-a)+abs(z-b)==1 and abs(y-c)<=1 for (_,x,z,y),(_,a,b,c) in zip(route,route[1:]))
f=e/'intercity-travel-approved.json'
with f.open('x') as o:json.dump(dict(pavement_continuity_verified=True,route=route,
    tested_native_width=3 if minimum else 5,
    note='saved pavement measured at the selected width; native gameplay still pending'),o,separators=(',',':'))
print('native route candidates ready',route[0],route[-1],len(route))
