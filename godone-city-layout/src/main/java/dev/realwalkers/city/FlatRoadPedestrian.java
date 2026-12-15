package dev.realwalkers.city;

import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Godone autonomous human NPCs. World-native navigation, never moved by a capture or a replay. */
public final class FlatRoadPedestrian extends PathfinderMob {
    public static final String FLAG="godone.flatRoadPedestrians";
    private static final DeferredRegister<EntityType<?>> TYPES=DeferredRegister.create(Registries.ENTITY_TYPE,"godone");
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>,EntityType<FlatRoadPedestrian>> TYPE=
        TYPES.register("road_pedestrian",()->EntityType.Builder.<FlatRoadPedestrian>of(FlatRoadPedestrian::new,MobCategory.CREATURE)
            .sized(.60f,1.8f).eyeHeight(1.62f).clientTrackingRange(10).updateInterval(2).build("godone:road_pedestrian"));
    private static final EntityDataAccessor<Integer> PROFILE=SynchedEntityData.defineId(FlatRoadPedestrian.class,EntityDataSerializers.INT);
    private static Route route;
    private static final String[] TRAVEL_NAMES={"Kai","Noor"};
    private long nextGreeting;
    private static final int REST_WALK_BLOCKS=180;
    private double travelDistance, lastTravelZ=Double.NaN;
    private int restTicks,pullAsideTicks,settledTicks;
    private BlockPos restTarget;
    private int direction, walkedCheck, reachedGate,positionSamples; private double lastLoggedZ=Double.NaN;
    public FlatRoadPedestrian(EntityType<? extends PathfinderMob> type,Level world){super(type,world);}
    public int skinIndex(){return entityData.get(PROFILE);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(PROFILE,0);}
    @Override public void addAdditionalSaveData(CompoundTag t){super.addAdditionalSaveData(t);t.putInt("GodoneRoadProfile",skinIndex());t.putInt("GodoneRoadDirection",direction);t.putLong("GodoneRoadNextGreeting",nextGreeting);t.putDouble("GodoneRoadFatigue",travelDistance);}
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);entityData.set(PROFILE,t.getInt("GodoneRoadProfile"));direction=t.getInt("GodoneRoadDirection")<0?-1:1;
        nextGreeting=t.getLong("GodoneRoadNextGreeting");
        travelDistance=Math.max(0,Math.min(REST_WALK_BLOCKS,t.getDouble("GodoneRoadFatigue")));
    }
    @Override public boolean removeWhenFarAway(double distance){return false;}

    public static void register(IEventBus bus){
        TYPES.register(bus);
        bus.addListener(FlatRoadPedestrian::attributes);
        var events=NeoForge.EVENT_BUS;
        events.addListener(FlatRoadPedestrian::start);
        events.addListener(FlatRoadPedestrian::tickPair);
        events.addListener(FlatRoadPedestrian::stop);
    }
    private static void attributes(EntityAttributeCreationEvent e){
        e.put(TYPE.get(),Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED,.25)
            .add(Attributes.FOLLOW_RANGE,24).add(Attributes.MAX_HEALTH,20).build());
    }
    private record Route(ServerLevel level,int floor,int south,int north){
        int lane(int z,int identity){
            if(Math.abs(z)>1920)return identity==0?1:-1;
            int drift=((Math.floorDiv(z+(identity==0?13:32),43)&1)==0?0:1);
            return FlatTradeRoadGeometry.centerX(z)+(identity==0?2+drift:-2-drift);
        }
        boolean accessible(int x,int z){
            if(z<north||z>south||Math.abs(x-FlatTradeRoadGeometry.centerX(z))>4)return false;
            var chunk=level.getChunkSource().getChunkNow(x>>4,z>>4);
            if(chunk==null)return false;
            var p=new BlockPos(x,floor,z);
            var block=chunk.getBlockState(p);
            return (block.is(Blocks.COARSE_DIRT)||block.is(Blocks.DIRT_PATH)||block.is(Blocks.STONE_BRICKS))&&
                chunk.getBlockState(p.above()).isAir()&&chunk.getBlockState(p.above(2)).isAir();
        }
    }
    private static boolean canonical(MinecraftServer server){
        try {
            var expected=java.nio.file.Path.of("saves","AeronauticsDev").toAbsolutePath().normalize();
            var actual=server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            return actual.equals(expected)&&actual.toRealPath().equals(expected);
        }catch(java.io.IOException|SecurityException ex){return false;}
    }
    private static UUID stableId(ServerLevel level,int profile){
        return UUID.nameUUIDFromBytes((level.getSeed()+":godone:flat-road:"+profile).getBytes(StandardCharsets.UTF_8));
    }
    private static void start(ServerStartedEvent e){
        route=null;
        if("false".equalsIgnoreCase(System.getProperty(FLAG)))return;
        var s=e.getServer();var l=s.overworld();
        if(s.isDedicatedServer()||!canonical(s)||
            !(l.getChunkSource().getGenerator() instanceof FlatLevelSource flat))return;
        try{
            var d=s.getWorldPath(LevelResource.ROOT).resolve("data");
            var enabled=d.resolve("godone-flat-pedestrians-enabled-v1.flag");
            if(!Boolean.getBoolean(FLAG)&&!Files.isRegularFile(enabled))return;
            var header=Files.readAllLines(d.resolve("godone-flat-trade-road-v1.tsv"));
            var villages=Files.readAllLines(d.resolve("godone-flat-villages-v1.tsv"));
            if(header.size()!=2||villages.size()!=3)throw new IllegalArgumentException("missing saved gate-to-gate road");
            var road=header.get(1).split("\\t");var a=villages.get(1).split("\\t");var b=villages.get(2).split("\\t");
            int south=Integer.parseInt(a[5]),north=Integer.parseInt(b[5]);
            if(!a[0].equals("qicheng")||!b[0].equals("mechanical")||south-north!=3950||
                Integer.parseInt(road[0])!=south-north||Integer.parseInt(road[2])<11||Integer.parseInt(road[5])<480||
                Integer.parseInt(road[6])<51_000)throw new IllegalArgumentException("saved road not fully verified");
            int floor=l.getMinBuildHeight()+flat.settings().getLayers().size()-1;
            if(floor+1!=Integer.parseInt(a[3])||floor+1!=Integer.parseInt(b[3]))throw new IllegalArgumentException("road elevation mismatch");
            if(!Files.isRegularFile(enabled))Files.writeString(enabled,"on\n",java.nio.file.StandardOpenOption.CREATE_NEW);
            route=new Route(l,floor,south,north);
            LogUtils.getLogger().info("GODONE_NPC_ROAD_REGISTERED from_z={} to_z={} distance={} forced_chunks=0",south,north,south-north);
        }catch(Exception ex){LogUtils.getLogger().warn("GODONE_NPC_ROAD_REFUSED",ex);}
    }
    private static void stop(ServerStoppingEvent e){route=null;}
    private static void tickPair(ServerTickEvent.Post event){
        if(route==null||event.getServer().getTickCount()%40!=0)return;
        // QA waits for the actual local renderer, rather than testing unseen movement
        // during resource/JEI bootstrap. Ordinary cloud/player launches never take this branch.
        var proof=System.getProperty("godone.flatRoadPedestrians.proof","");
        if(proof.matches("/tmp/[A-Za-z0-9._-]+")&&Files.isRegularFile(java.nio.file.Path.of(proof,"flat-pedestrian-shot.request"))
            &&!Files.isRegularFile(java.nio.file.Path.of(proof,"npc-renderer-ready.trigger")))return;
        var s=event.getServer();var r=route;var l=r.level;
        // A single pair per save. They materialize only once, at a player-observed
        // stretch with all real blocks available; afterwards vanilla stores them in chunks.
        var saved=l.getDataStorage().computeIfAbsent(PairState.FACTORY,"godone_flat_pedestrians_v1");
        if(saved.mask==3){
            restoreVerifiedPair(proof,r);
            return;
        }
        for(ServerPlayer viewer:s.getPlayerList().getPlayers()){
            int center=viewer.getBlockZ();
            if(viewer.serverLevel()!=l||center<r.north+24||center>r.south-24||
                Math.abs(viewer.getX()-FlatTradeRoadGeometry.centerX(center))>35)continue;
            for(int i=0;i<2;i++){
                if((saved.mask&(1<<i))!=0)continue;
                int z=center+(i==0?15:-15),x=r.lane(z,i);
                if(!r.accessible(x,z))continue;
                var id=stableId(l,i);
                if(l.getEntity(id) instanceof FlatRoadPedestrian){
                    saved.mask|=1<<i;saved.setDirty();continue;
                }
                var npc=TYPE.get().create(l);
                if(npc==null)continue;
                npc.setUUID(id);npc.entityData.set(PROFILE,i);npc.direction=i==0?-1:1;
                npc.setPersistenceRequired();npc.moveTo(x+.5,r.floor+1,z+.5,i==0?180:0,0);
                if(l.noCollision(npc)&&l.addFreshEntity(npc)){
                    saved.mask|=1<<i;saved.setDirty();
                    LogUtils.getLogger().info("GODONE_NPC_ROAD_SPAWN id={} x={} z={} direction={} native=true",i,x,z,npc.direction);
                }
            }
            return;
        }
    }
    private static void restoreVerifiedPair(String proof,Route r){
        if(!proof.matches("/tmp/[A-Za-z0-9._-]+"))return;
        var file=java.nio.file.Path.of(proof,"restore-verified-pair.tsv");
        if(!Files.isRegularFile(file))return;
        try{
            // Explicit admin recovery only, after a complete saved-entity scan. This can
            // restore the two original profiles, not respawn arbitrary NPCs after death.
            var lines=Files.readAllLines(file);
            if(lines.size()!=2)throw new IllegalArgumentException("require two original recorded profiles");
            var occupied=new boolean[2];
            var ids=new UUID[2];int[] xs=new int[2],zs=new int[2];
            for(String line:lines){
                var p=line.strip().split("\\s+");
                if(p.length!=4)throw new IllegalArgumentException("invalid recovery row");
                int i=Integer.parseInt(p[0]);var uid=UUID.fromString(p[1]);
                if(i<0||i>1||occupied[i]||!uid.equals(stableId(r.level,i)))
                    throw new IllegalArgumentException("recovery UUID does not identify the original NPC");
                occupied[i]=true;ids[i]=uid;xs[i]=Integer.parseInt(p[2]);zs[i]=Integer.parseInt(p[3]);
                if(!r.accessible(xs[i],zs[i]))return;
                if(r.level.players().stream().noneMatch(v->v.distanceToSqr(xs[i]+.5,r.floor+1,zs[i]+.5)<35*35))
                    return;
            }
            for(int i=0;i<2;i++){
                var old=r.level.getEntity(ids[i]);
                if(old instanceof FlatRoadPedestrian)continue;
                if(old!=null)throw new IllegalStateException("UUID already in use");
                var npc=TYPE.get().create(r.level);
                if(npc==null)throw new IllegalStateException("cannot recreate original NPC");
                npc.setUUID(ids[i]);npc.entityData.set(PROFILE,i);npc.direction=i==0?-1:1;
                npc.setPersistenceRequired();npc.moveTo(xs[i]+.5,r.floor+1,zs[i]+.5,i==0?180:0,0);
                if(!r.level.noCollision(npc)||!r.level.addFreshEntity(npc))return;
                LogUtils.getLogger().info("GODONE_NPC_ROAD_ID_RECOVERED id={} old_uuid={} new_uuid={} same_skin_index={}",i,ids[i],ids[i],i);
            }
            if(!r.level.getServer().saveEverything(false,true,true))
                throw new java.io.IOException("native save did not accept recovered entities");
            Files.move(file,file.resolveSibling("restore-verified-pair.applied.tsv"),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            LogUtils.getLogger().info("GODONE_NPC_ROAD_ID_RECOVERY_SAVED only_original_pair=true");
        }catch(Exception e){
            try{Files.move(file,file.resolveSibling("restore-verified-pair.refused.tsv"),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
            catch(java.io.IOException ignored){}
            LogUtils.getLogger().warn("GODONE_NPC_ROAD_ID_RECOVERY_REFUSED",e);
        }
    }
    /** Greeting does not reserve the lane: both native navigators keep advancing. */
    private void greetApproaching(Route r){
        long time=r.level.getGameTime();
        if(time<nextGreeting||!onGround())return;
        for(var other:r.level.getEntitiesOfClass(FlatRoadPedestrian.class,getBoundingBox().inflate(5,2,6))){
            double dz=other.getZ()-getZ();
            if(other==this||!other.onGround()||other.restTarget!=null||other.restTicks>0||other.distanceToSqr(this)>5.5*5.5||
                other.direction!=-direction||dz*direction<=0||time<other.nextGreeting||!hasLineOfSight(other))continue;
            nextGreeting=time+1000;other.nextGreeting=time+1000;
            getLookControl().setLookAt(other,27,20);other.getLookControl().setLookAt(this,27,20);
            for(var p:r.level.players())if(p.distanceToSqr(this)<18*18)
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal("<"+TRAVEL_NAMES[Math.floorMod(skinIndex(),TRAVEL_NAMES.length)]+"> 你好，路上顺利！"));
            LogUtils.getLogger().info("GODONE_NPC_ROAD_GREETING first={} second={} facing=true gap={} paused_navigation=false",skinIndex(),other.skinIndex(),distanceTo(other));
            return;
        }
    }
    /** Called every server tick while pulling aside; the slower trip planner can skip across a small target. */
    private boolean tickRest(Route r){
        if(restTicks>0){
            getNavigation().stop();
            if(--restTicks>0)return true;
            LogUtils.getLogger().info("GODONE_NPC_ROAD_REST_END profile={} tick={}",skinIndex(),tickCount);
            return false;
        }
        if(restTarget==null)return false;
        if(!r.accessible(restTarget.getX(),restTarget.getZ())||--pullAsideTicks<=0){
            getNavigation().stop();
            restTarget=null;travelDistance=REST_WALK_BLOCKS-45;settledTicks=0;
            return false;
        }
        double center=FlatTradeRoadGeometry.centerX(getBlockZ())+.5;
        double side=((skinIndex()&1)==0?1:-1)*(getX()-center);
        boolean shoulder=side>=3.55&&side<4.95&&Math.abs(restTarget.getZ()+.5-getZ())<=2.25&&
            Math.abs(getY()-restTarget.getY())<.35&&onGround()&&r.accessible(getBlockX(),getBlockZ());
        if(!shoulder){settledTicks=0;return true;}
        getNavigation().stop();
        if(getDeltaMovement().horizontalDistanceSqr()>.0036){settledTicks=0;return true;}
        if(++settledTicks<3)return true;
        restTarget=null;travelDistance=0;settledTicks=0;restTicks=85+getRandom().nextInt(55);
        LogUtils.getLogger().info("GODONE_NPC_ROAD_REST_BEGIN profile={} tick={} rest_ticks={} center_gap={} settled=true",
            skinIndex(),tickCount,restTicks,side);
        return true;
    }
    private boolean handleRest(Route r){
        double speed=Double.isNaN(lastTravelZ)?0:Math.abs(getZ()-lastTravelZ);
        travelDistance=Math.min(REST_WALK_BLOCKS,travelDistance+Math.min(speed,4));
        if(travelDistance<REST_WALK_BLOCKS||!onGround())return false;
        for(int ahead:new int[]{4,7,10}){
            int z=getBlockZ()+direction*ahead;
            if(z<r.north+35||z>r.south-35)continue;
            int x=FlatTradeRoadGeometry.centerX(z)+((skinIndex()&1)==0?4:-4);
            if(!r.accessible(x,z)||!r.level.getEntitiesOfClass(FlatRoadPedestrian.class,
                new net.minecraft.world.phys.AABB(x-1,r.floor,z-1,x+2,r.floor+3,z+2),n->n!=this).isEmpty())continue;
            if(getNavigation().moveTo(x+.5,r.floor+1,z+.5,.80)){
                restTarget=new BlockPos(x,r.floor+1,z);pullAsideTicks=210;settledTicks=0;return true;
            }
        }
        travelDistance=REST_WALK_BLOCKS-25;
        return false;
    }
    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        var r=route;
        if(r==null||level()!=r.level){getNavigation().stop();return;}
        if(r.level.players().stream().noneMatch(p->p.isAlive()&&p.distanceToSqr(this)<72*72)){
            if(!getNavigation().isDone())getNavigation().stop();
            lastTravelZ=Double.NaN;
            restTarget=null;
            return;
        }
        if(tickRest(r)){lastTravelZ=getZ();return;}
        if(++walkedCheck%17!=0)return;
        boolean resting=handleRest(r);
        lastTravelZ=getZ();
        if(resting)return;
        greetApproaching(r);
        int z=getBlockZ(),id=skinIndex();
        if(direction==0)direction=id==0?-1:1;
        if(z<=r.north+1&&direction<0||z>=r.south-1&&direction>0){
            direction=-direction;reachedGate++;
            LogUtils.getLogger().info("GODONE_NPC_ROAD_GATE id={} z={} trips={}",id,z,reachedGate);
        }
        if(Double.isNaN(lastLoggedZ)||Math.abs(getZ()-lastLoggedZ)>=(positionSamples<=1?2:12)){
            lastLoggedZ=getZ();positionSamples++;
            LogUtils.getLogger().info("GODONE_NPC_ROAD_PROGRESS id={} uuid={} tick={} x={} y={} z={} on_ground={} direction={} native_navigation=true",
                id,getUUID(),tickCount,getX(),getY(),getZ(),onGround(),direction);
        }
        for(int look:new int[]{8,5,3,1}){
            int goal=Math.max(r.north,Math.min(r.south,z+direction*look)),x=r.lane(goal,id);
            if(r.accessible(x,goal)&&getNavigation().moveTo(x+.5,r.floor+1,goal+.5,1.0))return;
        }
        getNavigation().stop();
    }
    private static final class PairState extends net.minecraft.world.level.saveddata.SavedData{
        private static final Factory<PairState> FACTORY=new Factory<>(PairState::new,(tag,provider)->{
            var r=new PairState();r.mask=tag.getInt("Mask");return r;
        },null);
        int mask;
        @Override public CompoundTag save(CompoundTag t,net.minecraft.core.HolderLookup.Provider p){t.putInt("Mask",mask);return t;}
    }
}
