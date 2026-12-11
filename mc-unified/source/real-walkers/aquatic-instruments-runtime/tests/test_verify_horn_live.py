"""Synthetic trace regression tests; never a substitute for original game audio."""
import unittest
from verify_horn_live import EXPECTED, check

def start(midi):
    return f"start hornnote.ff.{midi}"

def hit(score):
    return f"judged=HIT hits={score}"

FAULT = "judged=FAULT hits=0"

class HornTraceTest(unittest.TestCase):
    def test_baseline_entire_score(self):
        trace = [t for i, pitch in enumerate(EXPECTED,1) for t in (start(pitch),"stop",hit(i))]
        self.assertIn("10/10", check(trace,"baseline"))

    def test_baseline_rejects_hits_before_audio(self):
        trace = [hit(i) for i in range(1,11)]
        trace += [t for pitch in EXPECTED for t in (start(pitch),"stop")]
        with self.assertRaisesRegex(ValueError,"matching voice"):
            check(trace,"baseline")

    def test_wrong_valve_audible_before_fault(self):
        self.assertIn("0/10",check([start(52),"stop"]+[FAULT]*10,"wrong-valve"))
        with self.assertRaisesRegex(ValueError,"before its fault"):
            check([FAULT,start(52),"stop"]+[FAULT]*9,"wrong-valve")

    def test_held_full_score_and_release(self):
        self.assertIn("0/10",check([start(53)]+[FAULT]*10+["stop"],"held-breath"))
        with self.assertRaisesRegex(ValueError,"still be held"):
            check([start(53),FAULT,"stop"]+[FAULT]*9,"held-breath")
        with self.assertRaisesRegex(ValueError,"final note did not stop"):
            check([start(53)]+[FAULT]*10,"held-breath")

if __name__ == "__main__":
    unittest.main()
