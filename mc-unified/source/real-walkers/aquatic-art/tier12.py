"""Voxel silhouettes for aquatic ranks 1–2 (X sideways, +Y rear, Z up)."""


def _box(k, name, x, y, z, sx, sy, sz, color):
    return k.box(name, (x, y, z), (sx, sy, sz), color)


def _gills(k, base, accent, z=26.5):
    for side, label in ((-1, 'R'), (1, 'L')):
        _box(k, f'{label} cheek plate', side*4.03, -2.0, z+.40, .40, 3.25, 2.1, base)
        for stripe in range(3):
            _box(k, f'{label} gill slit {stripe+1}', side*4.27, -2.9+stripe*.88, z+.20+stripe*.20, .19, .44, .94, accent)


def turtle(k):
    ink, jade, green, mint = '#1C473F', '#31715C', '#519266', '#89BA78'
    olive, cream = '#C2A65F', '#F1D98A'
    # Octagonal shell rim with stepped scutes, not a rectangular backpack.
    k.fin('Carapace shaped rim',((-3.65,3.3,12.15),(3.65,3.3,12.15),(5.25,3.3,14.3),(5.45,3.3,21.8),(3.65,3.3,24.1),(-3.65,3.3,24.1),(-5.45,3.3,21.8),(-5.25,3.3,14.3)),ink,3.05)
    for name, y, z, w, d, h, c in (
        ('Carapace edge band',4.17,18.2,9.2,2.0,10.5,jade),
        ('Carapace shoulder bevel',4.9,18.9,8.75,2.35,10.0,jade),
        ('Carapace crown',6.03,18.85,6.8,1.15,8.15,jade),
    ):
        _box(k,name,0,y,z,w,d,h,c)
    for row,z in enumerate((15.25,18.82,22.48)):
        for i,x in enumerate((-2.3,0,2.3)):
            # deliberately trim corners to avoid a featureless square back
            if row==2 and i!=1: continue
            c = (green, mint, green)[(i+row)%3]
            _box(k, f'Scute {row}-{i}',x,6.61,z,2.02,.65,2.65,c)
    for x in (-3.81,3.81):
        for z in (15.9,18.35,20.8):
            _box(k,'Rim plate',x,5.92,z,1.24,.68,1.6,olive)
    # Shell wrapping forward provides readable healthy contrast from the face side.
    for i,z in enumerate((14,16.45,18.9,21.33)):
        _box(k,'Ventral band '+str(i),0,-2.4,z,(5.1,6.15,6.6,5.5)[i],.85,1.95,
             (olive,cream,cream,olive)[i])
    _gills(k,jade,mint)
    _box(k,'Flat turtle beak',0,-4.52,26.47,3.6,1.26,1.12,olive)
    _box(k,'Beak lower edge',0,-4.63,25.93,3.2,1.00,.24,cream)
    for side in (-1,1):
        k.fin('Visible jade shoulder fin',((side*3.85,2.6,20.1),(side*8.55,4.8,17.3),(side*9.38,3.7,15.92),(side*7.65,2.5,14.75),(side*4.25,1.4,16.7)),green,.46)
    for s in (-1,1):
        _box(k,'Toe flipper',s*2.03,-1.1,1.55,4.42,3.15,.88,jade)
        for x in (-1,0,1):
            _box(k,'Toe claw',s*2.03+x*1.0,-2.8,1.51,.43,.63,.37,cream)
        x=s*(5.58 if k.slim else 6)
        _box(k,'Forearm flipper root',x,0.2,13.9,3.3,4.9,2.4,jade)
        k.fin('Forearm flipper',((x,1.25,14.7),(x+s*2,1.0,12.6),(x+s*2,1.0,11.7),(x+s*.25,-.75,12.65)),green,.42)


