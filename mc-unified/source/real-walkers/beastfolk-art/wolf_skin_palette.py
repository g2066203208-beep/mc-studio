"""Local, deterministic extraction from conventional, unrotated Minecraft skin UVs.
No skin identity or texture is copied to a transformed character.
"""
from collections import Counter
from math import isqrt
def dist(a,b):return sum((x-y)**2 for x,y in zip(a,b))
def mix(base,accent,fraction):return tuple(round(a*(1-fraction)+b*fraction) for a,b in zip(base,accent))
def hex_rgb(a):return ''.join(f'{x:02x}' for x in a)
def extract(sample,width=64,height=64):
    if width!=height or width%64:raise ValueError('expected 64x64 or an integer-resolution equivalent')
    tile=width//64
    def rgb(x,y):
        a=sample((x*tile+tile//2,y*tile+tile//2))
        return tuple(int(p) for p in a[:3]) if len(a)<4 or a[3]>=128 else None
    def patch(x0,y0,x1,y1):return [a for y in range(y0,y1) for x in range(x0,x1) if (a:=rgb(x,y)) is not None]
    def tone(values,fallback):
        if not values:return fallback
        # Quantized frequency robust to a few pixel highlights, then take a representative real color.
        bins=Counter(tuple(min(15,(c+8)//16) for c in a) for a in values)
        peak=max(bins.values())
        best=min((k for k in bins if bins[k]==peak),key=lambda a:sum(dist(tuple(x*16 for x in a),b) for b in values))
        actual=[a for a in values if tuple(min(15,(c+8)//16) for c in a)==best]
        return tuple(round(sum(a[i] for a in actual)/len(actual)) for i in range(3))
    skin=tone(patch(11,11,13,14)+patch(9,13,11,14)+patch(13,13,15,14),(160,118,93))
    hair=tone(patch(9,8,15,10)+patch(8,1,16,6),(78,62,53))
    # Eye cues are typical positions, not a universal face layout. Avoid reporting whites or skin as an iris.
    def eyes(x):
        def plausible(a):
            return a is not None and max(a)-min(a)>=16 and dist(a,skin)>2300 and dist(a,hair)>2300 and max(a)<247
        center=rgb(x,12)
        if plausible(center):return center
        return tone([a for a in patch(x,11,x+1,14) if plausible(a)],None)
    li,ri=eyes(10),eyes(13)
    iris_l=li or ri or (137,119,86)
    iris_r=ri or li or (137,119,86)
    cloth=tone(patch(21,21,27,31),(89,91,81))
    trim=[a for a in patch(20,20,28,31)+patch(36,52,44,61)
          if dist(a,cloth)>4100 and dist(a,skin)>3000 and max(a)-min(a)>32]
    accent=tone(trim,tuple(round(p*.65) for p in cloth))
    return {'hair':hair,'iris_left':iris_l,'iris_right':iris_r,'skin':skin,'cloth':cloth,'accent':accent}
