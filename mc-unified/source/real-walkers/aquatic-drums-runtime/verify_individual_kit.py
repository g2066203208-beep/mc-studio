"""Offline acceptance: exact separate assets, attached pad coordinates, reach and dimensions."""
import hashlib,json,math,sys
from pathlib import Path
here=Path(__file__).resolve().parent
root=here.parents[3]
assets=here/"resources/assets/aquaticdrums"
manifest=json.loads((assets/"kit_rebuilt.json").read_text())
pieces=manifest["pieces"]
assert len(pieces)==22
source=root/"deliverables/aquatic-drum-kit-rebuild"/manifest["source"]
assert hashlib.sha256(source.read_bytes()).hexdigest()==manifest["source_sha256"]
pads={k:v for k,v in pieces.items() if "hit" in v}
assert set(pads)=={"kick","snare","high_tom","mid_tom","floor_tom","hi_hat","crash","ride"}
pixel=manifest["pixel_m"]; assert pixel==1/64
for key,g in pieces.items():
    model=json.loads((assets/f'models/item/{g["model"]}.json').read_text())
    assert len(model["elements"])==g["elements"]>0
    assert all(math.isclose((b-a)*pixel,c*14/16) for a,b,c in
               zip(g["from"],g["to"],[g["scale"]*n/max(g["size"]) for n in g["size"]]))
    for box in model["elements"]:
        assert all(0<=a<b<=16 for a,b in zip(box["from"],box["to"]))
    if key in pads:
        assert all(lo-.01<=v<=hi+.01 for lo,v,hi in zip(g["from"],g["hit"],g["to"]))
        assert math.dist(tuple(x*pixel for x in g["hit"]),(0,1.62,0))<3.5
# Batter side toward the seated player's kick pedal; not the shell top.
assert pads["kick"]["hit"][2]<pads["kick"]["center"][2]
assert pads["kick"]["hit"][1]==pads["kick"]["center"][1]
assert math.isclose(pads["kick"]["diameter"]*pixel,0.53,abs_tol=.03)
print("REBUILT_RUNTIME_OK",len(pieces),"source assets;",len(pads),"pads; max reach:",
      round(max(math.dist(tuple(x*pixel for x in g["hit"]),(0,1.62,0)) for g in pads.values()),3))
