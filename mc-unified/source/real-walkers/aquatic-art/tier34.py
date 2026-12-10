"""Voxel accessory geometry for the third and fourth aquatic tiers.

All coordinates are in Minecraft skin pixels, +Y to the rear. Names prefix each
element by visual function so attached parts can be found in Blender's Outliner.
"""
from math import cos, sin, tau


def _arms(k):
    return 5.5 if k.slim else 6.0


def _steps(k, label, x, y, z, side, palette, sizes):
    for i, ((dx, dy, dz), size) in enumerate(sizes):
        k.box(f"{label} {i + 1}", (x + side*dx, y+dy, z+dz), size, palette[i % len(palette)])


def mantis_shrimp(k):
    """Multicolored dorsal armor and a symmetrical pair of heavy striking clubs."""
    jade, shadow, coral, orange, gold = "#258B73", "#164A50", "#E65445", "#FF914D", "#FBC579"
    arm = _arms(k)
    for side in (-1, 1):
        tag = "L" if side < 0 else "R"
        k.beam(f"{tag} striking limb", (side*arm, -.5, 19.75), (side*(arm+.85), -3.7, 15.75), 2.25, 2, jade)
        _steps(k, f"{tag} striking club", arm*side, -3.5, 15.8, side, (shadow, coral, orange, gold), (
            ((.80, 0, -.1), (3.7, 3.8, 4.4)),
            ((.95, -1.05, -.4), (3.1, 2.7, 3.6)),
            ((1.15, -2.45, -.5), (2.4, .75, 2.4)),
            ((1.65, -2.87, .23), (.8, .22, .8)),
        ))
        k.box(f"{tag} segmented pauldron", (side*arm, .6, 23), (3.35, 4.8, 2.05), jade)
        k.box(f"{tag} pauldron coral", (side*(arm+.45), -.1, 24.1), (2.05, 2.85, .35), coral)
        k.beam(f"{tag} eye stalk", (side*2.1,-2.4,31.6), (side*3.8,-3.8,33.75), .8, .8, jade)
        k.box(f"{tag} stalk eye", (side*3.8,-3.8,33.85), (1.4,1.3,1.2), coral)
        k.box(f"{tag} stalk pupil", (side*3.8,-4.48,33.86), (.55,.22,.68), shadow)
        k.beam(f"{tag} antenna", (side*.7,-3.15,31.6), (side*2.9,-5.1,35.8), .32, .36, gold)
        k.fin(f"{tag} tail fan", [(0,2.3,13.5),(side*3.8,5.2,11.8),(side*3.45,7.1,10.9),(side*.75,7.4,11.1)], jade, .6)
    for i in range(4):
        k.box(f"Dorsal shell louver {i+1}", (0,2.22+i*.13,21.6-i*2.25), (6.4-i*.4,1.05,1.35), (shadow,jade,jade,coral)[i])
    k.box("Chest chevron gold piping", (0,-2.18,19.95), (4.1,.28,.52), gold)


def pistol_shrimp(k):
    """One oversized asymmetric snap claw, smaller manipulator on opposite side."""
    garnet, deep, pink, cream, olive = "#923240", "#542A3D", "#DE5D56", "#FFD1A5", "#40525E"
    arm = _arms(k)
    k.beam("Snap claw wrist", (arm, -.0, 18.6), (arm+1.6,-3,16.1), 2.1, 2.5, garnet)
    k.box("Large snap claw heel", (arm+1.8,-3.8,16), (5.3,4.2,4.4), deep)
    k.box("Large snap claw plated palm", (arm+1.85,-4.65,16.3), (4.8,3.4,3.8), garnet)
    k.box("Snap joint hard edge", (arm+1.9,-6.35,16.1), (4.25,.45,3.55), pink)
    k.beam("Upper snap finger", (arm+3.2,-5.9,17.15), (arm+3.6,-8.85,16.8), 1.48, 1.4, pink)
    k.beam("Lower snap finger", (arm+.35,-5.8,15.4), (arm+.72,-8.24,15.75), 1.65, 1.42, garnet)
    k.box("Mandible ivory tip", (arm+3.55,-8.71,16.85), (1.2,.72,.92), cream)
    k.box("Opposite small claw palm", (-arm-.1,-2.15,14.9), (2.6,2.65,2.55), garnet)
    for i in (-1,1):
        k.beam(f"Small claw prong {i:+}", (-arm+i*.78,-2.9,15.0), (-arm+i*.45,-4.35,15.15), .75, .8, pink)
    for side in (-1,1):
        k.beam(f"Antenna root {side:+}", (side*1.2,-2.55,31.6),(side*2.4,-3.4,34.25),.32,.32,cream)
        k.beam(f"Antenna sweep {side:+}", (side*2.4,-3.4,34.25),(side*5.25,-3.95,35.35),.26,.26,pink)
        k.box(f"Open-louver shoulder {side:+}", (side*arm,.15,23.0), (3.15,4.3,1.65), garnet if side==1 else olive)
        for i in range(3):
            k.box(f"Lateral segmented flank {side:+} {i+1}", (side*(3.46-i*.15),2.04+i*.30,21-i*2.25), (1.25,2.75,1.4), (garnet,deep,pink)[i])
    k.fin("Shrimp tail fan", [(-.75,2,13),(0,6.1,10.2),(3,6.45,10),(1.45,3.85,11.6),(-2.7,5.1,10.85)], garnet, .68)
    k.box("Chest snap-mark", (1.15,-2.2,20.8), (3.7,.25,.65), cream)


