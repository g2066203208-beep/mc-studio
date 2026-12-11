# Real client pause regression

With the source client launched using `-PhornTrace`, keep a separate log for a single trial. Start guided practice, play F3 (concert MIDI 53) on its cue, and open the pause screen while still holding the breath button. Resume without releasing the button. Do not play through the rest of the phrase: let the interrupted first cue become a miss. Release the old breath, then play and release one fresh note, close the instrument and stop the capture. If the tester releases before the first cue resolves, wait for that miss before the fresh press.

Run `python3 tests/verify_horn_pause.py <log>`. For live acceptance, also review original audio for silence during the pause, with no regenerated or replaced audio. The verifier checks actual client event order but is not proof of audible output. The existing three-trial grader is unchanged; use distinct input logs.
