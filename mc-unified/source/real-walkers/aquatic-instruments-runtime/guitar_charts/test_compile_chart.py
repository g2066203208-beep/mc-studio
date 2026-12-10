import copy
import json
import unittest
from pathlib import Path
from compile_chart import compile_chart

class GuitarChartTest(unittest.TestCase):
    def setUp(self):
        self.chart = json.loads(Path(__file__).with_name("tideglass.guitar.json").read_text())

    def test_actual_chords_and_rhythm(self):
        a = compile_chart(self.chart)["events"]
        self.assertEqual(len(a), 10)
        self.assertEqual(sorted(n["midi"] for n in a[0]["notes"]), [45,52,57,60,64])
        self.assertEqual(sorted(n["midi"] for n in a[5]["notes"]), [43,47,50,55,59,67])
        self.assertEqual(a[2]["time_ms"], 938)
        self.assertEqual(a[5]["time_ms"], 2500)

    def test_bad_string_fret_lane_and_same_tick(self):
        changes = [
            lambda c:c["bars"][0]["attacks"][0][3].append([1,2]),
            lambda c:c["bars"][0]["attacks"][0][3].append([7,0]),
            lambda c:c["bars"][0]["attacks"][0][3].append([6,-1]),
            lambda c:c["bars"][0]["attacks"][1].__setitem__(0,0),
            lambda c:c["bars"][0]["attacks"][0].__setitem__(2,6),
        ]
        for change in changes:
            with self.subTest(change=change), self.assertRaises(ValueError):
                altered=copy.deepcopy(self.chart)
                change(altered)
                compile_chart(altered)

    def test_bass_keeps_four_real_strings_not_five(self):
        self.chart.update(instrument="bass", tuning_midi_high_to_low=[43,38,33,28],
                          bars=[{"attacks":[[0,480,5,[[4,0],[2,2]]]]}])
        event=compile_chart(self.chart)["events"][0]
        self.assertEqual(event["cue_lane"], 5)
        self.assertEqual([n["midi"] for n in event["notes"]], [40,28])
