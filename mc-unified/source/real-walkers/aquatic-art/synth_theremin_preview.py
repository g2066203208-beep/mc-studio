#!/usr/bin/env python3
"""Prerelease original theremin oscillator demo; no external samples."""
from array import array
import math
import sys
import wave

RATE = 44100
PASSAGES = ((60, .65), (67, .50), (64, .65), (72, .70), (69, .70), (60, .85))

def render():
    total = sum(int(d * RATE) for _, d in PASSAGES)
    phase, pitch, elapsed = 0.0, float(PASSAGES[0][0]), 0
    samples = array("h")
    # A damped hand gesture controls pitch. The oscillator does not reset its phase.
    step = 1 - math.exp(-1 / (.072 * RATE))
    for note, duration in PASSAGES:
        for _ in range(int(duration * RATE)):
            pitch += (note - pitch) * step
            vibrato = .095 * math.sin(math.tau * 5.1 * elapsed / RATE)
            hz = 440.0 * 2.0 ** ((pitch + vibrato - 69) / 12)
            phase = (phase + math.tau * hz / RATE) % math.tau
            fade = max(0, min(1, elapsed/(.11*RATE), (total-elapsed-1)/(.30*RATE)))
            level = .46 * fade * (.94 + .06*math.sin(math.tau*1.6*elapsed/RATE))
            signal = math.sin(phase) + .13*math.sin(2*phase) + .059*math.sin(3*phase)
            samples.append(round(32767 * level * signal))
            elapsed += 1
    if sys.byteorder != "little":
        samples.byteswap()
    return samples

if __name__ == "__main__":
    with wave.open(sys.argv[1], "wb") as out:
        out.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
        out.writeframes(render().tobytes())
