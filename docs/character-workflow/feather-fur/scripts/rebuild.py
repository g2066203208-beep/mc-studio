"""Reproduce the independent feather studio exercise. No input character is modified."""
import argparse, os, pathlib, subprocess
p=argparse.ArgumentParser()
p.add_argument('--blender',default='blender')
p.add_argument('--out',required=True,type=pathlib.Path)
p.add_argument('--through',type=int,choices=range(1,9),default=8)
a=p.parse_args()
out=a.out.resolve()
out.mkdir(parents=True,exist_ok=True)
(out/'localref').mkdir(exist_ok=True)
names=['01_Surface_Scatter','02_Controlled_Variation','03_Sampled_Normals','04_Procedural_Motion','05_Instance_Color','06_Gradient_Noise_Rim','07_Final_Editable','08_NoSelfShadow']
env=dict(os.environ,FEATHER_FUR_OUTPUT=str(out))
prev=None
for i,name in enumerate(names[:a.through],1):
    dst=out/f'Feather_Fur_Lesson_{name}.blend'
    if dst.exists(): raise SystemExit(f'Refusing to overwrite: {dst}')
    cmd=[a.blender,'-b']+([str(prev)] if prev else [])+['--python-exit-code','1','-t','8','-P',str(pathlib.Path(__file__).resolve().parent/f'stage{i:02}.py')]
    subprocess.run(cmd,env=env,check=True)
    if not dst.is_file(): raise RuntimeError(f'No project saved: {dst}')
    prev=dst
