"""Flag visible Minecraft 'Loading terrain' text in the recorded sampling interval.
A positive known-bad control is required before a negative result is accepted.
No OCR hit is not proof of no loading (could be shorter than the capture cadence).
"""
import argparse, concurrent.futures, os, pathlib, re, subprocess, tempfile
P=argparse.ArgumentParser()
P.add_argument("video")
P.add_argument("--start", type=float, default=0)
P.add_argument("--seconds", type=float, default=9)
P.add_argument("--expected", choices=("visible","absent"))
a=P.parse_args()
os.environ["OMP_THREAD_LIMIT"]="1"
with tempfile.TemporaryDirectory() as tmp:
 p=pathlib.Path(tmp)
 cmd=["ffmpeg","-v","error","-ss",str(a.start),"-t",str(a.seconds),"-i",a.video,
      "-vf","fps=18,crop=iw*0.48:ih*0.46:iw*0.26:ih*0.17,scale=1100:-1,format=gray,negate",str(p/"%04d.png")]
 subprocess.run(cmd,check=True)
 frames=sorted(p.glob("*.png"))
 if not frames: raise SystemExit("zero video frames; invalid evidence")
 def scan(f):
  result=subprocess.run(["tesseract",str(f),"stdout","--psm","11"],check=True,capture_output=True,text=True)
  t=re.sub(r"\s+"," ",result.stdout.lower())
  return ((int(f.stem)-1)/18+a.start, t) if re.search(r"load[il1]ng.{0,7}terra[il1]n",t) else None
 with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
  matches=[x for x in pool.map(scan,frames) if x]
 print(f"{len(frames)} sampled frames; {len(matches)} loading-screen matches:", matches[:12])
 if a.expected and bool(matches)!=(a.expected=="visible"): raise SystemExit(1)