def puffer(k):
    ochre, golden, cream, spike, dots = '#90562C', '#D8943A', '#F0CB82', '#D5AA64', '#604133'
    _box(k,'Inflatable body central shell',0,.12,18.2,8.7,5.5,9.1,golden)
    _box(k,'Inflatable body shoulder taper',0,.05,22.5,7.7,4.8,2.0,golden)
    _box(k,'Throat taper',0,-.9,23.65,5.9,3.7,1.2,cream)
    _box(k,'Barrel torso rounded sides',0,0,18.05,11.4,6.6,8.3,golden)
    _box(k,'Barrel belly front step',0,-2.33,17.9,9.75,2.72,8.65,cream)
    _box(k,'Barrel belly contrast plate',0,-3.81,17.9,7.88,.54,6.4,'#E8BA6B')
    _box(k,'Barrel rear step',0,3.07,18.04,9.5,2.43,8.40,golden)
    _box(k,'Tail-side waist strip',0,3.89,13.97,7.6,.7,1.5,ochre)
    _box(k,'Pale ventral outer patch',0,-3.99,17.8,6.75,.55,7.7,cream)
    _box(k,'Pale ventral center patch',0,-4.29,17.8,4.57,.18,8.62,'#F8DFA7')
    for s in (-1,1):
        _box(k,'Pectoral root',s*4.25,.40,17.45,1.5,3.65,4.5,ochre)
        k.fin('Pectoral orange fan',((s*5.15,-1.8,18.4),(s*8.50,-2.2,17.85),(s*8.58,-2.25,15.7),(s*5.38,-2.05,16.35)),golden,.52)
        k.fin('Pectoral pale edge',((s*5.45,-2.55,18.18),(s*8.33,-2.57,17.72),(s*8.37,-2.60,17.23),(s*5.65,-2.57,17.68)),cream,.23)
        for j,(y,z) in enumerate(((-1.8,15.5),(1.7,16.9),(1.8,21.0),(-1.9,20.6))):
            _box(k, f'Flank dotted scale {j}',s*4.32,y,z,.44,.62,.6,dots)
        for j,(y,z) in enumerate(((1.95,15.0),(-1.65,16.9),(2.2,19.35),(-1.7,21.2))):
            k.beam(f'Short side spine {j}',(s*4.28,y,z),(s*5.65,y+.52,z+.37),.57,.57,spike)
        for j,x in enumerate((1.2,2.8,4.0)):
            k.beam(f'Short rear spine {j}',(s*x,2.56,18.7+(j%2)*2),(s*x,3.75,19.11+(j%2)*2),.52,.52,spike)
        _box(k,'Lower peach cheek',s*3.72,-3.7,26.13,1.25,.75,1.5,cream)
    for x in (-2.5,0,2.5):
        k.beam('Top short spine',(x,1.42,23.5),(x,2.45,24.66),.56,.56,spike)
    _gills(k,ochre,dots,27)
    k.fin('Tail fan',((0,3.58,14.2),(0,7.4,15.5),(0,6.75,13.85),(0,7.20,12.57),(0,3.65,13.36)),golden,.49)


def squid(k):
    dark, plum, coral = '#382232','#724355','#A46169'
    lip, light, teal = '#D0978A','#F0B5A4','#719F9A'
    # Mantle wraps the crown and rises into two angled mantle flaps.
    _box(k,'Squid mantle rear',0,4.15,29.35,7.45,1.9,7.0,plum)
    _box(k,'Squid dark crown',0,.8,32.18,6.8,6.55,1.0,plum)
    _box(k,'Mantle coral seam',0,1.45,32.8,5.6,4.95,.4,coral)
    for s in (-1,1):
        x=s*3.95
        k.fin('Mantle fin',((x,1.4,29.0),(s*6.0,3.1,30.55),(s*5.8,3.6,33.35),(x,-.45,31.8)),coral,.43)
        _box(k,'Mantle side stripe',x,3.2,28.4,1.4,1.7,4.9,plum)
        _box(k,'Ink pouch band',s*2.15,2.72,15.93,2.25,1.35,2.0,dark)
        _box(k,'Ink pouch seal',s*2.15,3.44,16.22,.85,.45,.93,teal)
        for n in range(3):
            a=(s*(1.2+n*1.22),2.0+n*.38,15.1-n*.48)
            b=(s*(1.85+n*1.42),4.4+n*.55,11.85-n*.33)
            c=(s*(2.05+n*1.66),5.85+n*.6,9.18+n*.5)
            d=(s*(2.9+n*1.57),6.4+n*.9,9.8+n*.55)
            k.beam(f'Squid arm {n+1} shoulder',a,b,1.07,.90,plum)
            k.beam(f'Squid arm {n+1} bend',b,c,.85,.76,coral)
            k.beam(f'Squid arm {n+1} curling tip',c,d,.52,.54,lip)
            for h,t in enumerate((.2,.51,.79)):
                pos=tuple(a[j]+(b[j]-a[j])*t for j in range(3))
                _box(k,f'Inner sucker {n}-{h}',pos[0]-s*.47,pos[1],pos[2],
                     .29,.44,.44,light)
    # Lead two ribbons forward for the front read; the other six remain rear branches.
    for side in (-1,1):
        a=(side*3.45,-.4,15.35);b=(side*5.5,-2.1,12.15);c=(side*8.92,-2.8,9.9);d=(side*9.32,-4.53,12.46)
        k.beam('Outer feeler root '+str(side),a,b,1.22,1.11,plum)
        k.beam('Outer feeler bend '+str(side),b,c,1.03,.89,coral)
        k.beam('Outer feeler curled tip '+str(side),c,d,.63,.69,lip)
        for i in range(3):
            q=tuple(b[j]+(c[j]-b[j])*(i+1)*.24 for j in range(3))
            _box(k,'Visible sucker '+str((side,i)),q[0],q[1]-.48,q[2],.62,.25,.61,light)
    _gills(k,plum,lip,26.65)


