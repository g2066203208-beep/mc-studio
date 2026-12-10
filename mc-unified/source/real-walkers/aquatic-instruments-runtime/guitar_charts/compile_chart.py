"""Validate a fretted-instrument chart and emit separate gameplay cue and tab data."""
import argparse
import json
from fractions import Fraction
from pathlib import Path
TUNINGS = {"guitar": (64, 59, 55, 50, 45, 40), "bass": (43, 38, 33, 28)}
def compile_chart(score):
    tuning = tuple(score["tuning_midi_high_to_low"])
    if tuning != TUNINGS.get(score["instrument"]):
        raise ValueError("Invalid tuning for standard guitar or four-string bass")
    bpm, ppq, meter, denominator = (score[k] for k in ("bpm","ppq","numerator","denominator"))
    if not all(type(v) is int and v > 0 for v in (bpm, ppq, meter, denominator)) or denominator & (denominator - 1):
        raise ValueError("Invalid tempo, resolution or meter")
    bar = Fraction(ppq * 4 * meter, denominator)
    if bar.denominator != 1:
        raise ValueError("Meter is not representable at this resolution")
    bar = int(bar)
    events = []
    for measure, section in enumerate(score["bars"]):
        previous = -1
        for start, length, lane, frets in section["attacks"]:
            if not all(type(v) is int for v in (start, length, lane)):
                raise ValueError("Use integers for time, duration and lane")
            if not 0 <= start < bar or not 0 < length <= bar-start or start <= previous:
                raise ValueError("One attack per tick; combine simultaneous notes into one chord")
            if not 1 <= lane <= 5 or not frets:
                raise ValueError("Invalid gameplay lane or empty attack")
            seen = set()
            notes = []
            for string, fret in frets:
                if type(string) is not int or type(fret) is not int or not 1 <= string <= len(tuning) or not 0 <= fret <= 24:
                    raise ValueError("Invalid string or fret (0 = open)")
                if string in seen:
                    raise ValueError("A string cannot play two pitches in one chord")
                seen.add(string)
                notes.append({"string": string, "fret": fret, "midi": tuning[string-1]+fret})
            previous = start
            tick = measure*bar+start
            events.append({"bar":measure+1,"cue_lane":lane,"tick":tick,
                           "time_ms":round(Fraction(tick*60000,bpm*ppq)),
                           "duration_ticks":length,"notes":sorted(notes,key=lambda n:n["string"])})
    # This compact sample uses one common duration per attack; nonuniform
    # independent voices and ornament playback aren't implemented by this tool.
    return {"instrument":score["instrument"],"bpm":bpm,"ppq":ppq,"events":events}
if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("score", type=Path)
    args = parser.parse_args()
    print(json.dumps(compile_chart(json.loads(args.score.read_text())),ensure_ascii=False,indent=2))
