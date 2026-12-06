#!/usr/bin/env python3
from pathlib import Path
import json
import re
import sys

project = Path(__file__).resolve().parents[1]
log = Path(sys.argv[1]).read_text(errors="replace")
expected = {m["id"]: m["version"] for m in json.loads((project / "mod-manifest.json").read_text())["runtime_mods"]}
actual = {}
active = False
for line in log.splitlines():
    if 'Mod List:' in line:
        active = True
        continue
    if not active:
        continue
    m = re.match(r'^\s+.+?\s+(\S+)\s+\(([a-z0-9_]+)\)\s*$', line)
    if m:
        actual[m.group(2)] = m.group(1)
    elif line.startswith('['):
        break
if 'NeoForge mod loading, version 21.1.268, for MC 1.21.1' not in log:
    raise SystemExit('NeoForge 21.1.268 / MC 1.21.1 launch marker missing')
missing = {k: v for k, v in expected.items() if k not in actual}
changed = {k: [expected[k],v] for k,v in actual.items() if k in expected and expected[k] != v}
extra = sorted(actual.keys()-expected.keys())
if missing or changed or extra:
    raise SystemExit(json.dumps({'missing':missing,'changed':changed,'unexpected':extra}, ensure_ascii=False))
entered_world = bool(re.search(r'logged in with entity|joined the game',log))
if 'Saving and pausing game' in log:
    entered_world = True
print(json.dumps({'verified_mod_ids':len(actual),'entered_world':entered_world,
                  'scope':'World not required by launch check; true only if independently observed'},ensure_ascii=False))
