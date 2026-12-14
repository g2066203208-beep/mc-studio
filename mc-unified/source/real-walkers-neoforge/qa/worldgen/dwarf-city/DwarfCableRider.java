package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Opt-in native cableway pilot from the lift station to the first highland tower. */
@EventBusSubscriber(modid="aeroprobe")
public final class DwarfCableRider {
    static final boolean ON=Boolean.getBoolean("godone.dwarfCableRider");
    static final Path ARM=Path.of(".dwarf-cableway"), OUT=Path.of("evidence/dwarf-cable-rider-665");
    static final BlockPos A=new BlockPos(-8564,460,8854),B=new BlockPos(-8564,447,8764);
    static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    static final BlockState RIB=Blocks.TUFF_BRICKS.defaultBlockState(), WOOD=Blocks.SPRUCE_PLANKS.defaultBlockState();
    static ServerPlayer cam; static Vec3 home;static float yaw,pitch;static GameType mode;
    static volatile boolean close;static int phase,at;static boolean done;
    static UUID bodyId;static Vec3 first, riderFirst;static double maxTravel;
    static boolean oldFlying;static int destination;
    private DwarfCableRider(){}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();var w=s.overworld();int t=s.getTickCount();
        if(!ON||done||t<130||s.getPlayerCount()!=1||!Files.isRegularFile(ARM)||
          !"Qicheng".equals(s.getWorldData().getLevelName())||w.getSeed()!=162601L)return;
        try{
            if(phase==0){
                Files.createDirectories(OUT);
                if(state("cablecars","seilbahn_rad").is(Blocks.AIR))throw new IllegalStateException("native cablecar block unavailable");
                for(int i=2;i<90;i++){
                    double f=i/90.0;
                    int z=A.getZ()-i;
                    double lowest=A.getY()+(B.getY()-A.getY())*f;
                    for(int dx=-3;dx<=3;dx++){
                        int ground=w.getHeight(Heightmap.Types.WORLD_SURFACE,A.getX()+dx,z);
                        if(ground>lowest-5)throw new IllegalStateException("Cable sweep lacks five blocks clearance at z="+z+" ground="+ground+" cable="+lowest);
                    }
                }
                cam=s.getPlayerList().getPlayers().getFirst();home=cam.position();yaw=cam.getYRot();pitch=cam.getXRot();mode=cam.gameMode.getGameModeForPlayer();oldFlying=cam.getAbilities().flying;
                cam.setGameMode(GameType.SPECTATOR);cam.connection.teleport(A.getX()+46.5,A.getY()+21,(A.getZ()+B.getZ())*.5+.5,90,28);
                buildDeck(w,A,452,1);buildDeck(w,B,440,-1);
                var wheel=state("cablecars","seilbahn_rad").setValue(BlockStateProperties.AXIS,Direction.Axis.Y);
                w.setBlock(A,wheel,Block.UPDATE_ALL);w.setBlock(B,wheel,Block.UPDATE_ALL);
                w.setBlock(A.above(),state("create","creative_motor").setValue(BlockStateProperties.FACING,Direction.DOWN),Block.UPDATE_ALL);
                at=t;phase=1;return;
            }
            if(phase==1&&t-at>=30){
                var a=w.getBlockEntity(A);var b=w.getBlockEntity(B);var m=w.getBlockEntity(A.above());
                if(a==null||b==null||m==null)throw new IllegalStateException("Cable wheels or drive missing");
                Object violation=Class.forName("net.cablecars.item.CablewayCableItem").getMethod("getDistanceViolation",BlockPos.class,BlockPos.class).invoke(null,A,B);
                if(!"NONE".equals(violation.toString()))throw new IllegalStateException("Mod distance check: "+violation);
                a.getClass().getMethod("connectTo",BlockPos.class).invoke(a,B);
                b.getClass().getMethod("connectTo",BlockPos.class).invoke(b,A);
                if(!B.equals(a.getClass().getMethod("getConnectedRad").invoke(a))||!A.equals(b.getClass().getMethod("getConnectedRad").invoke(b)))
                    throw new IllegalStateException("Cable connection not reciprocal");
                setDrive(w,32);
                w.getChunkSource().save(true);
                at=t;phase=2;
                LogUtils.getLogger().info("DWARF_CABLE LINKED A={} B={} width={}",A,B,Math.sqrt(A.distSqr(B)));
                return;
            }
            if(phase==2){
                if(t-at<140)return;
                if(!Files.isRegularFile(OUT.resolve("ready")))Files.writeString(OUT.resolve("ready"),"Native wheels connected and camera stationary.");
                if(!Files.isRegularFile(OUT.resolve("recording"))&&t-at<420)return;
                Class<?> track=Class.forName("net.cablecars.block.GondolaTrack");
                Vec3 cable=(Vec3)track.getMethod("pointAt",BlockPos.class,BlockPos.class,int.class,double.class).invoke(null,A,B,1,8.0d);
                Class<?> manager=Class.forName("net.cablecars.aeronautics.GondolaConstraintManager");
                var active=manager.getDeclaredField("ACTIVE_GONDOLAS");active.setAccessible(true);
                for(var q:((Map<?,?>)active.get(null)).entrySet()){
                    var f=q.getValue().getClass().getDeclaredField("firstWheel");f.setAccessible(true);
                    if(A.equals(f.get(q.getValue()))||B.equals(f.get(q.getValue())))bodyId=(UUID)q.getKey();
                }
                if(bodyId!=null){
                    var drive=w.getBlockEntity(A.above());var knob=drive.getClass().getField("generatedSpeed").get(drive);
                    knob.getClass().getMethod("setValue",int.class).invoke(knob,32);
                    at=t;phase=3;return;
                }
                BlockPos hanger=(BlockPos)track.getMethod("gondolaPosition",BlockPos.class,BlockPos.class,int.class,double.class).invoke(null,A,B,1,8.0d);
                if(hanger.distSqr(A)>26*26)throw new IllegalStateException("Unexpected cable assembly origin "+hanger);
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
                    var p=hanger.offset(x,-1,z);
                    block(w,p,WOOD);
                    if(x!=0||z!=0)block(w,p.above(),Blocks.SPRUCE_FENCE.defaultBlockState());
                }
                var g=state("cablecars","gondola");
                w.setBlock(hanger,g,Block.UPDATE_ALL);
                var be=w.getBlockEntity(hanger);
                if(be==null)throw new IllegalStateException("No native hanger");
                be.getClass().getMethod("attach",BlockPos.class,BlockPos.class,int.class,double.class).invoke(be,A,B,1,8.0d);
                Class<?> glue=Class.forName("com.simibubi.create.content.contraptions.glue.SuperGlueEntity");
                var bounds=(net.minecraft.world.phys.AABB)glue.getMethod("span",BlockPos.class,BlockPos.class)
                    .invoke(null,hanger.offset(-1,-1,-1),hanger.offset(1,0,1));
                w.addFreshEntity((net.minecraft.world.entity.Entity)glue.getConstructor(Level.class,net.minecraft.world.phys.AABB.class).newInstance(w,bounds));
                Class<?> nativeMotor=Class.forName("net.cablecars.aeronautics.GondolaConstraintManager");
                bodyId=(UUID)nativeMotor.getMethod("assembleGondola",ServerLevel.class,BlockPos.class,Vec3.class,BlockPos.class,BlockPos.class,int.class,double.class,Player.class)
                    .invoke(null,w,hanger,cable,A,B,1,8.0d,cam);
                if(bodyId==null)throw new IllegalStateException("Native gondola assembly returned no body");
                var drive=w.getBlockEntity(A.above());var knob=drive.getClass().getField("generatedSpeed").get(drive);
                knob.getClass().getMethod("setValue",int.class).invoke(knob,32);
                at=t;phase=3;return;
            }
            if(phase==3){
                Vec3 p=position(w);
                if(p==null&&t-at>240)throw new IllegalStateException("Assembled cabin body is unavailable");
                if(p==null)return;
                if(Math.min(Math.abs(p.z-A.getZ()),Math.abs(p.z-B.getZ()))>10){
                    if(t-at>1400)throw new IllegalStateException("No stable terminal approach for boarding");
                    return;
                }
                destination=Math.abs(p.z-A.getZ())<Math.abs(p.z-B.getZ())?B.getZ():A.getZ();
                setDrive(w,0);
                at=t;phase=7;return;
            }
            if(phase==7&&t-at>=12){
                var a=activeForId();
                if(a==null)throw new IllegalStateException("No running native gondola at boarding");
                var f=a.getClass().getDeclaredField("hangerPlotPos");f.setAccessible(true);
                var hanger=(BlockPos)f.get(a);
                if(hanger==null)throw new IllegalStateException("Missing native hanger position");
                BlockPos seat=hanger.offset(-1,0,0);
                w.setBlock(seat,state("create","brown_seat"),Block.UPDATE_ALL);
                cam.setGameMode(GameType.CREATIVE);
                cam.getAbilities().flying=false;cam.onUpdateAbilities();
                Vec3 atSeat=seatWorld(w,seat);
                cam.connection.teleport(atSeat.x,atSeat.y+.25,atSeat.z,0,8);
                Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock")
                     .getMethod("sitDown",Level.class,BlockPos.class,net.minecraft.world.entity.Entity.class)
                     .invoke(null,w,seat,cam);
                if(cam.getVehicle()==null)throw new IllegalStateException("No native Create seat mounted");
                first=position(w);riderFirst=cam.position();setDrive(w,64);
                at=t;phase=8;
                LogUtils.getLogger().info("DWARF_CABLE RIDER BOARDED station={} cage={} player={} seat={}",destination,first,riderFirst,cam.getVehicle());
                return;
            }
            if(phase==8){
                Vec3 p=position(w);
                if(p==null||cam.getVehicle()==null)throw new IllegalStateException("Native passenger or cabin detached");
                maxTravel=Math.max(maxTravel,Math.abs(p.z-first.z));
                if((t-at)%40==0)LogUtils.getLogger().info("DWARF_CABLE RIDING cage={} rider={} target={}",p,cam.position(),destination);
                if(maxTravel>=71 && Math.abs(p.z-destination)<=5 &&
                       Math.abs(cam.getZ()-destination)<=9 && Math.abs(cam.getZ()-riderFirst.z)>65){
                    setDrive(w,0);
                    w.getChunkSource().save(true);
                    Files.writeString(OUT.resolve("result.txt"),"Native mounted passenger crossed first cable span. Travel="+maxTravel+" passengerDeltaZ="+Math.abs(cam.getZ()-riderFirst.z)+" dest="+destination+" ticks="+(t-at)+"\n");
                    LogUtils.getLogger().info("DWARF_CABLE RIDER ARRIVED cabin={} rider={} target={}",p,cam.position(),destination);
                    cam.stopRiding();
                    BlockPos terminal=destination==A.getZ()?A:B;
                    cam.connection.teleport(terminal.getX()+3.5,(destination==A.getZ()?452:440)+1.05,terminal.getZ()+1.5,135,4);
                    at=t;phase=4;
                }else if(t-at>1700)throw new IllegalStateException("Rider did not arrive with cabin; travel "+maxTravel);
                return;
            }
            if(phase==4&&t-at>=35){Files.writeString(OUT.resolve("shot-done"),"far tower reached");at=t;phase=5;return;}
            if(phase==5&&(Files.isRegularFile(OUT.resolve("capture-done"))||t-at>300)){restore();done=true;close=true;}
        }catch(Exception ex){
            LogUtils.getLogger().error("DWARF_CABLE FAILED",ex);
            try{Files.writeString(OUT.resolve("failure.txt"),ex.toString());Files.writeString(OUT.resolve("shot-done"),"test stopped");}catch(Exception ignored){}
            done=true;restore();close=true;
        }
    }
    private static void setDrive(ServerLevel w,int rpm)throws Exception{
        var m=w.getBlockEntity(A.above());
        var knob=m.getClass().getField("generatedSpeed").get(m);
        knob.getClass().getMethod("setValue",int.class).invoke(knob,rpm);
    }
    private static Object activeForId()throws Exception{
        var f=Class.forName("net.cablecars.aeronautics.GondolaConstraintManager").getDeclaredField("ACTIVE_GONDOLAS");
        f.setAccessible(true);
        return ((Map<?,?>)f.get(null)).get(bodyId);
    }
    private static Vec3 seatWorld(ServerLevel w,BlockPos seat)throws Exception{
        var c=Class.forName("dev.ryanhcode.sable.api.sublevel.SubLevelContainer").getMethod("getContainer",ServerLevel.class).invoke(null,w);
        var sub=c.getClass().getMethod("getSubLevel",UUID.class).invoke(c,bodyId);
        var pose=sub.getClass().getMethod("logicalPose").invoke(sub);
        var point=new org.joml.Vector3d(seat.getX()+.5,seat.getY()+.15,seat.getZ()+.5);
        for(var m:pose.getClass().getMethods()){
            if(m.getName().equals("transformPosition")&&m.getParameterCount()==1&&m.getParameterTypes()[0].isInstance(point)){
                var p=(org.joml.Vector3dc)m.invoke(pose,point);
                return new Vec3(p.x(),p.y(),p.z());
            }
        }
        throw new IllegalStateException("Unable to project physical seat into world");
    }
    private static Vec3 position(ServerLevel w)throws Exception{
        var c=Class.forName("dev.ryanhcode.sable.api.sublevel.SubLevelContainer").getMethod("getContainer",ServerLevel.class).invoke(null,w);
        var sub=c.getClass().getMethod("getSubLevel",UUID.class).invoke(c,bodyId);
        if(sub==null)return null;
        var pose=sub.getClass().getMethod("logicalPose").invoke(sub);
        var p=(org.joml.Vector3dc)pose.getClass().getMethod("position").invoke(pose);
        return new Vec3(p.x(),p.y(),p.z());
    }
    private static void buildDeck(ServerLevel w,BlockPos a,int deck,int exit){
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
            block(w,new BlockPos(a.getX()+x,deck,a.getZ()+z),Math.abs(x)==5?RIB:WOOD);
            if(Math.abs(x)==5)block(w,new BlockPos(a.getX()+x,deck+1,a.getZ()+z),Blocks.IRON_BARS.defaultBlockState());
            if(Math.abs(x)==5&&z%4==0){
                block(w,new BlockPos(a.getX()+x,deck+2,a.getZ()+z),RIB);
                block(w,new BlockPos(a.getX()+x,deck+3,a.getZ()+z),Blocks.LANTERN.defaultBlockState());
            }
            if(Math.abs(x)==4&&Math.abs(z)==4)for(int y=deck-1;y>=Math.max(deck-28,w.getHeight(Heightmap.Types.OCEAN_FLOOR,a.getX()+x,a.getZ()+z)-1);y--)
                block(w,new BlockPos(a.getX()+x,y,a.getZ()+z),RIB);
        }
        for(int h=deck+1;h<a.getY();h++)for(int x:new int[]{-4,4})
            block(w,new BlockPos(a.getX()+x,h,a.getZ()),RIB);
        for(int x=-4;x<=4;x++)if(x!=0)block(w,a.offset(x,0,0),RIB);
    }
    private static void block(ServerLevel w,BlockPos p,BlockState state){
        if(w.getBlockState(p).equals(state))return;
        if(w.getBlockEntity(p)!=null||w.getBlockState(p).is(Blocks.BEDROCK))throw new IllegalStateException("Protected position "+p);
        w.setBlock(p,state,FLAGS);
    }
    private static BlockState state(String ns,String id){
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(ns,id)).defaultBlockState();
    }
    private static void restore(){
        if(cam==null)return;
        if(cam.isAlive()){cam.stopRiding();cam.connection.teleport(home.x,home.y,home.z,yaw,pitch);cam.setGameMode(mode);cam.getAbilities().flying=oldFlying;cam.onUpdateAbilities();}
        cam=null;
    }
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Client {
        static boolean changed,old;
        @SubscribeEvent public static void tick(ClientTickEvent.Post e){
            if(!ON)return;
            Minecraft m=Minecraft.getInstance();
            if(!changed&&Files.isRegularFile(OUT.resolve("ready"))){old=m.options.hideGui;m.options.hideGui=true;changed=true;}
            if(close){if(changed)m.options.hideGui=old;m.stop();}
        }
    }
}
