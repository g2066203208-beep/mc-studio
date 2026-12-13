package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameRules;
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

/** Qicheng-only, new full-width, supported city terrace floors in the existing Qicheng save. */
@EventBusSubscriber(modid="aeroprobe")
public final class QichengFullRebase {
    private static final Path ARM=Path.of(".jj-qicheng-full-rebase.ready");
    private static final Path GO=Path.of(".jj-qicheng-full-rebase.build");
    private static final Path PLAN=Path.of("qicheng-full-rebase.tsv");
    private static final Path AUDIT=Path.of("qicheng-full-rebase-physical.tsv");
    private static final Path RESULT=Path.of("qicheng-full-rebase-summary.txt");
    private static final int MIN_X=-4240, MIN_Z=12192, WIDTH=352, AREA=91392;
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final Set<Block> GROUND=Set.of(Blocks.GRASS_BLOCK,Blocks.DIRT,Blocks.COARSE_DIRT,
        Blocks.STONE,Blocks.ANDESITE,Blocks.DIORITE,Blocks.GRANITE,Blocks.TUFF,Blocks.CALCITE,
        Blocks.SAND,Blocks.RED_SAND,Blocks.SANDSTONE,Blocks.RED_SANDSTONE,Blocks.COAL_ORE,Blocks.COPPER_ORE,
        Blocks.STONE_BRICKS,Blocks.POLISHED_ANDESITE,Blocks.SMOOTH_STONE,Blocks.POLISHED_ANDESITE_SLAB);
    private static final Set<Block> HERBS=Set.of(Blocks.SHORT_GRASS,Blocks.TALL_GRASS,Blocks.FERN,
        Blocks.LARGE_FERN,Blocks.SUNFLOWER,Blocks.ROSE_BUSH,Blocks.LILAC,Blocks.PEONY);
    private static final ArrayDeque<Row> TODO=new ArrayDeque<>();
    private static final List<Row> retry=new ArrayList<>();
    private static BufferedWriter audit,journal;
    private static ServerPlayer camera;
    private static ServerLevel world;
    private static Vec3 oldPos;
    private static GameType oldMode;
    private static float oldYaw,oldPitch;
    private static long oldDay,oldTick,readyTick;
    private static int randomTicks, edited, blocks, blocked, waitingRounds, pass;
    private static boolean pausedRandom,done,overhead,settled;
    private static int appliedTick;
    private record Row(int x,int z,int old,int goal,int style) {}
    private record Edit(BlockPos pos,BlockState from,BlockState to) {}
    private QichengFullRebase() {}

