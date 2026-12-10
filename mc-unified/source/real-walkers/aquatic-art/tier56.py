"""Aquatic tiers 5–6: original Minecraft-pixel accessory geometry."""

def _pair_fin(k, name, points, c, t=.45):
    k.fin(name + ".R", points, c, t)
    k.fin(name + ".L", tuple((-x, y, z) for x, y, z in reversed(points)), c, t)


def _fluke(k, name, y, z, span, length, c, edge):
    # Symmetric horizontal flukes, with a shallow notch and stepped tips.
    pts = ((.2, y, z), (span*.39, y+.20*length, z),
           (span*.84, y+.54*length, z), (span, y+.83*length, z),
           (span*.65, y+length, z), (span*.21, y+.79*length, z),
           (.20, y+.52*length, z))
    _pair_fin(k, name, pts, c, .55)
    _pair_fin(k, name + ".iridescent_edge",
              ((span*.53,y+.50*length,z+.30), (span*.87,y+.60*length,z+.30),
               (span,y+.83*length,z+.30), (span*.74,y+.77*length,z+.30)), edge, .10)


def mermaid(k):
    jade, dark, light, coral, pearl = "#258C80", "#14504E", "#5BDBB7", "#DA788F", "#FFE2C2"
    # The lower half is one tail, not trousers hidden behind a tail accessory.
    chain = [((0,0,11.8),(7.8,4.2,3.2)),
             ((0,.3,9.5),(6.5,4.1,3.0)),
             ((0,1.1,7.2),(5.5,4.1,3.1)),
             ((0,2.35,5.1),(4.6,4.4,2.9)),
             ((0,4.05,3.4),(3.8,4.55,2.7)),
             ((0,6.0,2.45),(2.65,3.4,2.1)),
             ((0,7.65,1.9),(2.0,2.3,1.4))]
    for i, (p, size) in enumerate(chain):
        x,y,z = p
        sx,sy,sz = size
        k.box("Tail.segment.%02d" % i, p, size, (jade,dark,jade)[i%3])
        k.box("Tail.ventral.%02d" % i, (x,y-sy/2+.07,z-.14), (sx*.54,.21,sz*.72), light)
        if i < 5:
            for s in (-1,1):
                k.box("Tail.scale.%02d.%d" % (i,s), (s*(sx/2-.18),y-.48,z+.45),
                      (.38,.92,.45), pearl if i%2 else light)
    _fluke(k,"Tail.fluke",8,1.65,6.6,4.4,jade,light)
    _pair_fin(k,"Fin.hip",((3.2,.1,11),(5.6,.1,9.5),(4.9,.1,7.7),(2.6,.1,8.5)), coral,.4)
    _pair_fin(k,"Fin.ear",((3.6,-.35,29.3),(6,-.35,30.1),(6.15,-.35,28.1),(4.25,-.35,26.8)),light,.42)
    _pair_fin(k,"Fin.ear_inset",((4.1,-.59,28.9),(5.53,-.59,29.4),(4.57,-.59,27.5)), coral,.14)
    k.box("Pearl.waist_clasp",(0,-2.24,12.8),(1.5,.6,1.35),pearl)
    for s in (-1,1):
        k.beam("Shoulder.shell_trim.%d" % s,(s*.7,-2.33,20),(s*3.55,-2.33,23.2),.85,.35,coral)
        k.box("Pearl.temple.%d" % s,(s*3.31,-4.16,30.85),(.62,.30,.62),pearl)


def angler(k):
    base, slate, edge, ring, glow = "#252044", "#463658", "#A568A5", "#B8EBD8", "#B9FFEA"
    k.box("Hood.back",(0,3.7,28),(8.55,1.55,7.7),base)
    for s in (-1,1):
        k.box("Jaw.hinge.%d"%s,(s*3.34,-2.08,25.5),(2.25,4.85,3),slate)
        for i in range(3):
            k.box("Gill.%d.%d"%(s,i),(s*4.5,-.75+i*.83,27.3+i*.52),(.35,1.12,.34),edge)
        for i in range(3):
            k.box("Jaw.ivory.%d.%d"%(s,i),(s*(1.15+i*.97),-4.76,24.72+(.16*(i%2))),(.50,.41,.66+(i%2)*.34),"#D2D5DB")
    k.box("Jaw.hem",(0,-4.56,24.16),(7.1,.82,1.05),base)
    line = [(0,1.15,31.25),(0,1.55,36.45),(.05,-.9,38.15),(.18,-4.55,37.95),(.3,-6.6,35.6),(.35,-7.15,34.2)]
    for i,(a,b) in enumerate(zip(line,line[1:])):
        k.beam("Lure.stalk.%d"%i,a,b,1.18-i*.09,1.12-i*.10, (slate,edge)[i%2])
    k.box("Lure.frame",(.35,-7.15,33.9),(2.65,2.2,1.0),ring)
    k.box("Lure.luminous_core",(.35,-7.15,32.7),(2.0,1.9,2.0),glow)
    k.box("Lure.underside",(.35,-7.15,31.83),(1.2,1.2,.45),"#F0FFF3")
    _pair_fin(k,"Fin.shoulder",((3.65,1.6,22.9),(6.7,1.6,25.5),(7.3,1.6,23.75),(4.35,1.6,19.8)),slate,.55)
    _pair_fin(k,"Fin.shoulder_edge",((5.15,1.23,23.7),(6.7,1.23,25.5),(7.3,1.23,23.75)),edge,.16)


