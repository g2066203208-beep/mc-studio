"""Bake short/long guitar & bass notes from existing CC0 instrument anchors."""
import json
import re
import subprocess
import sys
from pathlib import Path

from compile_chart import compile_chart

def pitch(stem):
    m=re.search(r"_([a-g])(s?)([0-7])(?:_|$)",stem)
    if m:
        return 12*(int(m[3])+1)+dict(c=0,d=2,e=4,f=5,g=7,a=9,b=11)[m[1]]+bool(m[2])

def main(source, staged):
    guitar=compile_chart(json.loads(Path(__file__).with_name("tideglass.guitar.json").read_text()))
    melody={(n["midi"],int(e["duration_ticks"]==240)) for e in guitar["events"] for n in e["notes"]}
    # These are measured fundamental roots from the local FreePats bass bank.
    bass_source={38:"007_d",40:"008_e",41:"011_f",42:"010_fs",43:"013_g",44:"012_gs",46:"001_as",47:"003_b",48:"005_c"}
    bass=[(33,0),(40,1),(36,1),(43,0),(40,0),(31,0),(35,1),(38,1),(43,0),(38,0)]
    setup=[(0,"electric",melody),(1,"guitar",melody),(2,"bass",set(bass))]
    pool=source/"assets/aquaticorchestra/sounds/notes"
    out=staged/"assets/aquaticorchestra"
    cfg=out/"sounds.json"
    existing=json.loads(cfg.read_text())
    for kind,bank,required in setup:
        roots={p:f for f in sorted((pool/bank).glob("*.ogg")) if (p:=pitch(f.stem)) is not None}
        if bank=="bass":roots={p:pool/bank/(f+".ogg") for p,f in bass_source.items()}
        dest=out/"sounds"/"guitarnote"/str(kind)
        dest.mkdir(parents=True,exist_ok=True)
        for midi,short in sorted(required):
            root=min(roots,key=lambda p:abs(midi-p))
            ratio=2**((midi-root)/12)
            duration=.3125 if short else .625
            config=f"aresample=44100,asetrate={round(44100*ratio)},aresample=44100,apad,atrim=duration={duration},afade=t=in:st=0:d=0.004,afade=t=out:st={duration-.082}:d=0.082,volume=0.83"
            key=f"{midi}_{short}"
            asset=dest/(key+".ogg")
            subprocess.run(["ffmpeg","-nostdin","-v","error","-y","-i",str(roots[root]),"-ac","1","-af",config,
                            "-c:a","libvorbis","-q:a","4",str(asset)],check=True)
            assert asset.stat().st_size>2800
            existing[f"guitarnote.{kind}.{midi}.{short}"]={"sounds":[{"name":f"aquaticorchestra:guitarnote/{kind}/{key}","stream":False,"attenuation_distance":16}]}
    cfg.write_text(json.dumps(existing,indent=2)+"\n")
if __name__=="__main__":
    main(*map(Path,sys.argv[1:3]))
