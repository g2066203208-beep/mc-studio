package dev.realwalkers.city;

import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.*;

/** Explicit Godone HORSE_RIDE provider. Native vanilla Horse + native NPC passenger. */
@EventBusSubscriber(modid="aeroprobe")
public final class FlatHorseTraffic {
    public static final String FLAG="godone.flatHorseRide";
    public static final FlatRoadTrafficIntent.Mode MODE=FlatRoadTrafficIntent.Mode.HORSE_RIDE;
    private static final String LINK="GodoneRoadHorseRider", DIR="GodoneRoadHorseDirection";
    private static final UUID QA_SESSION=UUID.randomUUID();
    private static final String QA_LINK="GodoneHorseQaSession";
    private static final String RIDER="GodoneRoadHorseMount", ARRIVED="GodoneRoadHorseArrived";
    public record MountedTrip(UUID trip,Horse horse,FlatRoadPedestrian rider){}
    public enum Reason { ACCEPTED, DISABLED, NO_LOADED_DEPARTURE, LOCAL_BUDGET, DUPLICATE, MOUNT_FAILED }
    public record Admission(Reason reason,MountedTrip trip){}
    private record Road(ServerLevel level,int floor,int north,int south){}
    private static Road road;
    private static final Set<Horse> hooked=Collections.newSetFromMap(new WeakHashMap<>());
    private FlatHorseTraffic(){}
    public static boolean enabled(ServerLevel level){return road!=null&&road.level()==level;}
    private static boolean sameMount(Horse h){
        return h.getPersistentData().hasUUID(LINK)&&h.getFirstPassenger() instanceof FlatRoadPedestrian p&&
            p.getUUID().equals(h.getPersistentData().getUUID(LINK))&&p.getPersistentData().hasUUID(RIDER)&&
            p.getPersistentData().getUUID(RIDER).equals(h.getUUID())&&p.getVehicle()==h&&p.isAlive();
    }
    public static boolean ownsMotion(FlatRoadPedestrian p){
        return p!=null&&p.getVehicle() instanceof Horse horse&&sameMount(horse);
    }