def eel(k):
    """A long dark ribbon emerging from the back, with banded voltage organs."""
    coal, blue, dark, cyan, white = "#123440", "#1D576C", "#223844", "#53E0DC", "#AFEDD7"
    pts = [(0,1.87,14.1),(0,4.7,13.1),(-.5,8,12),(-2,11.65,11),(-4.45,14.70,12.05),(-7.05,16.7,13.2),(-9.55,17,14.0)]
    for i, (a,b) in enumerate(zip(pts,pts[1:])):
        w = 3.85-i*.45
        k.beam(f"Eel tail segment {i+1}", a,b,w,w*.76,coal if i%2==0 else blue)
        mz = (a[2]+b[2])*.5+w*.26
        mx,my = (a[0]+b[0])*.5,(a[1]+b[1])*.5
        k.box(f"Tail nerve stripe {i+1}", (mx,my,mz), (w*.48,1.15,.44), cyan if i%2==0 else white)
        k.fin(f"Ribbon dorsal membrane {i+1}", [(a[0],a[1],a[2]+w*.23),(b[0],b[1],b[2]+w*.23),(b[0],b[1]-.4,b[2]+w*.82),(a[0],a[1]+.45,a[2]+w*.7)], blue,.28)
    for side in (-1,1):
        for i in range(4):
            z=23.15-i*1.15
            k.box(f"Electrocyte panel {side:+} {i+1}", (side*(2.65-i*.10),-2.18,z), (1.45,.47,.66), cyan if i in (0,3) else blue)
        k.fin(f"Cheek electric barb {side:+}", [(side*3.9,-1.1,29),(side*4.85,2.6,28.2),(side*5.5,3.6,30.9),(side*3.95,1.4,31.25)], blue,.40)
        k.box(f"Temporal accent {side:+}", (side*4.11,.3,29.3), (.35,2.0,.70), cyan)
    k.fin("Head ribbon just above the crown", [(0,0,31.95),(0,4.7,32.0),(0,5.65,33.55),(0,3.25,34),(0,1.6,33.0)], dark,.7)


def starfish(k):
    """Raised five-arm regenerative crest with coral coral-grain segments."""
    coral, dark, yellow, hot, shell = "#CB5949", "#783644", "#FFD07A", "#EE8864", "#F0A479"
    for back, cy, size, cz in [(False,-2.32,3.65,19.45),(True,2.2,5.0,19.4)]:
        label="Back" if back else "Front"
        outline=[]
        for i in range(10):
            theta=tau*i/10+tau/4
            r=size if i%2==0 else size*.47
            outline.append((r*cos(theta),cy,cz+r*sin(theta)))
        # Center-fan for guaranteed triangulation of the concave silhouette.
        for i in range(10):
            k.fin(f"{label} star crest wedge {i+1}", [(0,cy,cz),outline[i],outline[(i+1)%10]], coral if i%2==0 else hot,.78 if back else .42)
        k.box(f"{label} regen crest gold center", (0,cy+(.48 if back else -.34),cz), (1.45,.35,1.45), yellow)
        for i in range(5):
            theta=tau*i/5+tau/4
            for j,r in enumerate((size*.45,size*.73)):
                k.box(f"{label} raised grain {i+1}.{j+1}", (r*cos(theta),cy+(.53 if back else -.29),cz+r*sin(theta)), (.61-j*.15,.31,.61-j*.15), yellow if j==0 else shell)
    for side in (-1,1):
        arm=_arms(k)
        k.box(f"Five-ray plated shoulder {side:+}",(side*arm,.2,22.7),(3.4,4.55,3.10),dark)
        k.box(f"Glow cuff upper {side:+}", (side*arm,-.08,16.6),(3.5 if k.slim else 4.55,4.5,1.2),coral)
        k.box(f"Glow cuff lower {side:+}", (side*arm,-.08,15.95),(3.1 if k.slim else 4.1,4.15,.40),yellow)
        for i in range(3):
            k.box(f"Shell grain brow {side:+}.{i}",(side*(1.4+i*.58),-4.12,30.7+i*.25),(.53,.27,.51),(yellow,hot,yellow)[i])


