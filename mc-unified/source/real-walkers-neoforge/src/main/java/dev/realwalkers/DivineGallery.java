package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;

/** Expanded, native cloud council hall. Parliamentary sight lines, not a copy of a real chamber. */
final class DivineGallery {
    static final int FIRST_AUDIENCE_RANK=7, SPEAKER_RANKS=6;
    static final int SIDES=4,TIERS=5,PER_TIER=16,CAPACITY=SIDES*TIERS*PER_TIER;
    static final int RADIUS=56,HEIGHT=40;
    private static final int FIRST=34,PITCH=3;
    private static final int[] TANGENTS={-24,-21,-18,-15,-12,-9,-6,-3,3,6,9,12,15,18,21,24};
    private DivineGallery(){}
    static BlockPos local(BlockPos h,int side,int t,int d,int y){
        return switch(side){
            case 0->h.offset(t,y,-d);
            case 1->h.offset(d,y,t);
            case 2->h.offset(-t,y,d);
            case 3->h.offset(-d,y,-t);
            default->throw new IllegalArgumentException("invalid gallery side");
        };
    }
    static BlockPos seat(BlockPos h,int number){
        if(number<0||number>=CAPACITY)throw new IllegalArgumentException("invalid gallery seat");
        int side=number/(TIERS*PER_TIER),tier=number/PER_TIER%TIERS;
        return local(h,side,TANGENTS[number%PER_TIER],FIRST+PITCH*tier,5+tier);
    }
    static BlockPos focus(BlockPos h,int number){
        if(number<0||number>=CAPACITY)throw new IllegalArgumentException("invalid gallery seat");
        return h.offset(0,2,-4);
    }
    // Six genuine ranked seats. The old demon chamber is not part of the new chamber.
    private static final int[] MAIN_VISIBLE={0,1,3,6,24,15};
    static boolean isSpeakerOffice(int office){return office>=0&&office<SPEAKER_RANKS;}
    static boolean mainSourceSeat(int oldIndex){return Arrays.stream(MAIN_VISIBLE).anyMatch(i->i==oldIndex);}
    static int mainSourceForOffice(int office){
        return isSpeakerOffice(office)?MAIN_VISIBLE[office]:-1;
    }
    static BlockPos mainSeat(BlockPos h,int office){
        int i=mainSourceForOffice(office);return i<0?null:DivineCloudHall.seat(h,i);
    }
    static BlockPos mainIcon(BlockPos h,int office){
        int i=mainSourceForOffice(office);return i<0?null:DivineCloudHall.iconAnchor(h,i);
    }
    static int geometrySlot(int deityRank){
        // God rank uses 1-based notation. Ranks 7+ sit close first, alternating cardinal sides.
        int i=deityRank-FIRST_AUDIENCE_RANK;
        if(i<0||i>=CAPACITY)return -1;
        return i%SIDES*(TIERS*PER_TIER)+i/SIDES;
    }
    static Set<BlockPos> build(BlockPos h){
        var out=new LinkedHashSet<BlockPos>();
        // Retain the two genuine table footprints and six reachable main chair positions.
        // Keep only old furnishings in the interior; old columns/sill/roof must not bisect new sight lines.
        for(int z=-12;z<=12;z++)for(int x=-18;x<=18;x++){
            if(DivineCloudHall.mainTable(x,z-7))out.add(h.offset(x,2,z-7));
            if(Math.abs(Math.abs(x)-10)+Math.abs(Math.abs(z)-5)<=3)out.add(h.offset(x,1,z-7));
        }
        for(int z=-4;z<=4;z++)for(int x=-6;x<=6;x++){
            if(DivineCloudHall.dragonTable(x,z+20))out.add(h.offset(x,2,z+20));
            if(Math.abs(x)+Math.abs(z)<=3)out.add(h.offset(x,1,z+20));
        }
        for(int i:MAIN_VISIBLE){
            var p=DivineCloudHall.seat(h,i);out.add(p.below());
            var v=p.subtract(DivineCloudHall.focus(h,i));
            int x=Math.abs(v.getX())>Math.abs(v.getZ())?Integer.signum(v.getX()):0,z=x!=0?0:Integer.signum(v.getZ());
            out.add(p.offset(x,-1,z));out.add(p.offset(x,0,z));
        }
        // Solid floor is walkable between the old office layout and all gallery entrances.
        for(int y=-3;y<=0;y++){
            int r=RADIUS+2*y;
            for(int z=-r;z<=r;z++)for(int x=-r;x<=r;x++)
                if(DivineCloudHall.oct(x,z,r,23)&&(y==0||!DivineCloudHall.oct(x,z,r-2,23)))out.add(h.offset(x,y,z));
        }
        for(int side=0;side<SIDES;side++){
            // Five gently elevated seating rows and broad stair aisles down to the sunken council floor.
            for(int d=30;d<=51;d++)for(int t=-27;t<=27;t++){
                int bench=Math.clamp((d-FIRST)/PITCH,0,TIERS-1);
                if(d<FIRST)bench=0;
                int floor=4+bench;
                if(d<34)floor=Math.min(floor,d-29);
                out.add(local(h,side,t,d,floor));
                if(d==30||d==51||Math.abs(t)==27||Math.abs(t)==2||d>=FIRST&&(d-FIRST)%PITCH==0)
                    for(int y=1;y<floor;y++)out.add(local(h,side,t,d,y));
            }
            // Low simple backs integrated into each row. The inner aisle stays completely open.
            for(int t=0;t<TIERS;t++)for(int x:TANGENTS)
                out.add(local(h,side,x,FIRST+PITCH*t+1,5+t));
            for(int t:new int[]{-27,0,27})column(out,h,side,t,54);
            for(int t:new int[]{-32,32})column(out,h,side,t,49);
        }
        // Luminous sky aperture. No gold or substitute stones; all authored blocks are native clouds.
        for(int y=21;y<HEIGHT;y++){
            int r=RADIUS-(y-21)*2,cut=Math.max(7,r*23/RADIUS);
            for(int z=-r;z<=r;z++)for(int x=-r;x<=r;x++)
                if(DivineCloudHall.oct(x,z,r,cut)&&!DivineCloudHall.oct(x,z,r-3,cut))out.add(h.offset(x,y,z));
        }
        for(int z=-RADIUS;z<=RADIUS;z++)for(int x=-RADIUS;x<=RADIUS;x++){
            if(!DivineCloudHall.oct(x,z,RADIUS,23)||DivineCloudHall.oct(x,z,RADIUS-2,23))continue;
            for(int y:new int[]{1,19,20})out.add(h.offset(x,y,z));
        }
        return out;
    }
    private static void column(Set<BlockPos> out,BlockPos h,int side,int t,int d){
        for(int y=1;y<=20;y++){
            int r=y<=2||y>=18?2:1;
            for(int dz=-r;dz<=r;dz++)for(int dx=-r;dx<=r;dx++)
                if(Math.abs(dx)+Math.abs(dz)<=r+1)out.add(local(h,side,t+dx,d+dz,y));
        }
    }
    static Set<BlockPos> replacedObsoleteCloud(BlockPos h){
        var obsolete=new LinkedHashSet<>(DivineCloudHall.build(h));
        obsolete.removeAll(build(h));
        return obsolete;
    }
}