def guardian(k):
    teal, dark, haze, copper, ivory, pupil = "#397A70","#233D46","#79AD94","#EE9E59","#F6DDB3","#A63644"
    k.box("Visor.foundation",(0,-4.17,28.25),(7.6,.91,5.15),dark)
    k.box("Visor.eye_rim",(0,-4.67,28.17),(5.25,.54,4.2),copper)
    k.box("Visor.sclera",(0,-4.97,28.15),(4.0,.28,3.30),ivory)
    k.box("Visor.iris",(0,-5.15,28.05),(2.0,.31,2.65),pupil)
    k.box("Visor.pupil",(.08,-5.32,28.08),(.73,.21,1.92),dark)
    k.box("Visor.catchlight",(-.32,-5.45,28.74),(.45,.13,.45),"#FFFFFF")
    k.box("Crown.keystone",(0,0,32.35),(3.7,5.7,.82),haze)
    for s in (-1,1):
        k.box("Temple.armor.%d"%s,(s*3.38,0,28.55),(2.20,7.1,5.85),teal)
        for i,(y,z) in enumerate(((-1.65,31.75),(1.45,31.3),(3.0,28.15))):
            a=(s*4.13,y,z); b=(s*(6.6-i*.40),y+.55,z+1.15-(i*.53))
            k.beam("Temple.spine.%d.%d"%(s,i),a,b,1.13,1.27,copper)
            k.box("Temple.spine_mount.%d.%d"%(s,i),a,(.7,1.56,1.58),haze)
        k.box("Mantle.clasp.%d"%s,(s*2.72,-2.29,22.65),(2.12,.65,2.6),teal)
        for i in range(3):
            k.box("Mantle.insignia.%d.%d"%(s,i),(s*(2.72-i*.36),-2.67,23.14-i*.55),(.36,.1,.4),copper)
    for i in range(3):
        k.beam("Dorsal.spike.%d"%i,(0,2.2,23-i*2.8),(0,5.4-i*.53,25.1-i*3),1.1,1.1,copper)


def whale(k):
    navy, steel, pale, highlight = "#294A64","#46788B","#B4CAA9","#81B9AE"
    k.box("Rostrum",(0,-4.23,27.96),(8.1,2.95,4.0),steel)
    k.box("Rostrum.upper",(0,-4.26,29.43),(7.75,2.72,1.55),navy)
    k.box("Rostrum.throat",(0,-4.15,26.38),(7.50,2.8,1.53),pale)
    k.box("Blowhole.slot",(0,1.18,32.1),(2.1,1.05,.26),navy)
    k.box("Baleen.undershirt",(0,-2.14,17.95),(6.3,.42,9.65),pale)
    for i in range(5):
        x=(i-2)*1.10
        k.box("Baleen.pleat.%d"%i,(x,-2.39,17.53),(0.24,.23,8.2-abs(i-2)*.5),highlight)
    for s in (-1,1):
        # Flat navy backs and old-ivory undersides evoke long whale flippers.
        k.fin("Flipper.%d"%s,((s*3.55,1.37,22.1),(s*8.4,1.37,20.3),
             (s*10.8,1.37,13.4),(s*8.9,1.37,11.6),(s*5.4,1.37,14.2)),steel,1.32)
        k.fin("Flipper.ivory.%d"%s,((s*4.3,.63,20.65),(s*8.0,.63,17.6),
             (s*9.8,.63,13.45),(s*8.33,.63,13)),pale,.21)
    k.beam("Tail.mount",(0,1.65,14.0),(0,5.65,11.35),3.7,3.25,navy)
    k.beam("Tail.stock",(0,5.5,11.45),(0,9.75,10.48),2.55,2.3,steel)
    _fluke(k,"Tail.fluke",9.6,10.45,8.4,4.9,steel,highlight)


