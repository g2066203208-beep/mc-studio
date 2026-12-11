#!/usr/bin/env python3
"""Audit the official Iowa single-note stereo horn archive, without shipping recordings."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import re
import subprocess
import zipfile

import numpy as np

NOTE_NAME = re.compile(r"Horn\.ff\.([A-G])(b?)([1-5])\.stereo\.aif")
CHROMATIC = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}
RATE = 24000
FFT_SIZE = 131072

def audit_note(task):
    archive, entry, midi = task
    with zipfile.ZipFile(archive) as z:
        raw = z.read(entry)
    if not raw.startswith(b"FORM"):
        raise ValueError(f"not an AIFF take: {entry}")
    wav = subprocess.run(
        ["ffmpeg", "-nostdin", "-v", "error", "-i", "pipe:0", "-ac", "1",
         "-ar", str(RATE), "-f", "f32le", "-"],
        input=raw, capture_output=True, check=True, timeout=30,
    ).stdout
    samples = np.frombuffer(wav, "<f4")
    expected = 440.0 * 2 ** ((midi - 69) / 12)
    cents = []
    for start in (0.34, 0.65, 0.96, 1.27):
        w = samples[round(start * RATE):round((start + 0.30) * RATE)]
        if len(w) < int(0.29 * RATE) or np.sqrt(np.mean(w**2)) < 0.001:
            continue
        spectrum = np.abs(np.fft.rfft((w - w.mean()) * np.hanning(len(w)), FFT_SIZE))
        left = int(expected * 0.92 * FFT_SIZE / RATE)
        right = int(expected * 1.08 * FFT_SIZE / RATE)
        idx = left + int(np.argmax(spectrum[left:right + 1]))
        l, center, r = np.log(spectrum[idx - 1:idx + 2] + 1e-12)
        denominator = l - 2 * center + r
        shift = 0.5 * (l - r) / denominator if abs(denominator) > 1e-12 else 0
        hz = (idx + shift) * RATE / FFT_SIZE
        cents.append(float(1200 * np.log2(hz / expected)))
    if len(cents) < 3 or abs(float(np.median(cents))) >= 48:
        raise ValueError(f"unverified pitch for {entry}: {cents}")
    return {"midi": midi, "file": entry, "sha256": hashlib.sha256(raw).hexdigest(),
            "duration_s": round(len(samples) / RATE, 3),
            "median_cents": round(float(np.median(cents)), 2)}

def audit(archive):
    matches = []
    with zipfile.ZipFile(archive) as z:
        for info in z.infolist():
            m = NOTE_NAME.fullmatch(info.filename)
            if m:
                if not 10000 < info.file_size < 3_500_000:
                    raise ValueError(f"unexpected entry size: {info.filename}")
                key, flat, octave = m.groups()
                midi = (int(octave) + 1) * 12 + CHROMATIC[key] - bool(flat)
                matches.append((archive, info.filename, midi))
    if sorted(row[2] for row in matches) != list(range(34, 78)):
        raise ValueError("expected 44 individual stereo takes, Bb1–F5, with no duplicates")
    with ThreadPoolExecutor(max_workers=4) as pool:
        result = sorted(pool.map(audit_note, matches), key=lambda row: row["midi"])
    if len({row["sha256"] for row in result}) != len(result):
        raise ValueError("different notes share source bytes")
    return result

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source_dir", type=Path, help="local directory holding the official archive as horn-ff.zip")
    args = parser.parse_args()
    rows = audit(args.source_dir / "horn-ff.zip")
    path = args.source_dir / "verified.json"
    with path.open("x", encoding="utf-8") as out:
        json.dump(rows, out, indent=2)
        out.write("\n")
    print(f"Verified {len(rows)} different takes; maximum absolute median pitch error: "
          f"{max(abs(row['median_cents']) for row in rows):.2f} cents.")

if __name__ == "__main__":
    main()
