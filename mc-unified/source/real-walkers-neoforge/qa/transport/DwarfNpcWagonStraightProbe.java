package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Observe an existing two-horse native wagon, controlled by a genuinely mounted Godone Walker. */
@EventBusSubscriber(modid="aeroprobe")
public final class DwarfNpcWagonStraightProbe {
    static final boolean ON=Boolean.getBoolean("godone.npcWagonStraightProbe");
    static final UUID CART=UUID.fromString("9a7dca7e-39bf-465f-a684-18db3071adb3");
    static final UUID DRIVER=UUID.fromString("acb1d2dc-8e20-4e3c-b430-a23dabe93126");
    static final double X=-8585.5,Y=125,Z=12482.5;
    static final TicketType<net.minecraft.world.level.ChunkPos> PIN=TicketType.create("godone_wagon_test",java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong),1800);
    static final net.minecraft.world.level.ChunkPos PARK=new net.minecraft.world.level.ChunkPos(-542,787);
    static final Path OUT=Path.of("evidence/godone-native-npc-wagon-670");
    static ServerPlayer observer;static Vec3 home;static GameType oldMode;static float yaw,pitch;
    static long oldDay, started, boarded;
    static Entity wagon,walker;static Horse left,right;
    static Vec3 from,last;
    static boolean done,awakened;
    static volatile boolean closing;
    static double travelled;
    private DwarfNpcWagonStraightProbe(){}
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var s=event.getServer();var world=s.overworld();long t=s.getTickCount();
        if(!ON||done||t<180||s.getPlayerCount()!=1||world.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        try{
            if(observer==null){
                Files.createDirectories(OUT);
                observer=s.getPlayerList().getPlayers().getFirst();home=observer.position();oldMode=observer.gameMode.getGameModeForPlayer();yaw=observer.getYRot();pitch=observer.getXRot();
                oldDay=world.getDayTime();world.setDayTime(1800);
                observer.setGameMode(GameType.SPECTATOR);
                observer.connection.teleport(-8606.5,128.6,12502.5,180,10);
                world.getChunkSource().addRegionTicket(PIN,PARK,2,PARK);
                started=t;return;
            }
            if(Files.isRegularFile(OUT.resolve("shot-done"))){
                if(Files.isRegularFile(OUT.resolve("capture-done"))||t-started>2400){restore(world);s.saveEverything(true,true,true);done=true;closing=true;}
                return;
            }
            if(wagon==null){
                wagon=world.getEntity(CART);
                if(wagon==null){if(t-started>500)throw new IllegalStateException("Original wagon not loaded");return;}
                if(!wagon.getTags().contains("intercity_native_wagon")||wagon.getX()<-8674||wagon.getX()>-8655||
                    Math.abs(wagon.getZ()-12598)>3||wagon.isVehicle())throw new IllegalStateException("Existing cart no longer parked at measured approach");
            }
            if(!awakened){
                var wagonType=Class.forName("net.favouriteless.trotting_wagons.common.entities.base.AbstractWagon");
                var hf=wagonType.getDeclaredField("horseUuids");hf.setAccessible(true);
                UUID[] ids=(UUID[])hf.get(wagon);
                if(ids==null||ids.length!=2||!(world.getEntity(ids[0]) instanceof Horse a)||!(world.getEntity(ids[1]) instanceof Horse b)){
                    if(t-started>600)throw new IllegalStateException("Original harness not ready");return;
                }
                if(!a.isAlive()||!b.isAlive()||!a.getTags().contains("intercity_native_horse")||!b.getTags().contains("intercity_native_horse"))throw new IllegalStateException("Wrong native horses");
                left=a;right=b;
                // Face back toward Qicheng before observation, with a complete clearance check.
                double x=X,z=Z,y=Y;
                Vec3 l=findStaging(world,left,x-3.6,y,z+.6);
                Vec3 r=findStaging(world,right,x-3.6,y,z-.6);
                AABB box=wagon.getBoundingBox().move(x-wagon.getX(),y-wagon.getY(),z-wagon.getZ()).deflate(.00001);
                if(world.getBlockCollisions(wagon,box).iterator().hasNext()||world.containsAnyLiquid(box))throw new IllegalStateException("Straight departure deck blocked");
                if(l==null||r==null)throw new IllegalStateException("Return harness cannot be positioned safely");
                wagon.moveTo(x,y,z,90,0);wagon.setDeltaMovement(Vec3.ZERO);
                left.moveTo(l.x,l.y,l.z,90,0);left.setDeltaMovement(Vec3.ZERO);
                right.moveTo(r.x,r.y,r.z,90,0);right.setDeltaMovement(Vec3.ZERO);
                walker=world.getEntity(DRIVER);
                if(walker==null){
                    var type=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("realwalkers:walker"));
                    walker=type.create(world);
                    if(walker==null)throw new IllegalStateException("Godone actor unavailable");
                    walker.setUUID(DRIVER);walker.moveTo(x+3,y+1,z,90,0);
                    if(walker instanceof Mob m)m.setPersistenceRequired();
                    if(!world.addFreshEntity(walker))throw new IllegalStateException("Godone actor creation failed");
                }
                walker.getPersistentData().putString("GodoneIntercityTrip","mechanical-wagon-outbound");
                walker.getPersistentData().putString("GodoneIntercityMode","wagon");
                awakened=true;
                Files.writeString(OUT.resolve("ready"),"Native horses, wagon and Godone driver ready; not steered by the camera.");
                return;
            }
            if(!Files.isRegularFile(OUT.resolve("recording")))return;
            if(boarded==0){
                if(!walker.startRiding(wagon,true)||wagon.getControllingPassenger()!=walker)throw new IllegalStateException("Native driver seat did not accept Godone actor");
                from=wagon.position();last=from;boarded=t;
                LogUtils.getLogger().info("GODONE_NPC_WAGON_PROBE BOARDED driver={} cart={} horses={},{}",walker.getUUID(),wagon.getUUID(),left.getUUID(),right.getUUID());
                return;
            }
            if(walker.getVehicle()!=wagon||wagon.getControllingPassenger()!=walker||!left.isAlive()||!right.isAlive())throw new IllegalStateException("Native driver or horses disconnected");
            if(t%10==0){
                var p=wagon.position();
                travelled+=p.horizontalDistanceSqr()==0?0:Math.hypot(p.x-last.x,p.z-last.z);
                last=p;
                Files.writeString(OUT.resolve("telemetry.tsv"),t+"\t"+p.x+"\t"+p.y+"\t"+p.z+"\t"+walker.getUUID()+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
                if(t%100==0)LogUtils.getLogger().info("GODONE_NPC_WAGON_PROBE travel={} cart={} driver={}",travelled,p,walker.position());
            }
            if(travelled>=41&&from.x-wagon.getX()>=35||t-boarded>=850){
                Files.writeString(OUT.resolve("result.txt"),"native Godone Walker controlled original wagon; travel="+travelled+" displacementWest="+(from.x-wagon.getX())+" nativeTicks="+(t-boarded)+"\n");
                Files.writeString(OUT.resolve("shot-done"),"bounded test complete");
            }
        }catch(Exception ex){
            LogUtils.getLogger().error("GODONE_NPC_WAGON_PROBE FAILED",ex);
            try{Files.writeString(OUT.resolve("failure.txt"),ex.toString());Files.writeString(OUT.resolve("shot-done"),"native trial stopped");}catch(Exception ignore){}
            restore(world);done=true;closing=true;
        }
    }
    private static Vec3 findStaging(ServerLevel world,Entity h,double x,double y,double z){
        for(int i:new int[]{0,1,-1,2,-2}){
            var p=new Vec3(x,y+i,z);
            var b=h.getBoundingBox().move(p.subtract(h.position())).deflate(.00002);
            var f=BlockPos.containing(x,p.y-.05,z);
            if(world.getBlockCollisions(h,b).iterator().hasNext()||world.containsAnyLiquid(b))continue;
            if(world.getBlockState(f).getCollisionShape(world,f).isEmpty())continue;
            if(!world.getEntities(h,b,e->e.canBeCollidedWith()&&e.getUUID().equals(CART)).isEmpty())continue;
            return p;
        }
        return null;
    }
    private static void restore(ServerLevel w){
        w.getChunkSource().removeRegionTicket(PIN,PARK,2,PARK);
        if(walker!=null&&walker.isPassenger())walker.stopRiding();
        if(observer!=null&&observer.isAlive()){
            observer.setGameMode(oldMode);
            observer.connection.teleport(home.x,home.y,home.z,yaw,pitch);
            w.setDayTime(oldDay);
        }
        observer=null;
    }
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Client{
        static boolean hide,previous;
        @SubscribeEvent public static void tick(ClientTickEvent.Post ev){
            if(!ON)return;
            var m=Minecraft.getInstance();
            if(!hide&&Files.isRegularFile(OUT.resolve("ready"))){previous=m.options.hideGui;m.options.hideGui=true;hide=true;}
            if(closing){if(hide)m.options.hideGui=previous;m.stop();}
        }
    }
}
