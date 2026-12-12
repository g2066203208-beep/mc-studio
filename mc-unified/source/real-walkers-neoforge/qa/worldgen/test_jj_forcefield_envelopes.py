import unittest

from jj_forcefield_envelopes import PALETTE, compile_envelopes


def site(name,*cells):
    return {"name": name,"district": cells}


class TerritoryEnvelopeTest(unittest.TestCase):
    def test_concave_l_never_closed_by_a_square(self):
        closed = list(compile_envelopes([site("pink",(0,0),(1,0),(0,1))]))
        self.assertEqual(8,len(closed))
        self.assertIn((16,16,16,32,PALETTE["pink"],PALETTE["pink"]),closed)
        self.assertIn((16,16,32,16,PALETTE["pink"],PALETTE["pink"]),closed)
        self.assertFalse(any(e[:4] == (32,16,32,32) for e in closed))

    def test_neutral_inside_pocket_is_not_drawn(self):
        ring = [(x,z) for x in range(-1,2) for z in range(-1,2) if (x,z)!=(0,0)]
        edges=list(compile_envelopes([site("green",*ring)]))
        self.assertEqual(12,len(edges))
        self.assertNotIn((0,0,16,0,PALETTE["green"],PALETTE["green"]),edges)

    def test_shared_edge_changes_color_by_viewing_side(self):
        p,b,k=(PALETTE[key] for key in ("pink","blue","black"))
        edges=list(compile_envelopes([site("pink",(0,0)),site("blue",(1,0)),site("black",(0,1))]))
        self.assertEqual(10,len(edges))
        self.assertEqual([(16,0,16,16,p,b)],[e for e in edges if e[:4]==(16,0,16,16)])
        self.assertEqual([(0,16,16,16,p,k)],[e for e in edges if e[:4]==(0,16,16,16)])

    def test_color_names_not_assigned_by_location_or_order(self):
        self.assertEqual(16,len(PALETTE))
        edges=list(compile_envelopes(site(k,(i*3,-2)) for i,k in enumerate(PALETTE)))
        self.assertEqual(64,len(edges))
        self.assertEqual(set(PALETTE.values()), {e[4] for e in edges})
        with self.assertRaises(ValueError):
            list(compile_envelopes([site("candidate",(0,0))]))
        with self.assertRaises(ValueError):
            list(compile_envelopes([site("red",(0,0)),site("blue",(0,0))]))

    def test_distant_components_get_separate_real_perimeters(self):
        edges=list(compile_envelopes([site("cyan",(-10000,-9),(12000,9))]))
        self.assertEqual(8,len(edges))
        self.assertTrue(all(max(abs(x-a),abs(z-b))==16 for x,z,a,b,_,_ in edges))


if __name__=="__main__":
    unittest.main()
