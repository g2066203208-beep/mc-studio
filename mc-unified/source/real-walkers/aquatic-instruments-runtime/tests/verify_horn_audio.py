"""Inspect the actual OpenAL/FFmpeg game recording, not the horn event log."""
import argparse
import csv
import math
from pathlib import Path
import subprocess
import numpy as np

NOTES=(53,57,60,59,57,55,53,57,60,53)
PLAN=tuple(map(str,NOTES[:5]))+("rest",)+tuple(map(str,NOTES[5:]))+("rest",)
RATE=8000

def peak_hz(samples, expected):
    signal=samples-np.mean(samples)
    data=np.abs(np.fft.rfft(signal*np.hanning(len(signal)), RATE*4))
    # Search measured fundamental in the instrument's low register so another
    # nearby scored pitch does not pass merely through harmonics.
    bins=np.arange(math.floor(135*4),math.ceil(285*4)+1)
    b=int(bins[np.argmax(data[bins])])
    if b in (bins[0],bins[-1]) or abs(b/4-expected)>expected*.08:
        raise ValueError(f"no clear fundamental near {expected:.2f} Hz; peak {b/4:.2f} Hz")
    return b/4

def run(wave, cues):
    decoded=subprocess.run(["ffmpeg","-nostdin","-loglevel","error","-i",str(wave),
        "-ac","1","-ar",str(RATE),"-f","f32le","pipe:1"],capture_output=True,check=True)
    samples=np.frombuffer(decoded.stdout,"<f4")
    with cues.open(newline="",encoding="utf-8") as file:
        rows=list(csv.DictReader(file))
    if tuple(row["cue"] for row in rows)!=PLAN:
        raise ValueError("timestamps must declare the ten expected notes and two rests in score order")
    levels=[]; quiet=[]; before=0
    for i,row in enumerate(rows,1):
        start,end=(float(row[key]) for key in ("from_s","to_s"))
        if not 0<=before<=start<end<=len(samples)/RATE or end-start<.2:
            raise ValueError(f"invalid or overlapping capture window at cue {i}")
        before=end
        s=samples[round(start*RATE):round(end*RATE)]
        if not np.isfinite(s).all(): raise ValueError(f"bad PCM in cue {i}")
        rms=float(np.sqrt(np.mean(s.astype("f8")**2)))
        if row["cue"]=="rest":
            quiet.append(rms);continue
        expected=440*2**((int(row["cue"])-69)/12)
        got=peak_hz(s,expected)
        cents=1200*math.log2(got/expected)
        if rms<.0008 or abs(cents)>45:
            raise ValueError(f"cue {i}: pitch {cents:+.1f} cents, loudness {rms:.6f}; check raw audio")
        levels.append(rms)
        print(f"cue {i}: {got:.2f} Hz, {cents:+.1f} cents, RMS {rms:.5f}")
    for rms in quiet:
        if rms>min(levels)*.15:
            raise ValueError(f"rest was not silent relative to notes: RMS {rms:.6f}")
    print("10 captured note cores match pitch; two captured rests at least 16.5 dB below the quietest note.")

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("wav",type=Path)
    p.add_argument("windows_csv",type=Path,help="cue,from_s,to_s; interior windows in the original recording")
    a=p.parse_args()
    try: run(a.wav,a.windows_csv)
    except (ValueError,subprocess.CalledProcessError) as error: p.error(str(error))
