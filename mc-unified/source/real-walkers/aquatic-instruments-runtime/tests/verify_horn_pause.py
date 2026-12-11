"""Check a dedicated real pause/resume trace. The pre-pause note must be the first cue."""
import argparse
from pathlib import Path
import re

EVENT = re.compile(r"AQUA_HORN (open practice=(?:true|false)|start hornnote\.ff\.\d+|stop|suspend|resume held=(?:true|false)|release-after-resume|judged=(?:HIT|FAULT) hits=\d+|close)(?=\s|$)")
FIRST = "start hornnote.ff.53"

def verify(text):
    tokens = EVENT.findall(text)
    opens = [i for i, token in enumerate(tokens) if token.startswith("open ")]
    if len(opens) != 1 or tokens[:1] != ["open practice=true"]:
        raise ValueError("capture exactly one practice session")
    if tokens[:5] != ["open practice=true", FIRST, "suspend", "stop", "resume held=true"]:
        raise ValueError("need a sounding first cue, one pause stopping it, then resume still held")
    if tokens.count("close") != 1 or tokens[-1] != "close":
        raise ValueError("capture a clean closing event")
    released = fault = resumed_voice = second_stopped = False
    for token in tokens[5:-1]:
        if token.startswith("judged=") and not fault:
            if token != "judged=FAULT hits=0":
                raise ValueError("interrupted first cue falsely scored")
            fault = True
        elif token == "release-after-resume" and not released:
            released = True
        elif token.startswith("start ") and released and fault and not resumed_voice:
            resumed_voice = True
        elif token == "stop" and resumed_voice and not second_stopped:
            second_stopped = True
        else:
            raise ValueError(f"unexpected or repeated event in the controlled pause test: {token}")
    if not (released and fault and resumed_voice and second_stopped):
        raise ValueError("must release held input, see the fault and record a fresh press/stop")
    return "Paused first cue stopped; no restart while held; interrupted cue was a miss; fresh press after release sounded."

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("log", type=Path)
    args = p.parse_args()
    try:
        print(verify(args.log.read_text(encoding="utf-8", errors="replace")))
    except (ValueError, OSError) as exc:
        p.error(str(exc))