    @SubscribeEvent public static void start(ServerStartedEvent event){
        road=null;hooked.clear();
        if(!Boolean.getBoolean(FLAG))return;
        var server=event.getServer();var l=server.overworld();
        if(server.isDedicatedServer()||!(l.getChunkSource().getGenerator() instanceof FlatLevelSource flat))return;
        try{
            var expected=java.nio.file.Path.of("saves","AeronauticsDev").toAbsolutePath().normalize();
            var world=server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            if(!world.equals(expected)||!world.toRealPath().equals(expected))return;
            var data=world.resolve("data");
            var route=Files.readAllLines(data.resolve("godone-flat-trade-road-v1.tsv"));
            var villages=Files.readAllLines(data.resolve("godone-flat-villages-v1.tsv"));
            if(route.size()!=2||villages.size()!=3)return;
            var verified=route.get(1).split("\t");var a=villages.get(1).split("\t");var b=villages.get(2).split("\t");
            int floor=l.getMinBuildHeight()+flat.settings().getLayers().size()-1;
            int south=Integer.parseInt(a[5]),north=Integer.parseInt(b[5]);
            if(!a[0].equals("qicheng")||!b[0].equals("mechanical")||south-north!=Integer.parseInt(verified[0])||
               floor+1!=Integer.parseInt(a[3])||floor+1!=Integer.parseInt(b[3])||
               Integer.parseInt(verified[3])<9||Integer.parseInt(verified[6])<50000)return;
            road=new Road(l,floor,north,south);
            LogUtils.getLogger().info("GODONE_HORSE_RIDE_PROVIDER armed=true generation=false native_horse=true qualified_for_scheduler=false");
        }catch(Exception e){LogUtils.getLogger().warn("GODONE_HORSE_RIDE_REFUSED missing verified current road",e);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent ignored){road=null;hooked.clear();}
    @SubscribeEvent public static void joined(EntityJoinLevelEvent event){
        if(!(event.getLevel() instanceof ServerLevel))return;
        var entity=event.getEntity();var tag=entity.getPersistentData();
        if(tag.hasUUID(QA_LINK)&&!tag.getUUID(QA_LINK).equals(QA_SESSION)){
            // Only stale marked proof entities; retained live workers and wildlife remain untouched.
            event.setCanceled(true);return;
        }
        if(entity instanceof Horse horse&&tag.hasUUID(LINK))attach(horse);
    }
    private static void attach(Horse horse){if(hooked.add(horse))horse.goalSelector.addGoal(0,new Navigate(horse));}

    /**
     * Optional scheduler entry. The caller owns repeating dispatch; a persistent trip key may be accepted only once.
     * No teleport after initial spawn and no tickets/chunk generation.
     */
    public static Admission dispatch(ServerLevel level,UUID trip,int roadZ,int direction){
        return dispatch(level,trip,roadZ,direction,false);
    }
    /** Native QA uses the same spawn/mount/navigate path and never books a persistent trip. */
    public static Admission dispatchProof(ServerLevel level,UUID trip,int roadZ,int direction){
        if(!System.getProperty("godone.horseRide.proof.dir","").matches("/tmp/[A-Za-z0-9._-]+"))
            return new Admission(Reason.DISABLED,null);
        return dispatch(level,trip,roadZ,direction,true);
    }
    private static Admission dispatch(ServerLevel level,UUID trip,int roadZ,int direction,boolean qa){
        var r=road;
        if(r==null||r.level()!=level||!level.getServer().isSameThread()||trip==null||(direction!=-1&&direction!=1))
            return new Admission(Reason.DISABLED,null);
        int x=FlatHorseLane.x(roadZ,direction);
        if(roadZ<=r.north()+15||roadZ>=r.south()-15||!strip(r,x,roadZ)||
           !strip(r,FlatHorseLane.x(roadZ+direction*5,direction),roadZ+direction*5)||
           level.players().stream().noneMatch(p->p.isAlive()&&p.distanceToSqr(x+.5,r.floor()+1,roadZ+.5)<=48*48))
            return new Admission(Reason.NO_LOADED_DEPARTURE,null);
        var limits=new AABB(x-10,r.floor()-2,roadZ-17,x+11,r.floor()+6,roadZ+18);
        if(!level.getEntitiesOfClass(Horse.class,limits,h->h.getPersistentData().hasUUID(LINK)).isEmpty()||
           level.getEntitiesOfClass(LivingEntity.class,new AABB(x-1,r.floor()+1,roadZ-2,x+2,r.floor()+5,roadZ+3)).size()>0)
            return new Admission(Reason.LOCAL_BUDGET,null);
        var saved=qa?null:level.getDataStorage().computeIfAbsent(Trips.FACTORY,"godone_horse_rides");
        var horseId=paired(trip,"horse");var riderId=paired(trip,"rider");
        if((saved!=null&&(saved.accepted.contains(trip)||saved.accepted.size()>=128))||level.getEntity(horseId)!=null||level.getEntity(riderId)!=null)
            return new Admission(Reason.DUPLICATE,null);
        Horse horse=EntityType.HORSE.create(level);
        FlatRoadPedestrian rider=FlatRoadPedestrian.TYPE.get().create(level);
        if(horse==null||rider==null)return new Admission(Reason.MOUNT_FAILED,null);
        var spawn=new BlockPos(x,r.floor()+1,roadZ);
        float yaw=direction>0?0:180;
        horse.setUUID(horseId);rider.setUUID(riderId);
        horse.moveTo(x+.5,spawn.getY(),roadZ+.5,yaw,0);
        rider.moveTo(x+.5,spawn.getY(),roadZ+.5,yaw,0);
        horse.finalizeSpawn(level,level.getCurrentDifficultyAt(spawn),MobSpawnType.TRIGGERED,null);
        horse.setTamed(true);horse.setOwnerUUID(riderId);horse.setPersistenceRequired();
        horse.equipSaddle(new ItemStack(Items.SADDLE),SoundSource.NEUTRAL);
        rider.setPersistenceRequired();
        rider.getPersistentData().putUUID(RIDER,horseId);
        horse.getPersistentData().putUUID(LINK,riderId);horse.getPersistentData().putInt(DIR,direction);
        if(qa){horse.getPersistentData().putUUID(QA_LINK,QA_SESSION);rider.getPersistentData().putUUID(QA_LINK,QA_SESSION);}
        if(!level.noCollision(horse)||!horse.isSaddled()||!rider.startRiding(horse)||!sameMount(horse)){
            rider.discard();horse.discard();return new Admission(Reason.MOUNT_FAILED,null);
        }
        // tryAddFreshEntityWithPassengers checks every UUID before adding the real riding tree.
        if(!level.tryAddFreshEntityWithPassengers(horse)){
            rider.discard();horse.discard();return new Admission(Reason.MOUNT_FAILED,null);
        }
        if(saved!=null){saved.accepted.add(trip);saved.setDirty();}attach(horse);
        LogUtils.getLogger().info("GODONE_NATIVE_HORSE_RIDE_SPAWN horse={} rider={} native_speed_attribute={}",
            horse.getUUID(),rider.getUUID(),horse.getAttributeValue(Attributes.MOVEMENT_SPEED));
        return new Admission(Reason.ACCEPTED,new MountedTrip(trip,horse,rider));
    }
    public static void endProof(MountedTrip t){
        if(t!=null&&t.horse().getPersistentData().hasUUID(QA_LINK)&&t.rider().getPersistentData().hasUUID(QA_LINK)&&
           t.horse().getPersistentData().getUUID(QA_LINK).equals(QA_SESSION)&&t.rider().getPersistentData().getUUID(QA_LINK).equals(QA_SESSION)){
            t.rider().stopRiding();t.rider().discard();t.horse().discard();
        }
    }
    private static UUID paired(UUID trip,String role){return UUID.nameUUIDFromBytes((trip+":"+role).getBytes(StandardCharsets.UTF_8));}
    private static boolean strip(Road r,int x,int z){
        if(z<r.north()||z>r.south())return false;
        var chunk=r.level().getChunkSource().getChunkNow(x>>4,z>>4);if(chunk==null)return false;
        var p=new BlockPos(x,r.floor(),z);var base=chunk.getBlockState(p);
        if(!base.is(Blocks.COARSE_DIRT)&&!base.is(Blocks.STONE_BRICKS)&&!base.is(Blocks.DIRT_PATH))return false;
        for(int h=1;h<=4;h++)if(!chunk.getBlockState(p.above(h)).isAir())return false;
        return true;
    }
    private static final class Navigate extends Goal {
        private final Horse horse;
        private int retry;
        Navigate(Horse horse){this.horse=horse;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));}
        public boolean canUse(){return horse.isAlive()&&horse.getPersistentData().hasUUID(LINK)&&
            !(horse.getFirstPassenger() instanceof Player);}
        public boolean canContinueToUse(){return canUse();}
        public boolean requiresUpdateEveryTick(){return true;}
        public void stop(){horse.getNavigation().stop();}
        public void tick(){
            var r=road;var n=horse.getNavigation();
            if(r==null||r.level()!=horse.level()||!sameMount(horse)||
                r.level().players().stream().noneMatch(p->p.isAlive()&&p.distanceToSqr(horse)<=72*72)){
                n.stop();return;
            }
            var data=horse.getPersistentData();
            int direction=data.getInt(DIR)>0?1:-1,z=horse.getBlockZ(),end=direction>0?r.south()-4:r.north()+4;
            if(data.getBoolean(ARRIVED)){n.stop();return;}
            if((end-z)*direction<=1){
                int park=FlatHorseLane.parkingX(z,direction);
                if(Math.abs(horse.getX()-(park+.5))<.75){
                    n.stop();data.putBoolean(ARRIVED,true);
                    LogUtils.getLogger().info("GODONE_NATIVE_HORSE_RIDE_ARRIVED uuid={} authentic_passenger=true off_lane=true",horse.getUUID());
                }else if(retry--<=0){
                    retry=20;
                    int x0=Math.min(horse.getBlockX(),park),x1=Math.max(horse.getBlockX(),park);
                    for(int x=x0;x<=x1;x++){
                        if(!strip(r,x,z)){n.stop();return;}
                    }
                    var bay=new AABB(park-.4,r.floor()+1,z-.4,park+1.4,r.floor()+4,z+1.4);
                    if(!r.level().getEntitiesOfClass(LivingEntity.class,bay,e->e!=horse&&!horse.getPassengers().contains(e)&&e.isAlive()).isEmpty()){
                        n.stop();return;
                    }
                    var turn=n.createPath(new BlockPos(park,r.floor()+1,z),0);
                    if(turn!=null&&turn.canReach()&&within(turn,r,5))n.moveTo(turn,.6);else n.stop();
                }
                return;
            }
            AABB look=horse.getBoundingBox().expandTowards(0,0,direction*3.5).inflate(.2,.2,.2);
            if(!r.level().getEntitiesOfClass(LivingEntity.class,look,
                e->e!=horse&&!horse.getPassengers().contains(e)&&e.isAlive()&&!(e instanceof Player p&&p.isSpectator())).isEmpty()){
                n.stop();retry=7;return;
            }
            if(retry-->0&&!n.isDone())return;
            if(retry>0)return;
            retry=12;
            int ahead=Math.min(9,Math.abs(end-z));
            for(int k=1;k<=ahead;k++){
                int zz=z+direction*k,xx=FlatHorseLane.x(zz,direction);
                // Require the intended lane and its near sides, not just a single waypoint.
                if(!strip(r,xx-1,zz)||!strip(r,xx,zz)||!strip(r,xx+1,zz)){n.stop();return;}
            }
            int zz=z+ahead*direction,xx=FlatHorseLane.x(zz,direction);
            var path=n.createPath(new BlockPos(xx,r.floor()+1,zz),1);
            if(path==null||!path.canReach()){n.stop();return;}
            if(!within(path,r,3)){n.stop();return;}
            // Native target/physics, unchanged breed speed attribute.
            n.moveTo(path,1.0);
        }
        private static boolean within(net.minecraft.world.level.pathfinder.Path path,Road r,int radius){
            for(int i=0;i<path.getNodeCount();i++){
                var node=path.getNode(i);
                if(Math.abs(node.x-FlatTradeRoadGeometry.centerX(node.z))>radius||node.y!=r.floor()+1||
                   !strip(r,node.x,node.z))return false;
            }
            return true;
        }
    }
    private static final class Trips extends SavedData{
        static final Factory<Trips> FACTORY=new Factory<>(Trips::new,(tag,p)->{
            var out=new Trips();var list=tag.getList("Accepted",Tag.TAG_STRING);
            for(int i=0;i<Math.min(list.size(),128);i++)try{out.accepted.add(UUID.fromString(list.getString(i)));}catch(IllegalArgumentException ignored){}
            return out;
        },null);
        final Set<UUID> accepted=new HashSet<>();
        public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
            var list=new ListTag();accepted.stream().map(UUID::toString).sorted().forEach(u->list.add(StringTag.valueOf(u)));
            t.put("Accepted",list);return t;
        }
    }
}
