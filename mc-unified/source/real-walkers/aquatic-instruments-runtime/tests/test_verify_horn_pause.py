import unittest
from verify_horn_pause import verify

GOOD = ["open practice=true", "start hornnote.ff.53", "suspend", "stop", "resume held=true",
        "judged=FAULT hits=0", "release-after-resume", "start hornnote.ff.57", "stop", "close"]

def log(tokens):
    return "\n".join("[Render thread/INFO] AQUA_HORN " + t for t in tokens)

class PauseTraceTest(unittest.TestCase):
    def test_fault_before_or_after_release(self):
        self.assertIn("was a miss", verify(log(GOOD)))
        self.assertIn("was a miss", verify(log(GOOD[:5]+GOOD[5:7][::-1]+GOOD[7:])))

    def test_rejects_silent_or_phantom_scoring(self):
        for bad in (GOOD[:1]+GOOD[2:], GOOD[:5]+["judged=HIT hits=1"]+GOOD[6:]):
            with self.assertRaises(ValueError): verify(log(bad))

    def test_rejects_voice_restart_while_held(self):
        with self.assertRaises(ValueError): verify(log(GOOD[:6]+GOOD[7:9]+GOOD[6:7]+GOOD[9:]))

    def test_requires_clean_close_and_renewed_input(self):
        for bad in (GOOD[:-1], GOOD[:7]+["close"]):
            with self.assertRaises(ValueError): verify(log(bad))
