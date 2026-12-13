"""Report only matching real completed benchmark runs, not estimated mod speeds."""
import json,math,re,sys
from pathlib import Path
e=Path(sys.argv[1])
route=json.loads((e/'intercity-travel-approved.json').read_text())['route']
def read(kind):
 text=(e/f'intercity-timing-{kind}-result.txt').read_text()
 assert text.startswith(f'VERIFIED mode={kind} '), text
 f=dict(re.findall(r'([A-Za-z]+)=([^\s]+)',text))
 assert abs(float(f['chainage'])-route[-1][0])<=2.0, text
 assert int(f['wagonEntity'])>=0 if kind=='wagon' else int(f['wagonEntity'])==-1
 return {k:float(f[k]) for k in ('seconds','ticks','physicalDistance','chainage')}
walk,wagon=read('walk'),read('wagon')
assert math.isclose(walk['chainage'],wagon['chainage'],abs_tol=2)
result=dict(walk=walk,wagon=wagon,wall_clock_seconds_saved=round(walk['seconds']-wagon['seconds'],2),
 speed_ratio_on_same_route=round(walk['seconds']/wagon['seconds'],3),
 tick_ratio=round(walk['ticks']/wagon['ticks'],3))
(e/'intercity-verified-walk-vs-wagon.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result,indent=2))
