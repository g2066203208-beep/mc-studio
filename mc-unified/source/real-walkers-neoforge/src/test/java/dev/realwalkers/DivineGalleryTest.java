package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;

public final class DivineGalleryTest {
    static void need(boolean ok,String check){if(!ok)throw new AssertionError(check);}
    public static void main(String[] args){
        var a=new BlockPos(-321,175,187);
        var b=DivineGallery.build(a);var obsolete=DivineGallery.replacedObsoleteCloud(a);
        need(!obsolete.isEmpty()&&obsolete.stream().noneMatch(b::contains),"old roof/sill are genuine old voxels only");
        var physical=new HashSet<BlockPos>();
        var seatOrder=new HashSet<Integer>();
        for(int rank=7;rank<327;rank++){
            int i=DivineGallery.geometrySlot(rank);need(seatOrder.add(i),"rank unique");
            var p=DivineGallery.seat(a,i);need(physical.add(p),"each gallery seat unique");
            need(b.contains(p.below()),"seat support "+i);
            need(!b.contains(p)&&!b.contains(p.above()),"headroom "+i);
            var focus=DivineGallery.focus(a,i);
            // sight line from sitter high enough above rows, passes through naturally open central space
            double x=p.getX()+.5,z=p.getZ()+.5,y=p.getY()+1.3;
            for(double t=.03;t<.79;t+=.015){
                var q=BlockPos.containing(x+(focus.getX()+.5-x)*t,y+(focus.getY()+1.3-y)*t,z+(focus.getZ()+.5-z)*t);
                need(!b.contains(q),"sightline "+i+" at "+q);
            }
        }
        need(physical.size()==320&&DivineGallery.geometrySlot(6)<0&&DivineGallery.geometrySlot(327)<0,"capacity exactly 320");
        int active=0,visible=0;
        for(int i=0;i<36;i++){
            var p=DivineCloudHall.seat(a,i);
            if(DivineGallery.mainSourceSeat(i)){
                visible++;need(b.contains(p.below())&&!b.contains(p)&&!b.contains(p.above()),"six visible main chair positions");
            }else if(i!=DivineOffices.DEMON)need(!b.contains(p.below()),"no vacated old chair "+i);
            if(DivineGallery.isSpeakerOffice(i)){
                active++;var pos=DivineGallery.mainSeat(a,i);var icon=DivineGallery.mainIcon(a,i);
                need(pos!=null&&b.contains(pos.below())&&icon!=null&&b.contains(icon.below())&&!b.contains(icon),"real speaker body and icon");
            }
        }
        need(visible==6&&active==6&&DivineGallery.mainSeat(a,2)!=null,"ranks one through six genuinely usable; dead Demon has no geometry");
        var tomb=DivineCloudHall.seat(a,DivineOffices.DEMON);
        need(!b.contains(tomb)&&!b.contains(tomb.above())&&!b.contains(tomb.above(2)),"old demon chamber gone");
        for(var p:b)need(Math.abs(p.getX()-a.getX())<=56&&Math.abs(p.getZ()-a.getZ())<=56&&p.getY()<a.getY()+40,"bounded expanded shell");
        System.out.println("DIVINE_GALLERY_PASS seats="+physical.size()+" cloud="+b.size()+" obsolete="+obsolete.size());
    }
}
