"""Sample actual Voxy 0.6.0 voxel IDs at chosen block coordinates; always read-only.
Run only after Minecraft has exited. Use the pinned local RocksDB JNI and system Zstd.
"""
import argparse
import base64
import ctypes
import ctypes.util
import gzip
import struct
import subprocess
from pathlib import Path
library=ctypes.util.find_library('zstd')
if not library: raise RuntimeError('libzstd is required')
z=ctypes.CDLL(library)
z.ZSTD_decompress.argtypes=[ctypes.c_void_p,ctypes.c_size_t,ctypes.c_void_p,ctypes.c_size_t]
z.ZSTD_decompress.restype=ctypes.c_size_t
z.ZSTD_isError.argtypes=[ctypes.c_size_t]
z.ZSTD_isError.restype=ctypes.c_uint
cli=argparse.ArgumentParser(description=__doc__)
cli.add_argument("--java", required=True)
cli.add_argument("--classpath", required=True)
cli.add_argument("voxy_dir",type=Path,help="Voxy directory of one local save")
cli.add_argument("positions",nargs="+",help="Block coordinates x,y,z; use -- before negative positions")
args=cli.parse_args()
stores=list(args.voxy_dir.glob("*/storage"))
if len(stores)!=1: cli.error("expected exactly one Voxy RocksDB store")
db=stores[0]
try:
    coordinates=[tuple(map(int,item.split(","))) for item in args.positions]
except ValueError:
    cli.error("coordinates must be integers")
if not 1<=len(coordinates)<=100 or any(len(p)!=3 for p in coordinates):
    cli.error("expected 1–100 positions in x,y,z form")
if any(abs(x)>=30_000_000 or not -4096<=y<4096 or abs(z)>=30_000_000
       for x,y,z in coordinates):
    cli.error("coordinates outside the supported Voxy key range")
java=[args.java,"-cp",args.classpath,"ReadVoxyValues",str(db)]
def lookup(keys):
 return dict(line.split(' ',1) for line in subprocess.check_output(java+keys,text=True).splitlines())
def skey(level,x,y,z):
 w=(32<<level); x,y,z=x//w,y//w,z//w
 return f'{((level<<60)|((y&255)<<52)|((z&16777215)<<28)|((x&16777215)<<4)):016x}'
indexed=lookup(sorted({skey(l,*pos) for pos in coordinates for l in range(5)}))
decoded={}
for key,raw in indexed.items():
 if raw=='absent': continue
 src=base64.b64decode(raw)
 dst=ctypes.create_string_buffer(512*1024)
 done=z.ZSTD_decompress(dst,len(dst),src,len(src))
 if z.ZSTD_isError(done): raise RuntimeError(f'bad decode {key}: {src[:16].hex()}')
 raw=dst.raw[:done]
 if len(raw)<16: raise ValueError(f"truncated header for {key}")
 stored,meta=struct.unpack_from('<QQ',raw)
 n=meta&65535
 if stored!=int(key,16) or not 1<=n<=32768 or len(raw)!=16+65536+8*n:
     raise ValueError(f"unexpected Voxy 0.6.0 payload at {key}")
 decoded[key]=raw, n,(meta>>16)&255
points=[]
for pos in coordinates:
    values=[]
    for level in range(5):
        key=skey(level,*pos)
        if key not in decoded:
            values.append(None)
            continue
        raw,num_entries,children=decoded[key]
        x,y,z=[(component>>level)&31 for component in pos]
        index=x+32*z+1024*y
        entry=struct.unpack_from("<H",raw,16+index*2)[0]
        if entry>=num_entries:
            raise ValueError(f"Invalid palette index at {key}")
        state=struct.unpack_from("<Q",raw,16+65536+entry*8)[0]
        values.append(((state>>27)&0xfffff,children))
    points.append((pos,values))
def state_key(state_id):
    return f"m:{(1<<30)|state_id:08x}"
def state_name(serialized):
    if serialized=="absent":
        return "unmapped"
    data=gzip.decompress(base64.b64decode(serialized))
    marker=data.find(b"\x08\x00\x04Name")
    if marker<0:
        return "unnamed"
    start=marker+7
    size=struct.unpack_from(">H",data,start)[0]
    return data[start+2:start+2+size].decode("utf-8")
keys={state_key(item[0]) for _,values in points for item in values if item and item[0]}
names={key:state_name(value) for key,value in lookup(sorted(keys)).items()} if keys else {}
for pos,values in points:
    columns=[]
    for level,item in enumerate(values):
        if item is None:
            columns.append(f"L{level}:absent")
            continue
        state_id,children=item
        name=names[state_key(state_id)] if state_id else "minecraft:air"
        columns.append(f"L{level}:{name}(id={state_id},children={children:02x})")
    print(*pos,*columns)
