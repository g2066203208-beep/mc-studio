package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import dev.realwalkers.worldgen.CityFirstGenerator;

/** Existing residents/travelers can visit, without spawning substitutes or claiming new residents. */
public final class InnVisits {
    private static final String MEAL="GodoneInnMeal", DONE="GodoneInnMealDay", LODGING="GodoneInnLodging";
    private InnVisits(){}
    public static boolean localLunch(ServerLevel l,Walker w,String town,boolean midday){
        var mem=w.getPersistentData();
        long day=Math.floorDiv(l.getDayTime(),24000)+1;
        if(!midday){
            if(mem.contains(MEAL))mem.remove(MEAL);
            return false;
        }
        if(mem.getLong(DONE)==day||w.isSleeping()||w.isLawfullyRestrained())return false;
        var inn=InnService.site(l,town);
        if(inn==null||!inn.door().closerToCenterThan(w.position(),28))return false;
        var visit=mem.getCompound(MEAL);
        if(!mem.contains(MEAL)){
            if(!w.getMainHandItem().isEmpty()||w.isUsingItem())return false;
            int table=Math.floorMod(w.getUUID().hashCode(),inn.tables().size());
            var t=inn.tables().get(table);
            if(!CityPatrols.walkable(l,t.standing())||!InnService.tableVacant(l,town,t))return false;
            visit.putInt("Table",table);visit.putLong("Until",l.getGameTime()+660);mem.put(MEAL,visit);
        }
        var t=inn.tables().get(Math.clamp(visit.getInt("Table"),0,inn.tables().size()-1));
        if(l.getGameTime()>visit.getLong("Until")){
            InnService.removeWaiting(l,town,w.getUUID());mem.remove(MEAL);mem.putLong(DONE,day);return false;
        }
        if(w.isUsingItem())return true;
        if(!w.reached(t.standing())){walk(l,town,w,t.standing());return true;}
        w.getNavigation().stop();
        if(visit.getBoolean("Picked")){
            mem.remove(MEAL);mem.putLong(DONE,day);
            System.out.println("GODONE_INN_LUNCH resident="+w.getUUID()+" table="+t.number());return true;
        }
        if(!visit.getBoolean("Ordered")){
            if(!InnService.tableVacant(l,town,t)||!InnService.queue(l,town,inn,t,0,w.getUUID())){
                mem.remove(MEAL);mem.putLong(DONE,day);return false;
            }
            visit.putBoolean("Ordered",true);return true;
        }
        if(l.getBlockEntity(t.tray()) instanceof BarrelBlockEntity box&&w.getMainHandItem().isEmpty()){
            for(int i=0;i<box.getContainerSize();i++)if(box.getItem(i).is(net.minecraft.world.item.Items.BAKED_POTATO)){
                w.setItemInHand(InteractionHand.MAIN_HAND,box.removeItem(i,1));box.setChanged();
                w.startUsingItem(InteractionHand.MAIN_HAND);visit.putBoolean("Picked",true);break;
            }
        }
        return true;
    }