def octopus(k):
    wine, mauve, orange, rose, cup = "#632B54","#9F476A","#DB795A","#F9A995","#FFD7B2"
    k.box("Mantle.rear",(0,4.0,28.45),(8.7,3.6,7.4),wine)
    k.box("Mantle.step",(0,4.65,32.35),(6.6,2.2,1.3),mauve)
    k.box("Mantle.spots.L",(-2,5.85,29.8),(2.12,.24,2.32),orange)
    k.box("Mantle.spots.R",(2.15,5.85,28.9),(1.16,.24,1.23),rose)
    k.box("Harness.rear",(0,2.11,17.6),(6.5,.76,7.5),wine)
    # Exactly four visibly independent roots. The base rig retains the two hands.
    for side in (-1,1):
        for upper in (0,1):
            label=("Upper" if upper else "Lower")+(".L" if side<0 else ".R")
            def p(x,y,z): return (side*x,y,z)
            chain=([p(2.3,2.55,20.55),p(6.9,3.35,20.15),p(9.9,2.75,23.65),
                    p(10.8,.45,27.25),p(9.25,-1.75,29.15),p(7.6,-2.1,28.1)] if upper else
                   [p(2.45,2.7,15.0),p(7.1,3.5,14.3),p(11.2,4,11.95),
                    p(13.1,1.35,10.75),p(12.35,-1.85,12.7),p(10.45,-2.65,14.65)])
            k.box("Tentacle.socket."+label,chain[0],(2.15,1.8,2),orange)
            for i,(a,b) in enumerate(zip(chain,chain[1:])):
                w=(2.05,1.75,1.43,1.13,.83)[i]
                k.beam("Tentacle."+label+".%02d"%i,a,b,w,w*.94,(wine,mauve,orange)[min(i,2)])
                for j,t in enumerate((.27,.70)):
                    mid=tuple(a[n]+(b[n]-a[n])*t for n in range(3))
                    y=mid[1]-w*.37
                    k.box("Tentacle.suction."+label+".%02d.%d"%(i,j),
                          (mid[0],y,mid[2]-w*.27),(w*.53,.42,w*.48),rose)
                    k.box("Tentacle.suction_center."+label+".%02d.%d"%(i,j),
                          (mid[0],y-.22,mid[2]-w*.27),(w*.29,.15,w*.28),cup)


def orca(k):
    coal, slate, ink, pearl, soft = "#131E2A","#2D4354","#102335","#E9ECE3","#9AB7B9"
    k.box("Orca.rostrum",(0,-4.15,27.5),(8.0,2.7,3.8),coal)
    k.box("Orca.jaw_line",(0,-4.47,26.05),(7.8,2.25,.6),pearl)
    k.box("Orca.white_chest",(0,-2.22,18.95),(5.6,.56,9.0),pearl)
    k.box("Orca.white_belt",(0,-2.18,14.22),(3.65,.48,1.45),soft)
    for s in (-1,1):
        # Markings trail behind the eyes rather than looking like white pupils.
        for i,(y,z,h) in enumerate(((-1.95,29,.95),(-.48,28.88,1.5),(1.00,28.61,1.23))):
            k.box("Orca.eye_patch.%d.%d"%(s,i),(s*4.11,y,z),(.34,1.57,h),pearl)
        k.fin("Orca.paddle.%d"%s,((s*3.65,2.15,19.9),(s*7.45,2.15,18.6),
             (s*9.25,2.15,14.85),(s*7.42,2.15,12.95),(s*4.8,2.15,15.4)),slate,.95)
        k.box("Orca.shoulder_panel.%d"%s,(s*3.76,1.5,22.0),(1.65,2.24,2.0),ink)
    k.fin("Orca.tall_dorsal",((0,2.35,21.5),(0,3.35,25.5),(0,6.7,31.8),
          (0,8.85,30.75),(0,8.2,27.7),(0,7.45,23.2),(0,5.75,20.85)),coal,1.35)
    k.fin("Orca.dorsal_crease",((.73,4.3,25.7),(.73,6.8,31.65),
          (.73,7.72,31.0),(.73,6.7,28.2),(.73,5.1,24.2)),slate,.16)
    k.beam("Orca.tail_root",(0,1.85,13.55),(0,5.35,11.55),3.4,3.25,coal)
    k.beam("Orca.tail_peduncle",(0,5.25,11.61),(0,9.15,9.65),2.24,2.17,slate)
    _fluke(k,"Orca.tail_fluke",9.06,9.65,6.95,3.75,ink,soft)


BUILD = dict(mermaid=mermaid, angler=angler, guardian=guardian,
             whale=whale, octopus=octopus, orca=orca)
