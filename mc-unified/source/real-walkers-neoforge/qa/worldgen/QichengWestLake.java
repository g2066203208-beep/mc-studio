package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Actual source water in the western Qicheng bowl. Build a buried liner before filling. */
@EventBusSubscriber(modid="aeroprobe")
public final class QichengWestLake {
    private static final Path ARM=Path.of(".jj-qicheng-lake.ready"),GO=Path.of(".jj-qicheng-lake.build");
    private static final Path MANIFEST=Path.of("qicheng-lake.tsv"), RESULT=Path.of("qicheng-lake-summary.txt");
    private static final int Y=84,FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final int[][] CROSS={{1,0},{-1,0},{0,1},{0,-1}};
    private record Column(int x,int z,int old,boolean wet) {}
    private record Edit(BlockPos p,BlockState from,BlockState to) {}
    private static final Map<Long,Column> cols=new LinkedHashMap<>();
    private static final ArrayList<Edit> edits=new ArrayList<>();
    private static final Set<Long> topWater=new HashSet<>();
    private static ServerLevel world;
    private static ServerPlayer camera;
    private static GameType oldMode;
    private static Vec3 origin;
    private static float yaw,pitch;
    private static long day,tick,doneTick;
    private static int applied,liner,water,tries,waitUntil;
    private static boolean prepared,filled,finished;
    private static BufferedWriter journal;
    private static long key(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e) {
        if(finished||!Boolean.getBoolean("realwalkers.qichengWestLake"))return;
        MinecraftServer s=e.getServer();var w=s.overworld();
        if(!Files.isRegularFile(ARM)){if(camera!=null)finish(s,"STOPPED");return;}
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<100||
           !"Qicheng".equals(s.getWorldData().getLevelName())||w.getSeed()!=162601)return;
        var p=s.getPlayerList().getPlayers().getFirst();
        if(p.serverLevel()!=w||!p.isAlive())return;
        try{
            if(camera==null){
                if(Files.exists(RESULT)||p.isPassenger()||p.isSpectator()||!p.onGround())return;
                if(Files.size(MANIFEST)>160000)throw new IllegalStateException("oversized manifest");
                for(String l:Files.readAllLines(MANIFEST)){
                    var a=l.split("\t");
                    if(a.length!=5||Integer.parseInt(a[3])!=Y)throw new IllegalStateException("lake row");
                    var c=new Column(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]),"1".equals(a[4]));
                    if(c.x<-4221||c.x>-4137||c.z<12268||c.z>12394||c.old<60||c.old>=Y||
                       cols.put(key(c.x,c.z),c)!=null)throw new IllegalStateException("out of approved bowl");
                }
                if(cols.size()<5000||cols.size()>5800)throw new IllegalStateException("unsafe footprint size");
                world=w;camera=p;origin=p.position();yaw=p.getYRot();pitch=p.getXRot();
                day=w.getDayTime();tick=w.getGameTime();oldMode=p.gameMode.getGameModeForPlayer();
                p.setGameMode(GameType.SPECTATOR);w.setDayTime(3800);
                p.connection.teleport(-4180,220,12329,180f,89.99f);
                LogUtils.getLogger().info("QICHENG_LAKE OVERHEAD {}",cols.size());return;
            }
            if(filled){
                long t=w.getGameTime()-doneTick;
                if(t>=60&&t<240&&t%2==0){
                    double k=(t-60)/180.0;k=k*k*(3-2*k);
                    p.connection.teleport(-4180+64*k,220-80*k,12329-8*k,(float)(180+75*k),(float)(89.99-47*k));
                }
                if(t>=290){verify(w);finish(s,"VERIFIED");}
                return;
            }
            if(!Files.isRegularFile(GO))return;
            if(!prepared){
                if(s.getTickCount()<waitUntil)return;
                for(int cx=(-4223)>>4;cx<=(-4135)>>4;cx++)
                  for(int cz=12266>>4;cz<=12396>>4;cz++)if(w.getChunkSource().getChunkNow(cx,cz)==null)return;
                if(!plan(w)){
                    if(++tries>24)throw new IllegalStateException("animals did not leave the prospective water");
                    waitUntil=s.getTickCount()+30;return;
                }
                journal=Files.newBufferedWriter(Path.of("qicheng-lake-edit-journal.tsv"),java.nio.file.StandardOpenOption.CREATE_NEW);
                for(var a:edits)journal.write(a.p.getX()+"\t"+a.p.getY()+"\t"+a.p.getZ()+"\t"+a.from+"\t"+a.to+"\n");
                journal.flush();prepared=true;
                LogUtils.getLogger().info("QICHENG_LAKE EARTHWORK START walls={} water={}",liner,water);
            }
            for(int n=0;n<230&&applied<edits.size();n++,applied++){
                var a=edits.get(applied);
                var cur=w.getBlockState(a.p);
                if(cur!=a.from&&cur!=a.to&&!cur.is(Blocks.WATER))throw new IllegalStateException("conflict "+a.p);
                if(cur!=a.to&&!w.setBlock(a.p,a.to,FLAGS))throw new IllegalStateException("write "+a.p);
            }
            if(applied==edits.size()){
                verify(w);filled=true;doneTick=w.getGameTime();
                LogUtils.getLogger().info("QICHENG_LAKE APPLIED {} real source columns at Y{}",topWater.size(),Y);
            }
        }catch(Exception ex){
            for(int i=applied-1;i>=0;i--){
                var a=edits.get(i);if(w.getBlockState(a.p)==a.to)w.setBlock(a.p,a.from,FLAGS);
            }
            LogUtils.getLogger().error("QICHENG_LAKE halted",ex);
            finish(s,"HALTED "+ex);
        }
    }

    private static boolean plan(ServerLevel l){
        edits.clear();topWater.clear();liner=water=0;
        Set<Long> blocked=new HashSet<>();
        for(var c:cols.values()){
            var area=new AABB(c.x,c.old+1,c.z,c.x+1,Y+1,c.z+1);
            var actors=l.getEntitiesOfClass(LivingEntity.class,area,
                p->p.isAlive()&&!p.isSpectator()&&!(p instanceof WaterAnimal));
            for(var a:actors){
                if(tries>9){blocked.add(key(c.x,c.z));continue;}
                if(a instanceof net.minecraft.world.entity.animal.Animal animal&&!animal.hasCustomName()&&
                   !animal.isVehicle()&&!animal.isPassenger()){
                    for(int distance=4;distance<25;distance++) {
                        boolean success=false;
                        for(var v:CROSS){
                            int x=c.x+v[0]*distance,z=c.z+v[1]*distance;
                            if(cols.containsKey(key(x,z))||l.getChunkSource().getChunkNow(x>>4,z>>4)==null)continue;
                            int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                            var p=new BlockPos(x,y,z);
                            if(!l.getFluidState(p).isEmpty()||!l.getBlockState(p).getCollisionShape(l,p).isEmpty()||
                               !l.getBlockState(p.below()).isCollisionShapeFullBlock(l,p.below()))continue;
                            if(animal.getNavigation().moveTo(x+.5,y,z+.5,1)){success=true;break;}
                        }
                        if(success)break;
                    }
                }
                return false;
            }
        }
        Set<Long> usable=new HashSet<>();
        for(var c:cols.values()){
            if(blocked.contains(key(c.x,c.z)))continue;
            boolean open=true;
            for(int y=c.old+1;y<=Y;y++){
                var p=new BlockPos(c.x,y,c.z);var b=l.getBlockState(p);
                if(l.getBlockEntity(p)!=null||!b.isAir()&&!b.is(Blocks.WATER)&&!plant(b)){open=false;break;}
            }
            if(open)usable.add(key(c.x,c.z));
        }
        if(usable.size()<4900)throw new IllegalStateException("protected objects are too numerous "+usable.size());
        final var stone=Blocks.ANDESITE.defaultBlockState();
        final var waterState=Blocks.WATER.defaultBlockState();
        var fluid=new ArrayList<Edit>();
        for(var c:cols.values()){
            if(!usable.contains(key(c.x,c.z)))continue;
            for(int y=c.old+1;y<=Y;y++){
                var p=new BlockPos(c.x,y,c.z);var from=l.getBlockState(p);
                boolean edge=false;
                for(var v:CROSS){
                    int x=c.x+v[0],z=c.z+v[1];long k=key(x,z);var n=cols.get(k);
                    if(n!=null&&usable.contains(k)&&y>n.old)continue;
                    var side=new BlockPos(x,y,z);var b=l.getBlockState(side);
                    if(!b.isCollisionShapeFullBlock(l,side)&&!b.is(Blocks.WATER)){edge=true;break;}
                }
                if(edge){edits.add(new Edit(p,from,stone));liner++;}
                else{
                    if(y==Y)topWater.add(key(c.x,c.z));
                    if(!from.is(Blocks.WATER)||!from.getFluidState().isSource()){fluid.add(new Edit(p,from,waterState));water++;}
                }
            }
        }
        if(topWater.size()<4700||water<30000||water>125000)throw new IllegalStateException("lake guards failed: "+topWater.size()+" "+water);
        fluid.sort(Comparator.comparingInt(a->a.p.getY()));
        edits.addAll(fluid);
        return true;
    }
    private static boolean plant(BlockState b){return b.is(BlockTags.FLOWERS)||b.is(Blocks.SHORT_GRASS)||
        b.is(Blocks.TALL_GRASS)||b.is(Blocks.FERN)||b.is(Blocks.LARGE_FERN)||b.is(Blocks.SEAGRASS);}
    private static void verify(ServerLevel l){
        for(var k:topWater){
            int x=(int)(k>>32),z=(int)(long)k;
            var p=new BlockPos(x,Y,z);
            if(!l.getBlockState(p).is(Blocks.WATER)||!l.getFluidState(p).isSource())
                throw new IllegalStateException("surface not continuous source water "+p);
        }
    }
    private static void finish(MinecraftServer s,String status){
        if(finished)return;finished=true;
        if(camera!=null){
            world.setDayTime(day+Math.max(0,world.getGameTime()-tick));
            camera.connection.teleport(origin.x,origin.y,origin.z,yaw,pitch);
            camera.setGameMode(oldMode);
        }
        try{
            if(journal!=null)journal.close();
            if(!Files.exists(RESULT))Files.writeString(RESULT,status+" surfaceY="+Y+" water_columns="+topWater.size()+
                " water_blocks="+water+" hidden_liner_blocks="+liner+" edits="+applied+"\n");
            if(status.equals("VERIFIED")){
                var b=new StringBuilder();
                for(var k:topWater)b.append((int)(k>>32)).append('\t').append((int)(long)k).append('\n');
                Files.writeString(Path.of("qicheng-lake-actual-water.tsv"),b);
            }
        }catch(Exception ex){LogUtils.getLogger().error("QICHENG_LAKE report",ex);}
        LogUtils.getLogger().info("QICHENG_LAKE RESULT {}",status);
    }
    @SubscribeEvent public static void stopping(ServerStoppingEvent e){if(camera!=null)finish(e.getServer(),"STOPPED");}
}