def axolotl(k):
    """Six clearly branched external gills. Keep legs and the human player head."""
    blush, warm, deep, light = "#E88EB0", "#BA537B", "#803653", "#FAD7D4"
    for side in (-1,1):
        for index,(z,dy,raise_,span) in enumerate(((29.5, -.6, 3.15, 3.65),(28.1,.25,.25,4.6),(26.8,1,-2.1,3.5))):
            start=(side*3.7,dy,z)
            end=(side*(4+span),dy+1.3,z+raise_)
            k.beam(f"Gill stem {side:+}.{index+1}",start,end,.98,.85,warm)
            for j,t in enumerate((.33,.52,.7,.86)):
                bx=start[0]+(end[0]-start[0])*t
                by=start[1]+(end[1]-start[1])*t
                bz=start[2]+(end[2]-start[2])*t
                for sign in (-1,1):
                    dt=(1-j*.10)*(1.22+(.35 if index==0 else 0))
                    k.beam(f"Gill filament {side:+}.{index+1}.{j+1}.{sign:+}",(bx,by,bz),(bx+side*.57,by-.28,bz+sign*dt),.46,.4,blush if j%2 else light)
            k.box(f"Gill base dark inset {side:+}.{index+1}",(side*4.1,dy,z),(.51,1.05,.92),deep)
        for i in range(2):
            k.box(f"Cheek speckle {side:+}.{i+1}", (side*(2.5+i*.53),-4.17,27.20+i*.60),(.46,.30,.37),warm)
        k.fin(f"Small calf membrane {side:+}", [(side*3.5,.6,6.1),(side*4.9,2.1,4.3),(side*4.4,2.75,2.1),(side*3.6,1.35,3.4)], light,.46)
    pts=[(0,1.9,13.7),(0,5.15,12.4),(0,8.2,11.45),(0,11,12.1),(-.85,13.35,12.95)]
    for i,(a,b) in enumerate(zip(pts,pts[1:])):
        w=2.7-i*.47
        k.beam(f"Axolotl tail spine {i+1}",a,b,w,w*.74,blush)
        k.fin(f"Axolotl caudal fin {i+1}",[a,b,(b[0],b[1],b[2]+3-i*.51),(a[0],a[1],a[2]+2.65-i*.49)],light,.38)
    k.box("Warm ventral accent", (0,-2.15,17.85), (4.4,.29,1.3), light)


def jellyfish(k):
    """A clear stepped circular bell and curtain-length slender trailing ribbons."""
    pale, ink, lilac, mint, glow = "#BBC8F3", "#5A4E94", "#8771C4", "#80CAD9", "#DDEEF8"
    # Hollow roof above the head, with a rim instead of obscuring the actor's face.
    k.box("Bell roof core", (0,.1,33.45), (7.75,6.15,1.05), pale)
    k.box("Bell roof cap", (0,.1,34.35), (6.15,4.8,.8), glow)
    radii=[(5.40,4.6,32.8),(6.05,5.0,31.7),(6.15,5.1,31.25)]
    for j,(rx,ry,z) in enumerate(radii):
        for i in range(8):
            a,b=tau*i/8,tau*(i+1)/8
            c1=(rx*cos(a),ry*sin(a)+.14,z)
            c2=(rx*cos(b),ry*sin(b)+.14,z)
            k.beam(f"Hydromedusa bell tier {j+1}, facet {i+1}",c1,c2,.68 if j<2 else .87,.98 if j<2 else .71,(pale,lilac,mint)[j])
    for j in range(8):
        a=tau*(j+.5)/8
        p=(6.05*cos(a),5.05*sin(a)+.14,31)
        # Leave the front of the player's face uncovered.
        if p[1] < -2.1 and abs(p[0]) < 4.65:
            continue
        points=[p,(p[0]*1.14-0.25,p[1]+.38,28-j%3*.5),(p[0]*1.12+.28,p[1]+1.15,24-j%3*.65),(p[0]*.98+.5,p[1]+1.55,21-j%3*.55)]
        for i,(a,b) in enumerate(zip(points,points[1:])):
            k.beam(f"Trailing oral ribbon {j+1}.{i+1}",a,b,.62-i*.10,.37,(lilac,mint,pale)[i])
        k.box(f"Trailing light node {j+1}", points[-1],(.55,.48,.64),glow)
    for side in (-1,1):
        k.fin(f"Shoulder membrane {side:+}",[(side*4,1.4,23.5),(side*5,4.5,22.9),(side*7.05,5.7,18.9),(side*4.1,3.25,19.65)], lilac,.46)
        k.box(f"Bioluminescent collar {side:+}", (side*2.2,-2.19,22.73),(2.4,.43,.69),mint)
    k.box("Regeneration chest lumen", (0,-2.2,20.9),(1.5,.38,1.5),glow)
    k.box("Bell darkness band", (0,3.74,31.77),(7,1.1,.68),ink)


BUILD = {
    "mantis_shrimp": mantis_shrimp, "pistol_shrimp": pistol_shrimp, "eel": eel,
    "starfish": starfish, "axolotl": axolotl, "jellyfish": jellyfish,
}
