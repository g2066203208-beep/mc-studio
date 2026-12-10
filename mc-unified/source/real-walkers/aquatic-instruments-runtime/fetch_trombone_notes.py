#!/usr/bin/env python3
"""Fetch the 19 Iowa tenor-trombone originals into a private staging directory."""
from pathlib import Path
from html.parser import HTMLParser
from urllib.parse import urljoin,quote
from concurrent.futures import ThreadPoolExecutor
import re, subprocess, json, sys, hashlib
if len(sys.argv)!=2: raise SystemExit('Usage: fetch_trombone_notes.py PRIVATE_DESTINATION')
dest=Path(sys.argv[1])
dest.mkdir(exist_ok=True,parents=True)
origin='https://theremin.music.uiowa.edu/mis-pitches-2012/MISTenorTrombone2012.html'
notes=dict(C=0,Db=1,D=2,Eb=3,E=4,F=5,Gb=6,G=7,Ab=8,A=9,Bb=10,B=11)
class Links(HTMLParser):
    def handle_starttag(self,tag,attrs):
        global files
        h=dict(attrs).get("href","")
        m=re.search(r"TenorTrombone\.ff\.([A-G]b?)([2-5])\.stereo\.aif$",h,re.I)
        if m and 40 <= (n:=12*(int(m[2])+1)+notes[m[1]]) <= 58:
            files[n]=urljoin(origin,quote(h,safe="/.:"))
files={}
page=subprocess.check_output(['curl','-fsSL','--max-time','30',origin],text=True)
Links().feed(page)
assert set(files)==set(range(40,59)),files
def fetch(item):
    n,url=item
    target=dest/f'{n}.aif'
    if not target.exists():
        tmp=target.with_suffix('.part')
        subprocess.run(['curl','-fsSL','--retry','2','--max-time','35',url,'-o',str(tmp)],check=True)
        tmp.replace(target)
    subprocess.run(['ffmpeg','-nostdin','-v','error','-i',str(target),'-f','null','-'],check=True)
    return n,hashlib.sha256(target.read_bytes()).hexdigest()
with ThreadPoolExecutor(max_workers=8) as pool: digest=dict(pool.map(fetch,sorted(files.items())))
print('Decoded Iowa tenor trombone MIDI notes:',sorted(digest))
(dest/'verified.json').write_text(json.dumps({'directory':origin,'files':files,'sha256':digest},indent=2))
