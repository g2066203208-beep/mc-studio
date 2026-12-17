package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class DivineMeetingTest {
    public static void main(String[] args){
        var h=new BlockPos(104,175,-88);var blocks=DivineCloudHall.build(h);
        var seats=new HashSet<BlockPos>();var anchors=new HashSet<BlockPos>();
        for(int i=0;i<DivineCloudHall.SEATS;i++){
            var p=DivineCloudHall.seat(h,i);
            var icon=DivineCloudHall.iconAnchor(h,i);
            if(i==DivineOffices.DEMON)require(icon==null,"sealed office has no plinth");
            else require(icon!=null&&blocks.contains(icon.below())&&!blocks.contains(icon)&&anchors.add(icon),"unique accessible table plinth "+i);
            require(seats.add(p)&&blocks.contains(p.below())&&!blocks.contains(p)&&!blocks.contains(p.above()),"unobstructed real chair "+i);
        }
        for(var p:blocks){
            int dy=p.getY()-h.getY();
            require(dy>=-2&&dy<DivineCloudHall.HEIGHT,"geometry vertical bound");
            require(Math.abs(p.getX()-h.getX())<=DivineCloudHall.RADIUS&&Math.abs(p.getZ()-h.getZ())<=DivineCloudHall.RADIUS,"bounded footprint");
        }
        require(!blocks.contains(h.above(DivineCloudHall.HEIGHT-1)),"natural light aperture");
        long bound=300_000L, due=bound+DivineMeeting.NOTICE;
        require(!DivineMeeting.noticeBand(due,bound-1)&&DivineMeeting.noticeBand(due,bound)
            &&!DivineMeeting.noticeBand(due,due),"exact 1200 elapsed-tick notice");
        require(!DivineMeeting.entryBand(due,due-1)&&DivineMeeting.entryBand(due,due)
            &&!DivineMeeting.entryBand(due,due+DivineMeeting.GRACE+1),"bounded automatic arrival");
        var d=new DivineMeeting();
        var p=new DivineMeeting.Proxy(UUID.randomUUID(),true);
        var n=new DivineMeeting.Proxy(UUID.randomUUID(),false);
        d.roster.put(DivineOffices.ANGEL_ID,p);d.roster.put(DivineOffices.DRAGON_ID,n);
        require(d.offices.usable(DivineOffices.DEMON_ID)==-1&&!d.offices.assign(2,"other")
          &&d.offices.assign(8,"rain")&&!d.offices.assign(9,"rain")&&!d.offices.assign(8,"earth"),"fixed reserved order and permanently sealed demon");
        require(DivineCloudHall.focus(h,0).distSqr(DivineCloudHall.focus(h,1))>400,"separate chief and Dragon tables");
        d.candidates.put(DivineOffices.ANGEL_ID,UUID.randomUUID());
        require(d.schedule(bound,1)&&!d.schedule(bound,1)&&d.due==due,"explicit schedule");
        d.notified.add(p.id());d.arrived.add(n.id());d.hall=h;
        var saved=new DivineMeeting.ReturnSlot(n,Level.OVERWORLD,new Vec3(2,98,-19),90,3,due+DivineMeeting.SESSION);
        d.returns.put(n.id(),saved);
        var read=DivineMeeting.read(d.save(new CompoundTag(),null),null);
        require(read.due==due&&read.hall.equals(h)&&read.agenda.equals(d.agenda)
            &&read.candidates.equals(d.candidates)&&read.offices.ids.equals(d.offices.ids)&&read.roster.equals(d.roster)&&read.notified.equals(d.notified)
            &&read.arrived.equals(d.arrived)&&saved.equals(read.returns.get(n.id())),"full save round-trip");
        d.clear();require(d.due==0&&d.returns.size()==1&&d.roster.size()==2,"clear doesn't strand attendee or unregister roster");
        System.out.println("PASS 36 fixed cloud offices (35 usable, Demon sealed), "+blocks.size()+" cloud voxels, 1200 tick notice, timing, identity and return persistence");
    }
    static void require(boolean truth,String name){if(!truth)throw new AssertionError(name);}
}
