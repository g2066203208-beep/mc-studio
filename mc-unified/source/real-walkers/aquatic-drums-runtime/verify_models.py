"""Check generated asset provenance, distinct pad box positions and baked data."""
from pathlib import Path
import json
import math
import sys

assets=Path(sys.argv[1])
data=json.loads((assets/"kit.json").read_text())
keys={"kick","snare","high_tom","mid_tom","floor_tom","hi_hat","crash","ride"}
allparts=keys|{"pedals","hardware","stick"}
assert set(data["pieces"])==allparts
assert len(data["source_sha256"])==64
seen=set()
for key in sorted(allparts):
    part=data["pieces"][key]
    assert part["voxels"]>0 and part["elements"]>1
    assert tuple(part["center"]) not in seen
    seen.add(tuple(part["center"]))
    model=json.loads((assets/"models/item"/(key+".json")).read_text())
    atlas=assets/"textures/item"/(key+".png")
    assert atlas.read_bytes().startswith(bytes.fromhex("89504e47"))
    assert len(model["elements"])==part["elements"]
    for e in model["elements"]:
        assert all(0<=a<b<=16 for a,b in zip(e["from"],e["to"]))
        assert e["faces"]
        assert all(0<=p<=16 for f in e["faces"].values() for p in f["uv"])
    size=[b-a for a,b in zip(part["from"],part["to"])]
    assert size==part["size"] and math.isclose(part["scale"],max(size)/14,abs_tol=1e-8)
    if key=="stick":
        assert "firstperson_righthand" in model["display"]
    else:
        assert "display" not in model
print("DRUM_ASSETS_OK",len(keys),"unique pads, 2 support pieces, 1 held item")
