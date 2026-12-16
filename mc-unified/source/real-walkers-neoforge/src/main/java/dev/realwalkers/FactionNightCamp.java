package dev.realwalkers;

import com.mojang.logging.LogUtils;
import dev.realwalkers.camp.NativeCampfirePlacement;
import dev.realwalkers.camp.NativeCampCooking;
import dev.realwalkers.camp.NightCampClock;
import dev.realwalkers.work.WorkerInventory;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Camps for generated faction roads: actual travel, supplies, prayer, meals and poses. */
@EventBusSubscriber(modid="realwalkers")
public final class FactionNightCamp {
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static final Map<UUID,Camp> camps=new HashMap<>();
    private static final String EQUIPPED="GodoneFactionCampSupplies";
    private static final String LAST_DAY="GodoneFactionCampLastDay";
    private static final class Camp {
        final ServerLevel level;final long day,began;
        final BlockPos fire;final Walker host;final List<Walker> members;
        final List<BlockPos> spots;final Map<Walker,ArmorStand> seats=new HashMap<>();
        final Set<Walker> prayer=new HashSet<>();
        final BlockPos pot;
        Display.TextDisplay bubble;
        long prayerAt=-1, nextCook, nextLine,eatAt;
        int ingredients, lines, meals, served, sleeping;
        boolean fired,usesPot,brew,vanillaFuel,done;
        long lastTick=-1;
        Camp(ServerLevel l,BlockPos fire,Walker host,List<Walker> members,List<BlockPos> spots){
            this.level=l;this.fire=fire;this.host=host;this.members=members;this.spots=spots;this.pot=fire.above();
            began=l.getGameTime();day=NightCampClock.campDay(l.getDayTime());
        }
    }
    private FactionNightCamp(){}
    static boolean ownsMotion(Walker w){return camps.containsKey(w.getUUID());}
    public record Witness(BlockPos fire,int group,int prayed,int meals,int seats,int exchanges,int asleep,boolean lit){}
    public static Witness witness(Walker host){
        var c=camps.get(host.getUUID());
        return c==null?null:new Witness(c.fire,c.members.size(),c.prayer.size(),c.meals,c.seats.size(),c.lines,c.sleeping,c.fired);
    }
    private static net.minecraft.world.SimpleContainer pack(Walker w){
        return ((WorkerInventory)(Object)w).realwalkersWorkInventory();
    }
    public static void equipTraveler(Walker w,String faction){
        var n=w.getPersistentData();if(n.getBoolean(EQUIPPED))return;
        n.putBoolean(EQUIPPED,true);
        if(w.social.faction.isEmpty())w.assignSocial(faction,"reserved");
        if(n.getString("GodoneDeity").isBlank())n.putString("GodoneDeity","godone:"+w.social.faction);
        keep(w,new ItemStack(Items.CAMPFIRE));
        if(NativeSupperPot.item()!=Items.AIR){
            keep(w,new ItemStack(NativeSupperPot.item()));
            for(var it:NativeSupperPot.RECIPE)keep(w,new ItemStack(it,2));
        }
        keep(w,new ItemStack(Items.POTATO,2));
    }
    private static void keep(Walker w,ItemStack item){
        var extra=pack(w).addItem(item);if(!extra.isEmpty())w.spawnAtLocation(extra);
    }
    private static boolean hold(Walker w, Item item){
        if(w.getMainHandItem().is(item))return true;
        if(!w.getMainHandItem().isEmpty()){keep(w,w.getMainHandItem().copy());w.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);}
        var bag=pack(w);
        for(int i=0;i<bag.getContainerSize();i++)if(bag.getItem(i).is(item)){
            w.setItemInHand(InteractionHand.MAIN_HAND,bag.removeItem(i,1));return true;
        }
        return false;
    }
    private static void stow(Walker w){
        if(w.getMainHandItem().isEmpty())return;
        var stack=w.getMainHandItem().copy();w.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);keep(w,stack);
    }
    public static boolean step(ServerLevel l,Walker w,List<BlockPos> road,int node){
        var current=camps.get(w.getUUID());if(current!=null){advance(current);return true;}
        long local=Math.floorMod(l.getDayTime(),NightCampClock.DAY);long day=NightCampClock.campDay(l.getDayTime());
        if(local<NightCampClock.DUSK||local>=15_200||w.isPassenger()||!w.isAlive()||!w.onGround()||
                !w.getPersistentData().getBoolean(EQUIPPED)||w.getPersistentData().getString("GodoneDeity").isBlank()
                ||(w.getPersistentData().contains(LAST_DAY)&&w.getPersistentData().getLong(LAST_DAY)==day)
                ||(!pack(w).hasAnyOf(Set.of(Items.CAMPFIRE))&&!w.getMainHandItem().is(Items.CAMPFIRE)))return false;
        var other=l.getEntitiesOfClass(Walker.class,w.getBoundingBox().inflate(9,2,9),n->n!=w&&n.isAlive()&&n.onGround()&&!n.isPassenger()&&
            n.getPersistentData().getBoolean(EQUIPPED)&&!ownsMotion(n)&&
            n.getPersistentData().getString("GodoneDeity").equals(w.getPersistentData().getString("GodoneDeity"))).stream()
            .min(Comparator.comparingDouble(w::distanceToSqr)).orElse(null);
        var members=other==null?List.of(w):List.of(w,other);
        var anchor=road.get(Math.clamp(node,0,road.size()-1));
        for(int radius:new int[]{10,12})for(Direction side:Direction.Plane.HORIZONTAL){
            var site=anchor.relative(side,radius);
            var spots=members.size()==1?List.of(site.relative(side,2)):
                List.of(site.relative(side,2),site.relative(side.getClockWise(),2));
            if(!clear(l,site)||spots.stream().anyMatch(p->!clear(l,p))||!l.isEmptyBlock(site.above(2))
                    ||nearRoad(road,site)||spots.stream().anyMatch(p->nearRoad(road,p))
                    ||camps.values().stream().anyMatch(c->c.level==l&&c.fire.distSqr(site)<144))continue;
            var camp=new Camp(l,site,w,members,spots);
            for(var a:members){a.getPersistentData().putLong(LAST_DAY,day);a.getNavigation().stop();camps.put(a.getUUID(),camp);}
            LOG.info("GODONE_FACTION_NIGHT_SETUP fire={} group={}",site,members.size());
            advance(camp);return true;
        }
        return false;
    }
    private static boolean nearRoad(List<BlockPos> road,BlockPos p){
        return road.stream().anyMatch(q->p.distSqr(q)<81);
    }
    private static boolean clear(ServerLevel l,BlockPos p){
        return l.hasChunkAt(p)&&l.getWorldBorder().isWithinBounds(p)&&l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())
            &&l.getBlockState(p.below()).is(Blocks.GRASS_BLOCK);
    }
    private static void advance(Camp c){
        if(c.done)return;
        var l=c.level;long now=l.getGameTime();
        if(c.lastTick==now)return;c.lastTick=now;
        long local=Math.floorMod(l.getDayTime(),NightCampClock.DAY);
        if(c.day!=NightCampClock.campDay(l.getDayTime())||local<NightCampClock.DUSK||
                c.members.stream().anyMatch(w->!w.isAlive()||w.isRemoved()||w.level()!=l)){end(c);return;}
        boolean ready=true;
        for(int i=0;i<c.members.size();i++){
            var w=c.members.get(i);var p=c.spots.get(i);
            if(c.seats.containsKey(w)||w.getPose()==Pose.SLEEPING)continue;
            var approach=w.position().subtract(Vec3.atBottomCenterOf(p));
            boolean leavesFireClear=!w.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(c.fire).inflate(.10,0,.10));
            boolean atSpot=approach.horizontalDistance()<=1.45&&Math.abs(approach.y)<1.1&&leavesFireClear&&
                 (w!=c.host||w.distanceToSqr(c.fire.getCenter())<=8.6);
            if(!atSpot){
                ready=false;
                if(now-c.began>700&&!c.fired){end(c);return;}
                var nav=w.getNavigation();
                if(nav.isDone()||(!leavesFireClear && now%12==0)){
                    var path=nav.createPath(p,0);
                    if(path!=null&&path.canReach())nav.moveTo(path,.84);
                    if(Boolean.getBoolean("godone.qa.factionNight")&&now%40==0)
                        LOG.info("GODONE_FACTION_NIGHT_APPROACH actor={} actual={} target={} canReach={} away={}",w.getUUID(),w.position(),p,path!=null&&path.canReach(),approach.horizontalDistance());
                }
            }else w.getNavigation().stop();
        }
        if(!ready)return;
        if(!c.fired){
            if(!hold(c.host,Items.CAMPFIRE)||(now-c.began>770)){end(c);return;}
            if(c.nextCook==0){c.nextCook=now+15;return;}
            if(now<c.nextCook)return;
            c.fired=NativeCampfirePlacement.place(l,c.host,InteractionHand.MAIN_HAND,c.fire,Direction.NORTH);
            c.nextCook=0;
            if(c.fired)LOG.info("GODONE_FACTION_NIGHT_FIRE held_and_placed {}",c.fire);
            else if(Boolean.getBoolean("godone.qa.factionNight"))LOG.info("GODONE_FACTION_NIGHT_FIRE_RETRY at={} host={} block={}",c.fire,c.host.position(),l.getBlockState(c.fire));
            return;
        }
        if(local<NightCampClock.NIGHT)return;
        if(c.prayer.size()!=c.members.size()){
            if(c.prayerAt<0){c.prayerAt=now;for(var w:c.members)w.setShiftKeyDown(true);return;}
            if(now-c.prayerAt<50)return;
            for(var w:c.members){
                w.setShiftKeyDown(false);
                if(!c.prayer.contains(w)&&RoadPrayerWard.start(l,w)){c.prayer.add(w);
                    LOG.info("GODONE_FACTION_NIGHT_PRAYER at={} deity={}",w.position(),w.getPersistentData().getString("GodoneDeity"));}
            }
            if(c.prayer.size()!=c.members.size()){if(now-c.prayerAt>150)end(c);return;}
            c.nextCook=now+18;
        }
        if(local>=NightCampClock.BEDTIME){
            if(c.sleeping==0){
                clearBubble(c);
                for(var w:c.members){
                    if(c.seats.containsKey(w)){w.stopRiding();c.seats.remove(w).discard();}
                    w.getNavigation().stop();w.setPose(Pose.SLEEPING);
                    if(w.getPose()==Pose.SLEEPING)c.sleeping++;
                }
                LOG.info("GODONE_FACTION_NIGHT_SLEEP count={} time={}",c.sleeping,local);
            }
            return;
        }
        if(c.meals<c.members.size()&&(c.usesPot||c.meals==0)){
            if(!c.host.isUsingItem())cook(c,now);
            if(c.meals==0)return;
        }
        for(int i=0;i<c.members.size();i++)if(!c.seats.containsKey(c.members.get(i)))sit(c,c.members.get(i),i);
        while(c.served<c.members.size()&&c.served<c.meals){
            var w=c.members.get(c.served++);
            if(hold(w,c.usesPot?Items.MUSHROOM_STEW:Items.BAKED_POTATO)){w.startUsingItem(InteractionHand.MAIN_HAND);c.eatAt=now;}
        }
        if(c.nextLine==0)c.nextLine=now+55;
        if(now>=c.nextLine&&c.members.size()>1&&c.lines<4){
            var speaker=c.members.get(c.lines%2);var listener=c.members.get(1-c.lines%2);
            String[] lines={"火够暖。你那边还好吧？","好。吃完了就歇一会儿。","明早再赶路。","嗯，我把碗收起来。"};
            speaker.getLookControl().setLookAt(listener,20,15);listener.getLookControl().setLookAt(speaker,20,15);
            show(c,speaker,lines[c.lines]);c.lines++;c.nextLine=now+65;
            LOG.info("GODONE_FACTION_NIGHT_TALK exchange={} actor={}",c.lines,speaker.getUUID());
        }else if(c.lines>=4&&now>=c.nextLine)clearBubble(c);
    }
    private static void cook(Camp c,long now){
        var l=c.level;var w=c.host;if(now<c.nextCook)return;
        if(!c.brew&&NativeSupperPot.item()!=Items.AIR&&l.getRecipeManager().byKey(NativeSupperPot.MUSHROOM).isPresent()){
            if(hold(w,NativeSupperPot.item())&&NativeSupperPot.place(l,w,c.pot)){
                c.usesPot=true;LOG.info("GODONE_FACTION_NIGHT_POT pos={}",c.pot);
            }
            c.brew=true;c.nextCook=now+18;return;
        }
        if(c.usesPot){
            int targets=c.members.size()*3;
            if(c.ingredients<targets){
                int next=c.ingredients%3;
                if(hold(w,NativeSupperPot.RECIPE.get(next))&&NativeSupperPot.add(l,w,c.pot,next)){
                    c.ingredients++;LOG.info("GODONE_FACTION_NIGHT_ADD ingredient={}",NativeSupperPot.RECIPE.get(next));
                }
                c.nextCook=now+15;
            }
            var stew=NativeSupperPot.serve(l,w,c.pot);
            if(!stew.isEmpty()){
                var recipient=c.members.get(c.meals%c.members.size());keep(recipient,stew);c.meals++;
                LOG.info("GODONE_FACTION_NIGHT_MEAL native_pot={} recipient={}",c.pot,recipient.getUUID());
            }
        }else{
            if(!c.vanillaFuel&&hold(w,Items.POTATO)){
                c.vanillaFuel=NativeCampCooking.tryCook(l,w,InteractionHand.MAIN_HAND,c.fire,
                    ()->NativeCampfirePlacement.owns(l,w,c.fire))==NativeCampCooking.Result.STARTED;
            }
            for(var e:l.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(c.fire).inflate(1),
                    item->item.getItem().is(Items.BAKED_POTATO))){
                keep(w,e.getItem().copy());e.discard();c.meals++;break;
            }
            c.nextCook=now+10;
        }
    }
    private static void sit(Camp c,Walker w,int index){
        if(w.isPassenger())return;
        var feet=c.spots.get(index);
        var seat=new ArmorStand(c.level,feet.getX()+.5,feet.getY()+.13,feet.getZ()+.5);
        var flags=new CompoundTag();flags.putBoolean("Marker",true);flags.putBoolean("Invisible",true);
        flags.putBoolean("NoGravity",true);flags.putBoolean("Invulnerable",true);seat.load(flags);
        seat.setPos(feet.getX()+.5,feet.getY()+.16,feet.getZ()+.5);
        seat.addTag("godone_ephemeral_camp_seat");
        var d=c.fire.getCenter().subtract(seat.position());float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        seat.setYRot(yaw);w.setYRot(yaw);w.setYBodyRot(yaw);w.setYHeadRot(yaw);
        if(c.level.addFreshEntity(seat)&&w.startRiding(seat,true)){c.seats.put(w,seat);LOG.info("GODONE_FACTION_NIGHT_SIT actor={}",w.getUUID());}
        else seat.discard();
    }
    private static void clearBubble(Camp c){if(c.bubble!=null){c.bubble.discard();c.bubble=null;}}
    private static void show(Camp c,Walker w,String line){
        clearBubble(c);
        var text=EntityType.TEXT_DISPLAY.create(c.level);if(text==null)return;
        var tag=new CompoundTag();
        tag.putString("text",Component.Serializer.toJson(Component.literal(line),c.level.registryAccess()));
        tag.putString("billboard","center");tag.putInt("background",0xce202129);
        tag.putBoolean("shadow",true);tag.putInt("line_width",135);tag.putFloat("view_range",.85f);
        text.load(tag);text.setPos(w.getX(),w.getY()+2.27,w.getZ());text.addTag("godone_ephemeral_camp_seat");
        if(c.level.addFreshEntity(text))c.bubble=text;
    }
    private static void end(Camp c){
        if(c.done)return;c.done=true;clearBubble(c);
        for(var w:c.members){camps.remove(w.getUUID(),c);RoadPrayerWard.stop(w);w.setShiftKeyDown(false);
            if(c.seats.containsKey(w)){w.stopRiding();c.seats.remove(w).discard();}
            if(w.getPose()==Pose.SLEEPING&&w.getSleepingPos().isEmpty())w.setPose(Pose.STANDING);
            stow(w);w.getNavigation().stop();}
        if(c.usesPot&&NativeSupperPot.pack(c.level,c.host,c.pot))keep(c.host,new ItemStack(NativeSupperPot.item()));
        if(NativeCampfirePlacement.finish(c.level,c.host,c.fire)&&!c.usesPot
                && c.level.removeBlock(c.fire,false))keep(c.host,new ItemStack(Items.CAMPFIRE));
        else if(c.usesPot&&c.level.isEmptyBlock(c.pot)&&NativeCampfirePlacement.owns(c.level,c.host,c.fire)
                &&c.level.removeBlock(c.fire,false))keep(c.host,new ItemStack(Items.CAMPFIRE));
        LOG.info("GODONE_FACTION_NIGHT_DAWN fire={}",c.fire);
    }
    @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
        if(e.getServer().getTickCount()%5!=0)return;
        for(var camp:new HashSet<>(camps.values()))if(camp.level.getServer()==e.getServer())advance(camp);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        for(var camp:new HashSet<>(camps.values()))if(camp.level.getServer()==e.getServer())end(camp);
    }
}
