"""Check horn trace from consecutive baseline, wrong-valve and held-breath live runs.
This verifies client score/audio requests only. Inspect the captured audio separately.
"""
import argparse
from pathlib import Path
import re

EXPECTED=(53,57,60,59,57,55,53,57,60,53)
EVENT=re.compile(r"AQUA_HORN (open practice=(?:true|false)|start hornnote\.ff\.\d+|stop|judged=(?:HIT|FAULT) hits=\d+)")

def load_runs(log):
    runs=[]
    for token in EVENT.findall(log):
        if token.startswith("open "):
            if token.endswith("true"):
                runs.append([])
            else:
                runs.append(None)
        elif runs and runs[-1] is not None:
            runs[-1].append(token)
    return [r for r in runs if r is not None]

def check(run, kind):
    events=[]
    hit_total=0
    judgments=[]
    active=False
    last_token=None
    for token in run:
        if token.startswith("start "):
            if active: raise ValueError(f"{kind}: new note without previous stop")
            active=True
            events.append(int(token.rsplit(".",1)[1]))
        elif token=="stop":
            if not active: raise ValueError(f"{kind}: stop without active note")
            active=False
        else:
            judgment,count=token.split()
            verdict=judgment.split("=")[1]
            cue=len(judgments)
            if kind=="baseline" and (verdict!="HIT" or last_token!="stop"
                    or len(events)!=cue+1 or cue>=len(EXPECTED) or events[-1]!=EXPECTED[cue]):
                raise ValueError(f"{kind}: cue {cue+1} must hit immediately after stopping its matching voice")
            if kind=="wrong-valve" and cue==0 and (not events or events[0]==EXPECTED[0] or verdict!="FAULT"):
                raise ValueError(f"{kind}: first wrong pitch must sound before its fault")
            if kind=="held-breath" and (not active or len(events)!=1 or verdict!="FAULT"):
                raise ValueError(f"{kind}: single voice must still be held at every fault")
            hit_total+=verdict=="HIT"
            if int(count.split("=")[1])!=hit_total:
                raise ValueError(f"{kind}: incorrect cumulative count")
            judgments.append(verdict)
        last_token=token
    if active: raise ValueError(f"{kind}: final note did not stop")
    if len(judgments)!=len(EXPECTED):
        raise ValueError(f"{kind}: only {len(judgments)} of ten cues resolved")
    if kind=="baseline" and (tuple(events)!=EXPECTED or hit_total!=len(EXPECTED)):
        raise ValueError(f"{kind}: expected ten correct notes, got {hit_total}: {events}")
    if kind=="wrong-valve":
        if len(events)<1 or events[0]==EXPECTED[0] or judgments[0]!="FAULT":
            raise ValueError(f"{kind}: first wrong note was not proven and rejected")
    if kind=="held-breath" and (hit_total or len(events)!=1):
        raise ValueError(f"{kind}: must hear just one held tone with no score hits")
    return f"{kind}: {hit_total}/10, audible requests={len(events)}, final stop verified"

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("log",type=Path)
    args=parser.parse_args()
    runs=load_runs(args.log.read_text(encoding="utf-8",errors="replace"))
    if len(runs)!=3: parser.error(f"need exactly 3 practice sessions in sequence, got {len(runs)}")
    try:
        for run,kind in zip(runs,("baseline","wrong-valve","held-breath")):
            print(check(run,kind))
    except ValueError as e:
        parser.error(str(e))

if __name__=="__main__":
    main()