    /** Stop foot travelers already passing the inn. Their original road trip resumes next morning. */
    static boolean roadOvernight(ServerLevel l,Walker w){
        var mem=w.getPersistentData();
        int hour=(int)Math.floorMod(l.getDayTime(),24000L);
        if(!mem.contains(LODGING)){
            if(hour<12200||hour>=14500||w.isPassenger()||w.isLawfullyRestrained()||
               (!mem.getString(RoadTravelers.MODE).equals("foot")&&!SpringVisitors.ownsMotion(w))||w.getTarget()!=null)return false;
            String town=WantedWarrants.location(l,w.blockPosition());
            var inn=InnService.site(l,town);
            if(inn==null||!inn.door().closerToCenterThan(w.position(),22))return false;
            for(var bed:inn.beds())if(free(l,w,bed)){
                var tag=new CompoundTag();tag.putLong("Bed",bed.asLong());tag.putString("Town",town);
                tag.putLong("Deadline",l.getGameTime()+1100L);tag.putLong("Street",w.blockPosition().asLong());
                tag.putLong("Day",Math.floorDiv(l.getDayTime(),24000L));mem.put(LODGING,tag);
                w.getNavigation().stop();break;
            }
        }
        if(!mem.contains(LODGING))return false;
        var stay=mem.getCompound(LODGING);
        if(!w.isAlive()||w.isLawfullyRestrained()){
            if(w.isSleeping())w.stopSleeping();mem.remove(LODGING);w.getNavigation().stop();return false;
        }
        long now=l.getGameTime();
        boolean morning=stay.contains("Day")?Math.floorDiv(l.getDayTime(),24000L)>stay.getLong("Day"):hour<1100;
        if(!stay.getBoolean("Leaving")&&(morning||!w.isSleeping()&&now>stay.getLong("Deadline"))){
            if(w.isSleeping())w.stopSleeping();
            w.getNavigation().stop();stay.putBoolean("Leaving",true);stay.putLong("ExitUntil",now+950L);
        }
        if(stay.getBoolean("Leaving")){
            var inn=InnService.site(l,stay.getString("Town"));
            if(inn==null||now>stay.getLong("ExitUntil")){
                mem.remove(LODGING);w.getNavigation().stop();return false;
            }
            BlockPos street=stay.contains("Street")?BlockPos.of(stay.getLong("Street")):null;
            if(street==null||!CityPatrols.walkable(l,street)){
                var state=l.getBlockState(inn.door());
                if(!(state.getBlock() instanceof DoorBlock))return true;
                street=inn.door().relative(state.getValue(DoorBlock.FACING),2);
            }
            if(w.reached(street)){
                mem.remove(LODGING);w.getNavigation().stop();
                System.out.println("GODONE_INN_GUEST_CHECKED_OUT trip="+mem.getString(RoadTravelers.TRIP)+" street="+street);
                return false;
            }
            var checkpoints=guestRoute(l,stay);
            if(!checkpoints.isEmpty()&&followRoute(l,w,stay,checkpoints,true))return true;
            openNear(l,w,inn.door());walk(l,stay.getString("Town"),w,street);return true;
        }
        if(w.isSleeping())return true;
        var bed=BlockPos.of(stay.getLong("Bed"));
        if(!free(l,w,bed)){mem.remove(LODGING);return false;}
        var checkpoints=guestRoute(l,stay);
        if(!checkpoints.isEmpty()&&followRoute(l,w,stay,checkpoints,false))return true;
        var state=l.getBlockState(bed);
        for(var s:List.of(bed.relative(state.getValue(BedBlock.FACING).getClockWise()),bed.relative(state.getValue(BedBlock.FACING).getCounterClockWise()),
                          bed.relative(state.getValue(BedBlock.FACING)))){
            if(!CityPatrols.walkable(l,s))continue;
            if(w.reached(s)){
                w.getNavigation().stop();w.startSleeping(bed);
                System.out.println("GODONE_INN_GUEST_SLEPT visitor="+w.getUUID()+" trip="+mem.getString(RoadTravelers.TRIP)+" bed="+bed);return true;
            }
            if(walk(l,stay.getString("Town"),w,s))break;
        }
        return true;
    }
    private static List<BlockPos> guestRoute(ServerLevel l,CompoundTag stay){
        return l.getChunkSource().getGenerator() instanceof CityFirstGenerator g
            ?g.innGuestRoute(l.getSeed(),stay.getString("Town"),BlockPos.of(stay.getLong("Bed"))):List.of();
    }
    private static void openNear(ServerLevel l,Walker w,BlockPos pos){
        if(!pos.closerToCenterThan(w.position(),2.7)||!l.hasChunkAt(pos))return;
        var state=l.getBlockState(pos);
        if(state.getBlock() instanceof DoorBlock d&&state.is(Blocks.SPRUCE_DOOR)&&!state.getValue(DoorBlock.OPEN))
            d.setOpen(w,l,state,pos,true);
    }
    private static boolean followRoute(ServerLevel l,Walker w,CompoundTag stay,List<BlockPos> route,boolean leaving){
        var inn=InnService.site(l,stay.getString("Town"));if(inn==null)return false;
        String key=leaving?"ReturnStep":"EntryStep";
        int i=stay.getInt(key);
        if(leaving&&i==0&&!stay.contains("ReturnStep")){
            // A guest who timed out halfway in only reverses the portions actually reached.
            i=Math.max(0,route.size()-stay.getInt("EntryStep"));
        }
        while(i<route.size()&&w.reached(route.get(leaving?route.size()-1-i:i)))i++;
        stay.putInt(key,i);
        if(i>=route.size())return false;
        int j=leaving?route.size()-1-i:i;
        var p=route.get(j);
        openNear(l,w,inn.door());
        if(j>=3){
            var a=route.get(3);var b=route.get(4);
            openNear(l,w,new BlockPos((a.getX()+b.getX())>>1,a.getY(),(a.getZ()+b.getZ())>>1));
        }
        walk(l,stay.getString("Town"),w,p);
        return true;
    }
    private static boolean free(ServerLevel l,Walker w,BlockPos bed){
        if(!l.hasChunkAt(bed)||!(l.getBlockState(bed).getBlock() instanceof BedBlock)||
           l.getBlockState(bed).getValue(BedBlock.OCCUPIED))return false;
        return l.getEntitiesOfClass(Walker.class,w.getBoundingBox().inflate(32),
            other->other!=w&&other.getPersistentData().contains(LODGING)&&
                other.getPersistentData().getCompound(LODGING).getLong("Bed")==bed.asLong()).isEmpty();
    }
    static boolean walk(ServerLevel l,String town,Walker w,BlockPos goal){
        var n=w.getNavigation();
        if(n instanceof GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
        var path=n.getPath();
        if(path!=null&&!path.isDone()&&path.getNextEntityPos(w).distanceToSqr(w.position())<6.25){
            var p=path.getNextNodePos();var s=l.getBlockState(p);
            if(s.getBlock() instanceof DoorBlock d&&s.is(Blocks.SPRUCE_DOOR))d.setOpen(w,l,s,p,true);
        }
        return CivicCell.route(l,town,w,goal,.85);
    }
}