def dolphin(k):
    navy, slate, blue, ice, pearl = '#2D495C','#456C86','#5C91AB','#98D8DF','#D8E9E5'
    _box(k,'Dolphin forehead panel',0,-3.72,30.52,6.3,.78,2.64,blue)
    _box(k,'Dolphin melon crown',0,-1.07,32.07,5.4,5.1,.83,slate)
    _box(k,'Sculpted short rostrum',0,-4.35,26.77,4.15,2.41,1.38,blue)
    _box(k,'Rostrum pale jaw',0,-4.48,26.15,3.75,2.12,.44,pearl)
    _box(k,'Ventrum',0,-2.27,17.99,4.35,.66,8.7,pearl)
    k.fin('Dolphin swept dorsal',((0,2.4,20.0),(0,4.7,21.4),(0,7.25,24.4),(0,6.0,19.8),(0,2.4,17.0)),slate,.91)
    for s in (-1,1):
        _box(k,'Sonar pearl',s*4.12,-.24,29.6,.76,1.55,1.18,ice)
        for i in range(2):
            _box(k,'Sonar sensor pixel',s*4.2,.99+i*.79,29.78+i*.34,.32,.43,.43,ice)
        x=s*(5.56 if k.slim else 6)
        k.fin('Dolphin forearm flipper',((x,1.35,17.8),(x+s*1.12,3.75,16.6),(x+s*.82,5.52,14.9),(x,-1.0,14.5)),blue,.53)
    k.beam('Dolphin tail stock',(0,2.08,14.4),(0,7.85,12.16),2.54,1.82,slate)
    k.beam('Dolphin tail taper',(0,7.31,12.4),(0,10.1,12.86),1.93,1.16,blue)
    for s in (-1,1):
        k.fin('Dolphin horizontal fluke',((0,9.45,12.8),(s*2.8,8.2,13.1),(s*5.2,10.0,12.65),(s*3.6,11.53,12.31),(0,10.41,12.86)),navy,.58)


