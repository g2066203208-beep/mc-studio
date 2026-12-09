#!/usr/bin/env python3
"""Generate an original synthetic test skin resource pack; no external player data."""
import json,sys,struct,zlib
from pathlib import Path
root=Path(sys.argv[1]);pack=root/"resourcepacks"/"ls-ci-fixture"
pack.mkdir(parents=True,exist_ok=True)
(pack/"pack.mcmeta").write_text(json.dumps({"pack":{"pack_format":34,"description":"Living Skin synthetic CI fixture"}}))
a=[[(0,0,0,0) for x in range(64)] for y in range(64)]
for y in range(8,16):
    for x in range(8,16):a[y][x]=(174,120,90,255)
for x,c in [(9,(245,242,233,255)),(10,(40,88,145,255)),(13,(32,91,57,255)),(14,(245,242,233,255))]:a[12][x]=c
# Fill visible base surfaces, preserve the face and leave overlay transparent.
for slim in (False,True):
    b=[row[:] for row in a]
    for x,y,w,h,d in [(0,0,8,8,8),(16,16,8,12,4),(40,16,3 if slim else 4,12,4),(32,48,3 if slim else 4,12,4),(0,16,4,12,4),(16,48,4,12,4)]:
        for xx,yy,ww,hh in [(x+d,y,w,d),(x+d+w,y,w,d),(x,y+d,d,h),(x+d,y+d,w,h),(x+d+w,y+d,d,h),(x+2*d+w,y+d,w,h)]:
            for j in range(yy,yy+hh):
                for i in range(xx,xx+ww):
                    if b[j][i][3]==0:b[j][i]=(68+(i*3)%90,95+(j*2)%70,133,255)
    def chunk(t,d):return struct.pack(">I",len(d))+t+d+struct.pack(">I",zlib.crc32(t+d)&0xffffffff)
    data=b"".join(b"\0"+bytes(v for c in row for v in c) for row in b)
    png=b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",64,64,8,6,0,0,0))+chunk(b"IDAT",zlib.compress(data))+chunk(b"IEND",b"")
    dest=pack/"assets/minecraft/textures/entity/player"/("slim" if slim else "wide")
    dest.mkdir(parents=True,exist_ok=True)
    for name in ("steve","alex","ari","efe","kai","makena","noor","sunny","zuri"):(dest/(name+".png")).write_bytes(png)
(root/"options.txt").write_text('resourcePacks:["vanilla","file/ls-ci-fixture"]\n')
print("Prepared synthetic fixture in",root)