    @SubscribeEvent public static void tick(ServerTickEvent.Post ev) {
        if(done||!Boolean.getBoolean("realwalkers.qichengFullRebase"))return;
        var server=ev.getServer();
        if(!Files.isRegularFile(ARM)){if(camera!=null)finish(server,"STOPPED");return;}
        if(server.isDedicatedServer()||server.getPlayerCount()!=1||server.getTickCount()<100||
           !"Qicheng".equals(server.getWorldData().getLevelName())||server.overworld().getSeed()!=162601)return;
        var l=server.overworld(); var p=server.getPlayerList().getPlayers().getFirst();
        if(p.serverLevel()!=l||!p.isAlive())return;
        try {
            if(!overhead){
                if(Files.exists(AUDIT)||Files.exists(RESULT)||!p.onGround()||p.isSpectator()||p.isPassenger())return;
                load(); audit=Files.newBufferedWriter(AUDIT,java.nio.file.StandardOpenOption.CREATE_NEW);
                journal=Files.newBufferedWriter(Path.of("qicheng-full-rebase-edit-journal.tsv"),
                    java.nio.file.StandardOpenOption.CREATE_NEW);
                world=l;camera=p;oldPos=p.position();oldMode=p.gameMode.getGameModeForPlayer();
                oldYaw=p.getYRot();oldPitch=p.getXRot();oldDay=l.getDayTime();oldTick=l.getGameTime();
                p.setGameMode(GameType.SPECTATOR);l.setDayTime(3700);
                p.connection.teleport(-4064,425,12328,180f,89.99f);
                overhead=true;
                LogUtils.getLogger().info("QICHENG_REBASE OVERHEAD {} planned columns, no wall work",TODO.size());
                return;
            }
            if(settled){
                long dt=l.getGameTime()-readyTick;
                if(dt>=90&&dt<250&&dt%2==0){
                    double t=(dt-90)/160.0;t=t*t*(3-2*t);
                    p.connection.teleport(-4064-10*t,425-225*t,12328-58*t,(float)(180-180*t),(float)(89.99-35*t));
                }
                if(dt>=360)finish(server,"APPLIED");
                return;
            }
            if(!Files.isRegularFile(GO))return;
            if(!pausedRandom){
                randomTicks=server.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
                server.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0,server);
                pausedRandom=true;
                LogUtils.getLogger().info("QICHENG_REBASE EARTHWORK START");
            }
            // Hard cap per game tick; skip rather than synchronously generate terrain.
            final int cap=108;
            for(int i=0;i<cap&&!TODO.isEmpty();i++){
                var r=TODO.removeFirst();
                if(l.getChunkSource().getChunkNow(r.x>>4,r.z>>4)==null){retry.add(r);continue;}
                int count=apply(l,r);
                if(count==-2){retry.add(r);continue;}
                if(count<0){blocked++;write(r,"protected",0);}
                else {edited++;blocks+=count;write(r,"verified",count);}
            }
            if(++appliedTick%40==0){
                audit.flush();journal.flush();
                LogUtils.getLogger().info("QICHENG_REBASE {} columns / {} blocks, {} remaining",edited,blocks,TODO.size()+retry.size());
            }
            if(!TODO.isEmpty())return;
            if(!retry.isEmpty()&&pass<7){
                if(++waitingRounds<20)return;
                TODO.addAll(retry);retry.clear();pass++;waitingRounds=0;return;
            }
            for(var r:retry){blocked++;write(r,"occupied_or_not_loaded",0);}
            retry.clear();
            audit.flush();journal.flush();settled=true;readyTick=l.getGameTime();
            LogUtils.getLogger().info("QICHENG_REBASE APPLIED {} physically verified columns / {} edits ; {} left protected",edited,blocks,blocked);
        }catch(Exception e){
            LogUtils.getLogger().error("QICHENG_REBASE halted for safety",e);
            finish(server,"HALTED");
        }
    }

    private static boolean inside(int x,int z){
        if(z<12192||z>=12464)return false;
        if(z<12288&&x<-4208)return false;
        if(z>=12384&&x>=-3904)return false;
        return x>=MIN_X&&x<-3888;
    }
    private static int intKey(int x,int z){return (z-MIN_Z)*WIDTH+x-MIN_X;}
    private static boolean priorWork(int x,int z) {
        return (x>=-4131&&x<=-4044&&z>=12255&&z<=12301) ||
               (x>=-4000&&x<=-3932&&z>=12368&&z<=12433);
    }
    private static void load() throws IOException {
        if(Files.size(PLAN)>2700000)throw new IOException("oversized plan");
        var ring=new BitSet(AREA+5000);
        int n=0;
        for(String line:Files.readAllLines(Path.of("qicheng-wall-course.tsv"))){
            String[] a=line.split("\\s+");
            int x=Integer.parseInt(a[0]),z=Integer.parseInt(a[1]);n++;
            for(int dx=-5;dx<=5;dx++)for(int dz=-5;dz<=5;dz++)
                if(dx*dx+dz*dz<=25&&inside(x+dx,z+dz))ring.set(intKey(x+dx,z+dz));
        }
        if(n!=7344)throw new IOException("wall manifest not verified");
        var seen=new BitSet(AREA+5000);
        for(String line:Files.readAllLines(PLAN)){
            String[] a=line.split("\t");
            if(a.length!=5)throw new IOException("bad row");
            var r=new Row(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]),Integer.parseInt(a[3]),Integer.parseInt(a[4]));
            if(!inside(r.x,r.z)||ring.get(intKey(r.x,r.z))||
               r.old<85||r.old>111||r.goal<85||Math.abs(r.old-r.goal)>4||
               (r.style!=1&&r.style!=2)||seen.get(intKey(r.x,r.z)))
                throw new IOException("unsafe planned row: "+r);
            seen.set(intKey(r.x,r.z)); TODO.add(r);
        }
        if(TODO.size()<30000||TODO.size()>75000)throw new IOException("unexpected city plan size");
    }

    private static int apply(ServerLevel l,Row r) throws IOException {
        var pos=new BlockPos(r.x,r.goal,r.z);
        int top=l.getHeight(Heightmap.Types.WORLD_SURFACE,r.x,r.z)-1;
        int ground=top;
        while(ground>=r.old && (herb(l.getBlockState(pos.atY(ground)))||
               l.getBlockState(pos.atY(ground)).is(Blocks.POLISHED_ANDESITE_SLAB)))ground--;
        if(ground!=r.old)return -1;
        int bottom=Math.min(r.old,r.goal),upper=Math.max(top,r.goal+2);
        if(upper>r.old+6)return -1;
        for(int depth=1;depth<=2;depth++){
            var at=pos.atY(bottom-depth);var support=l.getBlockState(at);
            if(!support.isCollisionShapeFullBlock(l,at)||!support.getFluidState().isEmpty()||l.getBlockEntity(at)!=null)return -1;
        }
        // Do not bury, drop or move wildlife, villagers, players or other living entities.
        var occupied=new AABB(r.x-.20,bottom,r.z-.20,r.x+1.20,upper+1,r.z+1.20);
        if(!l.getEntitiesOfClass(LivingEntity.class,occupied,e->e.isAlive()&&!e.isSpectator()).isEmpty())return -2;
        var changes=new ArrayList<Edit>(9);
        var cap=(r.style==2?Blocks.TUFF_BRICKS:Blocks.POLISHED_TUFF).defaultBlockState();
        for(int y=upper;y>=bottom;y--){
            var at=pos.atY(y);var s=l.getBlockState(at);
            if(l.getBlockEntity(at)!=null||!s.getFluidState().isEmpty()||
               (y<=r.old?!GROUND.contains(s.getBlock()):!s.isAir()&&!herb(s)&&!s.is(Blocks.POLISHED_ANDESITE_SLAB)))return -1;
            var next=y>r.goal?Blocks.AIR.defaultBlockState():y==r.goal?cap:Blocks.TUFF.defaultBlockState();
            // The accepted native bearing layer is left intact; fill only above it.
            if(y==bottom&&y<r.goal&&y<=r.old&&s.isCollisionShapeFullBlock(l,at))continue;
            if(s!=next&&!(s.isAir()&&next.isAir()))changes.add(new Edit(at,s,next));
        }
        // Small reversible per-edit journal, not a duplicate world or bulk backup.
        for(var e:changes)journal.write(e.pos.getX()+"\t"+e.pos.getY()+"\t"+e.pos.getZ()+
            "\t"+e.from+"\t"+e.to+"\n");
        int i=0;
        try {
            for(;i<changes.size();i++){
                var e=changes.get(i);
                if(l.getBlockState(e.pos)!=e.from||!l.setBlock(e.pos,e.to,FLAGS))throw new IllegalStateException("conflict");
            }
            if(l.getBlockState(pos)!=cap||
                !l.getBlockState(pos.below()).isCollisionShapeFullBlock(l,pos.below())||
                !l.getBlockState(pos.above()).getCollisionShape(l,pos.above()).isEmpty()||
                !l.getBlockState(pos.above(2)).getCollisionShape(l,pos.above(2)).isEmpty())
                throw new IllegalStateException("surface check");
            return i;
        }catch(RuntimeException e){
            for(int j=i-1;j>=0;j--){
                var change=changes.get(j);
                if(l.getBlockState(change.pos)==change.to)l.setBlock(change.pos,change.from,FLAGS);
            }
            return -1;
        }
    }
    private static boolean herb(BlockState b){return HERBS.contains(b.getBlock())||b.is(BlockTags.FLOWERS);}
    private static void write(Row row,String status,int edits) throws IOException {
        audit.write(row.x+"\t"+row.z+"\t"+row.old+"\t"+row.goal+"\t"+status+"\t"+edits+"\t"+row.style+"\n");
    }
    private static void finish(MinecraftServer s,String state){
        if(done)return;
        done=true;
        if(pausedRandom){s.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(randomTicks,s);pausedRandom=false;}
        if(camera!=null){
            world.setDayTime(oldDay+Math.max(0,world.getGameTime()-oldTick));
            camera.connection.teleport(oldPos.x,oldPos.y,oldPos.z,oldYaw,oldPitch);
            camera.setGameMode(oldMode);
        }
        try{
            if(audit!=null)audit.close();
            if(journal!=null)journal.close();
            if(!Files.exists(RESULT))Files.writeString(RESULT,state+" columns="+edited+" blocks="+blocks+
                " protected_or_unloaded="+blocked+" queue="+(TODO.size()+retry.size())+"\n");
        }catch(IOException e){LogUtils.getLogger().error("QICHENG_REBASE report",e);}
        LogUtils.getLogger().info("QICHENG_REBASE RESULT {} {} {} {} normal camera restored",state,edited,blocks,blocked);
    }
    @SubscribeEvent public static void stopping(ServerStoppingEvent e){
        if(camera!=null)finish(e.getServer(),"STOPPED");
    }
}
