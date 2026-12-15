import math
import unittest

from check_saved_road import getpacked
from preview_road_grade import grade_profile
from road_envelope_preview import preflight, swept_vehicle_cells


class RoadPreflightTests(unittest.TestCase):
    def test_palette_padding(self):
        self.assertEqual(getpacked([3 << 60, 11], 4, 15), 3)
        self.assertEqual(getpacked([3 << 60, 11], 4, 16), 11)

    def test_grade_budget(self):
        self.assertEqual(grade_profile([5,5,5])['maxEdit'], 0)
        self.assertIsNone(grade_profile([5,6,7]))
        p = grade_profile([0,1,2,3,4,3,2,1,0])
        self.assertEqual(p['maxEdit'], 3)
        r = p['halfBlockHeights']
        changed = [i for i in range(len(r)-1) if r[i] != r[i+1]]
        self.assertTrue(all(abs(a-b)<=1 for a,b in zip(r,r[1:])))
        self.assertTrue(all(b-a>=2 for a,b in zip(changed,changed[1:])))

    def test_shared_headroom_protection(self):
        p = [(0,z,10) for z in range(10)]
        obstacle = (2,7,5)

        def block(x,y,z):
            if y <= 5 or (x,y,z) == obstacle:
                return 'stone'
            return 'air'

        self.assertEqual(preflight(p,block,lambda *q:False,lambda b:b=='stone').cuts, {obstacle})
        hazard = preflight(p,block,lambda *q:q==obstacle,lambda b:b=='stone')
        self.assertEqual(hazard.rejected, {('headroom',*obstacle,'stone')})
        self.assertFalse(hazard.cuts)
        self.assertTrue(preflight(p,lambda *q:None,lambda *q:False,lambda b:False).rejected)

    def test_sweep_rotation_and_reverse(self):
        pose = (.5,.5,0)
        self.assertEqual(swept_vehicle_cells([pose],[(0,0,.25,.25)]), {(0,0)})
        end = (.5,4.5,0)
        self.assertEqual(swept_vehicle_cells([pose,end],[(0,0,.25,.25)]),
                         swept_vehicle_cells([end,pose],[(0,0,.25,.25)]))
        rig = [(0,0,1.3,1.7),(-.7,2.4,.5,.65),(.7,2.4,.5,.65)]
        self.assertIn((3,0),swept_vehicle_cells([pose,(.5,.5,math.pi/2)],rig))


if __name__ == '__main__':
    unittest.main()
