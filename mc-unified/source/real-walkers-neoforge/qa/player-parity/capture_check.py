#!/usr/bin/env python3
"""Report exact repeats and effective refresh rate in a selected moving interval."""
import argparse
import re
import subprocess
from pathlib import Path


def summarize(framemd5):
    frames = [
        row.rsplit(",", 1)[1].strip()
        for row in framemd5.splitlines()
        if re.match(r"^\s*\d+,", row)
    ]
    if len(frames) < 2:
        raise ValueError("needs at least two decoded video frames")
    adjacent_repeats = run = longest_run = 0
    for a, b in zip(frames, frames[1:]):
        if a == b:
            adjacent_repeats += 1
            run += 1
            longest_run = max(longest_run, run)
        else:
            run = 0
    return len(frames), adjacent_repeats, longest_run + 1


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("video", type=Path)
    ap.add_argument("--start", type=float, default=0.0)
    ap.add_argument("--duration", type=float)
    args = ap.parse_args()
    if args.start < 0 or (args.duration is not None and args.duration <= 0):
        ap.error("interval must have positive duration and a nonnegative start")
    command = ["ffmpeg", "-nostdin", "-v", "error", "-xerror", "-ss",
               str(args.start), "-i", str(args.video.resolve()), "-map", "0:v:0"]
    if args.duration is not None:
        command.extend(["-t", str(args.duration)])
    command.extend(["-fps_mode", "passthrough", "-f", "framemd5", "-"])
    total, repeats, hold = summarize(subprocess.check_output(command, text=True))
    print(f"{repeats}/{total} exact consecutive duplicates; longest hold {hold} frames")
    print("Duplicates are direct evidence of a held picture, not a diagnosis of game TPS.")


if __name__ == "__main__":
    main()
