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
public final class DwarfCableIsolation {
    static final boolean ON=Boolean.getBoolean("godone.dwarfCableIsolation");
    static final Path ARM=Path.of(".dwarf-cableway"), OUT=Path.of("evidence/dwarf-cable-isolation-664");
    static final BlockPos A=new BlockPos(-8564,460,8854),B=new BlockPos(-8564,447,8764);
    static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    static final BlockState RIB=Blocks.TUFF_BRICKS.defaultBlockState(), WOOD=Blocks.SPRUCE_PLANKS.defaultBlockState();
    static ServerPlayer cam; static Vec3 home;static float yaw,pitch;static GameType mode;
    static volatile boolean close;static int phase,at;static boolean done;
    static UUID bodyId;static Vec3 first;static double maxTravel;
    private DwarfCableIsolation(){}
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
                cam=s.getPlayerList().getPlayers().getFirst();home=cam.position();yaw=cam.getYRot();pitch=cam.getXRot();mode=cam.gameMode.getGameModeForPlayer();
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
                    knob.getClass().getMethod("setValue",int.class).invoke(knob,64);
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
                knob.getClass().getMethod("setValue",int.class).invoke(knob,64);
                at=t;phase=3;return;
            }
            if(phase==3){
                Vec3 p=position(w);
                if(p==null&&t-at>160)throw new IllegalStateException("Assembled cabin body is unavailable");
                if(p==null)return;
                if(first==null)first=p;
                maxTravel=Math.max(maxTravel,Math.abs(p.z-first.z));
                
                if((t-at)%100==0)LogUtils.getLogger().info("DWARF_CABLE TRAVEL {} position={}",maxTravel,p);
                if(maxTravel>=75 && Math.abs(p.z-B.getZ())<=5){
                    w.getChunkSource().save(true);
                    Files.writeString(OUT.resolve("result.txt"),"Reciprocal link; native Sable gondola moved "+maxTravel+" blocks toward tower B. No rider test.\n");
                    LogUtils.getLogger().info("DWARF_CABLE ARRIVED travel={} pos={}",maxTravel,p);
                    at=t;phase=4;
                }else if(t-at>1800)throw new IllegalStateException("Did not reach the far tower; verified movement only "+maxTravel);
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
        if(cam.isAlive()){cam.connection.teleport(home.x,home.y,home.z,yaw,pitch);cam.setGameMode(mode);}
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