def shark(k):
    navy, blue, frost, red, charcoal = '#253744','#416879','#D7E5DD','#A76463','#1E3945'
    _gills(k,blue,charcoal,26.5)
    _box(k,'Shark forehead bone',0,-3.89,30.16,6.8,.68,2.84,blue)
    _box(k,'Shark snout plate',0,-4.59,26.41,4.14,1.72,1.62,blue)
    _box(k,'Shark white lower jaw',0,-5.21,25.72,3.75,.55,.7,frost)
    _box(k,'Shark pale chest keystone',0,-2.33,19.27,4.83,.72,8.17,frost)
    for s in (-1,1):
        _box(k,'Shark collar scarlet accent',s*2.62,-2.30,22.42,.48,.3,1.87,red)
    k.fin('Shark high dorsal',((0,2.0,21.75),(0,3.66,23.4),(0,7.7,27.5),(0,6.1,22.65),(0,5.75,20.2),(0,2.0,19.6)),navy,1.2)
    # Independent G-shaped tail from the rear of the waist. Player legs stay intact.
    a=(0,1.24,15.1); b=(.65,6.75,13.75); c=(2.35,11.9,14.0); d=(3.35,16.1,15.15)
    k.beam('Independent shark tail muscular root',a,b,4.15,3.35,navy)
    k.beam('Independent shark tail middle',b,c,3.25,2.62,blue)
    k.beam('Independent shark tail taper',c,d,2.23,1.95,navy)
    k.beam('Shark tail countershade',(.6,4.25,12.83),(2.95,13.64,13.37),1.9,.62,frost)
    k.fin('Shark caudal fin upper blade',(d,(4.35,18.04,16.43),(5.63,21.32,22.8),(5.05,20.55,18.4),(4.16,19.06,15.2)),navy,.85)
    k.fin('Shark caudal fin lower blade',(d,(4.25,19.14,15.65),(5.4,20.22,10.3),(4.42,17.66,12.55)),blue,.74)
    _box(k,'Tail edge red marking',4.2,17.85,16.,.38,1.6,.85,red)


def crocodile(k):
    ink, swamp, leaf, moss, gold, teeth = '#252F29','#344D34','#587346','#73874E','#B6A062','#E8DAAF'
    _box(k,'Crocodile upper snout',0,-5.01,27.63,6.25,4.00,1.76,swamp)
    _box(k,'Crocodile snout nose',0,-7.19,27.4,5.43,.64,1.37,leaf)
    _box(k,'Crocodile pale mandible',0,-5.34,25.90,5.75,3.78,.72,gold)
    _box(k,'Crocodile head crown',0,-.6,32.19,6.9,5.98,.65,leaf)
    for s in (-1,1):
        _box(k,'Crocodile heavy eyebrow',s*2.36,-3.93,29.76,2.08,.74,.66,swamp)
        _box(k,'Crocodile nostril',s*1.68,-7.05,28.08,.48,.57,.22,ink)
        for j in range(4):
            _box(k,f'Crocodile jaw tooth {j}',s*2.62,-3.95-j*.75,26.48,.33,.38,.67,teeth)
        for j in range(5):
            _box(k,f'Crocodile rows of back scutes {j}',s*1.63,2.47,13.5+j*2.2,1.72,1.2,1.53,
                 moss if j%2 else leaf)
        x=s*(5.55 if k.slim else 6.)
        for j in range(2):
            _box(k,'Crocodile forearm scale',x,2.1,13.7+j*1.53,2.18,1.10,.92,leaf)
        _box(k,'Crocodile armored foot',s*2.07,-.75,1.42,3.61,3.2,1.16,swamp)
        for j in (-1,0,1):
            _box(k,'Crocodile pale toe claw',s*2.07+j*.8,-2.39,1.18,.29,.75,.38,teeth)
    _box(k,'Crocodile segmented keel plate',0,-2.47,18.63,6.59,.83,7.73,gold)
    for j in range(4):
        _box(k,'Crocodile ventral seam',0,-2.98,15.6+j*1.75,6.36,.31,.28,leaf)
    tail=((0,1.6,14),(-.48,5.65,12.91),(-2.37,9.35,11.77),(-4.52,11.92,11.44),(-6.24,13.9,11.85))
    for i,(a,b) in enumerate(zip(tail,tail[1:])):
        k.beam(f'Crocodile muscular tail {i}',a,b,3.8-i*.75,2.4-i*.43,(swamp,leaf,swamp,leaf)[i])
        if i<3:
            x,y,z=tuple((a[j]+b[j])*.5 for j in range(3))
            for s in (-1,1):
                _box(k,'Crocodile tail crest',x+s*(.8-.12*i),y,z+1.34-i*.23,.56,1.05,.79,moss)


BUILD = dict(turtle=turtle, puffer=puffer, squid=squid, dolphin=dolphin, shark=shark, crocodile=crocodile)
