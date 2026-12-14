import json
from pathlib import Path
import tempfile
import unittest

from PIL import Image

from intake import inputs, sha, stage, PUPILLESS_2861


def fixture(root, skin_id="fixture", alpha_change=False):
    (root/"skin").mkdir()
    patches_dir = root/"patch"/skin_id
    patches_dir.mkdir(parents=True)
    src = Image.new("RGBA", (64, 64), (233, 224, 219, 255))
    src.putpixel((40, 8), (0, 0, 0, 0))
    src.save(root/"skin"/f"{skin_id}.png")
    open_frame = src.resize((256, 256), Image.Resampling.NEAREST)
    closed = open_frame.copy()
    patches = []
    for i, (x, y, w, h) in enumerate(PUPILLESS_2861):
        a = Image.new("RGBA", (w*4*15, h*4*16))
        a.paste((233, 224, 219, 255), (0,0,w*4,h*4))
        shade = (191, 151, 144, 128 if alpha_change else 255)
        a.paste(shade, (w*4,0,w*8,h*4))
        a.save(patches_dir/f"{i}.png")
        closed.paste(shade, (x*4,y*4,(x+w)*4,(y+h)*4))
        patches.append(dict(rect=[x,y,w,h],digest=sha(a.tobytes())))
    return dict(id=skin_id, model="wide", digest=sha(src.tobytes()),
                review="reviewed:pupilless:2861" if skin_id=="2861" else "reviewed:fixture",
                pupilless=skin_id=="2861", patches=patches,
                frames=[dict(cell=0, ticks=73, pose="neutral",digest=sha(open_frame.tobytes())),
                        dict(cell=1, ticks=2, pose="closed",digest=sha(closed.tobytes()))])


class IntakeTest(unittest.TestCase):
    def test_success_and_staging_only(self):
        with tempfile.TemporaryDirectory() as d:
            root = Path(d)
            row = fixture(root, "2861")
            allow = root/"allow.json"
            allow.write_text(json.dumps({"version":1,"skins":[row]}))
            out = root/"output"
            stage(root, allow, out)
            self.assertFalse((out/"data/godone-qualified-npc-skins.tsv").exists())
            self.assertIn("awaiting-live", (out/"data/godone-qualified-npc-skins.staging.tsv").read_text())
            textures = out/"assets/realwalkers/textures/entity/npc_pool"
            self.assertTrue((textures/f"{row['digest']}.png").is_file())
            self.assertTrue((textures/row["digest"]/"1.png").is_file())
            self.assertEqual(json.loads((out/"assets/realwalkers/npc_pool"/f"{row['digest']}.json").read_text())["frames"], [73,2])
            _,_,base,out_frames,_ = inputs(row,root)
            self.assertEqual(base.getpixel((40,8)), (0,0,0,0))
            for y in range(256):
                for x in range(256):
                    if not any(a*4 <= x < (a+w)*4 and b*4 <= y < (b+h)*4
                               for a,b,w,h in PUPILLESS_2861):
                        self.assertEqual(out_frames[1].getpixel((x,y)),base.getpixel((x//4,y//4)))

    def test_pupilless_review_and_gaze_refusal(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            row=fixture(root,"2861")
            row["frames"][1]["pose"]="left"
            with self.assertRaisesRegex(ValueError, "cannot receive gaze"):
                inputs(row,root)
            row["review"]="reviewed:other"
            with self.assertRaisesRegex(ValueError, "exact, explicit"):
                inputs(row,root)

    def test_alpha_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            row=fixture(root,alpha_change=True)
            with self.assertRaisesRegex(ValueError, "alters original skin alpha"):
                inputs(row,root)

    def test_digest_overlap_and_unreviewed_frame_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            row=fixture(root)
            old=row["frames"][1]["digest"]
            row["frames"][1]["digest"]="0"*64
            with self.assertRaisesRegex(ValueError, "digest mismatch"):
                inputs(row,root)
            row["frames"][1]["digest"]=old
            row["patches"][1]["rect"]=row["patches"][0]["rect"]
            with self.assertRaisesRegex(ValueError, "Overlapping"):
                inputs(row,root)


if __name__=="__main__":
    unittest.main()
