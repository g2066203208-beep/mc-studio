package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;

/** Deterministic three-dimensional cloud architecture; every authored block is real cloud. */
final class DivineCloudHall {
    static final int RADIUS=34, HEIGHT=27, SEATS=DivineOffices.COUNT;
    static boolean oct(int x,int z,int span,int cut){
        return Math.abs(x)<=span&&Math.abs(z)<=span&&Math.abs(x)+Math.abs(z)<=2*span-cut;
    }
    static BlockPos seat(BlockPos hall,int i){
        if(i<0||i>=SEATS)throw new IllegalArgumentException("seat");
        return switch(i){
            case DivineOffices.ANGEL->hall.offset(0,2,-22);
            case DivineOffices.DRAGON->hall.offset(0,2,27);
            case DivineOffices.DEMON->hall.offset(17,2,-29); // Intentionally enclosed and never used.
            default->{
                int j=i-3;
                if(j<12)yield hall.offset(20,2,-17+j*2);
                if(j<24)yield hall.offset(-20,2,-17+(j-12)*2);
                if(j<29)yield hall.offset(-8+(j-24)*4,2,8);
                yield hall.offset(new int[]{-12,-6,6,12}[j-29],2,-22);
            }
        };
    }
    static BlockPos focus(BlockPos hall,int i){
        return i==DivineOffices.DRAGON?hall.offset(0,1,20):hall.offset(0,1,-7);
    }
    static BlockPos iconAnchor(BlockPos hall,int i){
        if(i==DivineOffices.DEMON)return null;
        var p=seat(hall,i);var toward=focus(hall,i).subtract(p);
        int dx=Math.abs(toward.getX())>Math.abs(toward.getZ())?Integer.signum(toward.getX()):0;
        int dz=dx!=0?0:Integer.signum(toward.getZ());
        for(int step=1;step<=8;step++){
            var q=p.offset(dx*step,1,dz*step);int x=q.getX()-hall.getX(),z=q.getZ()-hall.getZ();
            if(i==DivineOffices.DRAGON?dragonTable(x,z):mainTable(x,z))return q;
        }
        throw new IllegalStateException("No table in front of office "+i);
    }
    static boolean mainTable(int x,int z){
        return Math.abs(x)<=18&&Math.abs(z+7)<=12&&Math.abs(x)+Math.abs(z+7)<=25;
    }
    static boolean dragonTable(int x,int z){
        return Math.abs(x)<=6&&Math.abs(z-20)<=4&&Math.abs(x)+Math.abs(z-20)<=8;
    }
    static Set<BlockPos> build(BlockPos h){
        var out=new LinkedHashSet<BlockPos>();
        // Chamfered floating undercroft, ceremonial plinth and level walkable nave.
        for(int y=-2;y<=0;y++){
            int r=RADIUS+2*y;
            for(int z=-r;z<=r;z++)for(int x=-r;x<=r;x++)
                if(oct(x,z,r,17)&&(y==0||!oct(x,z,r-3,17)))out.add(h.offset(x,y,z));
        }
        // Low balcony parapet and elevated entablature; leave open bays between them.
        for(int z=-RADIUS;z<=RADIUS;z++)for(int x=-RADIUS;x<=RADIUS;x++){
            if(!oct(x,z,RADIUS,17)||oct(x,z,RADIUS-2,17))continue;
            for(int y:new int[]{1,11,12,13})out.add(h.offset(x,y,z));
        }
        // Ordered, symmetric chamfered piers; each pier is capped rather than over-decorated.
        for(int side=0;side<4;side++){
            for(int t:new int[]{-14,0,14})pier(out,h,side,t,31);
            for(int t:new int[]{21,-21})pier(out,h,side,t,27);
        }
        // Lofty twelve-step octagonal crown, with a central sky-light rather than colored lighting.
        for(int y=14;y<HEIGHT;y++){
            int r=RADIUS-(y-13)*2,cut=Math.max(2,(r*17)/RADIUS);
            for(int z=-r;z<=r;z++)for(int x=-r;x<=r;x++)
                if(oct(x,z,r,cut)&&!oct(x,z,r-3,cut))out.add(h.offset(x,y,z));
        }
        // Chief table and separate Dragon table on the same processional axis.
        for(int z=-12;z<=12;z++)for(int x=-18;x<=18;x++){
            if(Math.abs(x)+Math.abs(z)<=25)out.add(h.offset(x,2,z-7));
            if(Math.abs(Math.abs(x)-10)+Math.abs(Math.abs(z)-5)<=3)out.add(h.offset(x,1,z-7));
        }
        for(int z=-4;z<=4;z++)for(int x=-6;x<=6;x++){
            if(Math.abs(x)+Math.abs(z)<=8)out.add(h.offset(x,2,z+20));
            if(Math.abs(x)+Math.abs(z)<=3)out.add(h.offset(x,1,z+20));
        }
        for(int i=0;i<SEATS;i++){
            var p=seat(h,i);out.add(p.below());
            if(i==DivineOffices.DEMON){
                for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
                    out.add(p.offset(x,2,z));
                    if(Math.abs(x)==2||Math.abs(z)==2)
                        for(int y=-1;y<=1;y++)out.add(p.offset(x,y,z));
                }
                continue;
            }
            var v=p.subtract(focus(h,i));
            int x=Math.abs(v.getX())>Math.abs(v.getZ())?Integer.signum(v.getX()):0,z=x!=0?0:Integer.signum(v.getZ());
            out.add(p.offset(x,-1,z));out.add(p.offset(x,0,z));
        }
        return out;
    }
    private static void pier(Set<BlockPos> out,BlockPos h,int side,int t,int d){
        int x=switch(side){case 0->t;case 1->d;case 2->-t;default->-d;};
        int z=switch(side){case 0->-d;case 1->t;case 2->d;default->-t;};
        for(int y=1;y<=12;y++){
            int r=y<=2||y>=10?2:1;
            for(int dz=-r;dz<=r;dz++)for(int dx=-r;dx<=r;dx++)
                if(Math.abs(dx)+Math.abs(dz)<=r+1)out.add(h.offset(x+dx,y,z+dz));
        }
    }
    private DivineCloudHall(){}
}
