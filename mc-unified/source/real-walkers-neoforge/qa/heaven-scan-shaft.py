import io, struct, zlib, gzip, sys
from pathlib import Path
from collections import Counter
def read_nbt(raw):
    f=io.BytesIO(raw)
    def n(fmt): return struct.unpack('>'+fmt,f.read(struct.calcsize('>'+fmt)))[0]
    def string(): return f.read(n('H')).decode(errors='replace')
    def p(t):
        if t in range(1,7): return n('bhiqfd'[t-1])
        if t==7: return f.read(n('i'))
        if t==8: return string()
        if t==9:
            k=n('B');return [p(k) for _ in range(n('i'))]
        if t==10:
            d={}
            while k:=n('B'):
                key=string();d[key]=p(k)
            return d
        if t in (11,12): return [n('i' if t==11 else 'Q') for _ in range(n('i'))]
        raise ValueError(t)
    k=n('B');string();return p(k)
def chunk(region,cx,cz):
    p=region/f'r.{cx//32}.{cz//32}.mca'
    pos=4*(cx%32+32*(cz%32))
    with p.open('rb') as s:
        s.seek(pos); i=int.from_bytes(s.read(4),'big')>>8
        if not i:return None
        s.seek(i*4096); k=int.from_bytes(s.read(4),'big')
        typ=s.read(1)[0]; b=s.read(k-1)
    return read_nbt({1:gzip.decompress,2:zlib.decompress,3:lambda v:v}[typ](b))
def scan(path,y0,y1,x0=-14,x1=14,z0=-19,z1=19):
    out=Counter(); ex={}
    for cx in range(x0//16,x1//16+1):
     for cz in range(z0//16,z1//16+1):
      c=chunk(path,cx,cz)
      if c is None:continue
      for e in c.get('sections',[]):
        s=e.get('block_states')
        if not s:continue
        palettes=[x['Name'] for x in s['palette']]
        bits=max(4,(len(palettes)-1).bit_length()); per=64//bits
        for y in range(max(y0,e['Y']*16),min(y1,e['Y']*16+15)+1):
         for z in range(max(z0,cz*16),min(z1,cz*16+15)+1):
          for x in range(max(x0,cx*16),min(x1,cx*16+15)+1):
           j=(y%16)*256+(z%16)*16+x%16
           k=(s['data'][j//per] >> ((j%per)*bits)) & ((1<<bits)-1) if 'data' in s else 0
           name=palettes[k]
           if not name.endswith((':air',':cave_air',':void_air')):
            tup=(y,name);out[tup]+=1
            if len(ex.setdefault(tup,[]))<8:ex[tup].append((x,z))
    for k,num in sorted(out.items()):print(k,num,ex[k])
for y in [(125,132),(222,230)]:
 base=Path(sys.argv[1]); p=base/'dimensions/angel_cloud_gate/heaven/region' if y[0]==125 else base/'region'
 print(p.name,*y);scan(p,*y)
