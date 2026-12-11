import importlib.util, io, json, pathlib, unittest, zipfile
p=pathlib.Path(__file__).with_name("yuushya_resource_inventory.py")
spec=importlib.util.spec_from_file_location("inventory",p);m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
class TestInventory(unittest.TestCase):
    def test_bounds_outside_cell(self):
        b=m.bounds([[-4,0,1],[20,8,17]])
        self.assertEqual(b["size_model_units"],[24,8,16])
        self.assertEqual(b["min"],[-.25,0,.0625])
    def test_parent_unknown_and_names(self):
        data=io.BytesIO()
        with zipfile.ZipFile(data,"w") as z:
            def w(p,x):z.writestr(p,json.dumps(x))
            w("assets/yuushya/lang/zh_cn.json",{"block.yuushya.beam":"梁"})
            w("assets/yuushya/models/block/base.json",{"elements":[{"from":[-4,0,0],"to":[20,4,4]}]})
            w("assets/yuushya/models/block/beam.json",{"parent":"yuushya:block/base"})
            w("assets/yuushya/blockstates/beam.json",{"variants":{"":{"model":"yuushya:block/beam"},"bad=true":{"model":"minecraft:block/missing"}}})
            w("assets/yuushya/models/item/beam.json",{"parent":"yuushya:block/beam"})
        with zipfile.ZipFile(data) as z:blocks,items=m.scan(z)
        self.assertEqual(blocks[0]["names"]["zh_cn"],"梁")
        self.assertEqual(blocks[0]["observed_resource_envelope"]["size_model_units"],[24,4,4])
        self.assertEqual(blocks[0]["unresolved_model_options"],1)
        self.assertIsNone(blocks[0]["collision"])
        self.assertEqual(items[0]["model"]["status"],"resource_geometry_estimate")
if __name__=="__main__":unittest.main()
