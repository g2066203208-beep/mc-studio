package dev.realwalkers.worldgen;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Two staged crop-area ground shelves only. No water, crops, wall changes, or ordinary roads. */
@EventBusSubscriber(modid="realwalkers")
public final class QichengEastTerraces {
    private static final Path ARM=Path.of(".jj-qicheng-east-terraces.ready"), RESULT=Path.of("qicheng-terraces-result.txt");
    private static final int MINX=-3998,MAXX=-3935;
    private static final List<Block> GROUND=List.of(Blocks.GRASS_BLOCK,Blocks.DIRT,Blocks.STONE,
        Blocks.COARSE_DIRT,Blocks.ANDESITE,Blocks.GRANITE,Blocks.DIORITE);
    private record Edit(BlockPos p,BlockState old,BlockState next) {}
    private static final List<Edit> plan=new ArrayList<>();
    private static final Set<BlockPos> floors=new HashSet<>();
    private static boolean prepared,done,shownDay,atSite,oldInvulnerable;
    private static java.util.UUID playerId;
    private static long oldDay;
    private static int oldRandomTicks;
    private static boolean pausedRandom;
    private static int start,index,retryAfter,animalRetries;
    private static final class WaitForAnimal extends RuntimeException {
        WaitForAnimal(BlockPos p){super("animal walking out of fill cell "+p);}
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if(done||!Boolean.getBoolean("realwalkers.qichengEastTerraces")||!Files.isRegularFile(ARM)||
            Files.exists(RESULT))return;
        var s=event.getServer();var l=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<100||
           !"Qicheng".equals(s.getWorldData().getLevelName())||l.getSeed()!=162601||l.getHeight()<1000)return;
        var player=s.getPlayerList().getPlayers().getFirst();
        if(player.level()!=l||player.isSpectator()||!player.isAlive())return;
        try {
            if(!prepared){
                if(s.getTickCount()<retryAfter)return;
                if(!atSite){
                    BlockPos camera=null;
                    for(int z=12425;z<=12431&&camera==null;z++)for(int x=-4000;x>=-4004;x--){
                        l.getChunk(x>>4,z>>4);
                        int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                        var b=new BlockPos(x,y,z);
                        if(y!=94||!l.getBlockState(b.below()).isCollisionShapeFullBlock(l,b.below())||
                           !l.getFluidState(b).isEmpty()||!l.getBlockState(b).getCollisionShape(l,b).isEmpty()||
                           !l.getBlockState(b.above()).getCollisionShape(l,b.above()).isEmpty())continue;
                        camera=b;break;
                    }
                    if(camera==null && Math.hypot(player.getX()+4000,player.getZ()-12428)>100)
                        throw new IllegalStateException("player is outside the verified terrain site");
                    oldDay=l.getDayTime();shownDay=true;l.setDayTime(6000);
                    playerId=player.getUUID();oldInvulnerable=player.getAbilities().invulnerable;
                    player.getAbilities().invulnerable=true;player.onUpdateAbilities();
                    if(camera!=null)player.connection.teleport(camera.getX()+.5,camera.getY(),camera.getZ()+.5,-90,10);
                    retryAfter=s.getTickCount()+55;atSite=true;
                    return;
                }
                for(int cx=(MINX-3)>>4;cx<=MAXX>>4;cx++)for(int cz=12370>>4;cz<=12431>>4;cz++){
                    if(l.getChunkSource().getChunkNow(cx,cz)==null)return;
                }
                if(!shownDay){oldDay=l.getDayTime();shownDay=true;l.setDayTime(6000);}
                try{load(l);}catch(WaitForAnimal ex){
                    plan.clear();floors.clear();
                    if(++animalRetries>16)throw ex;
                    retryAfter=s.getTickCount()+75;
                    LogUtils.getLogger().info("QICHENG_TERRACES waiting for passive animal to walk clear: {}",ex.getMessage());
                    return;
                }
                if(plan.size()<2700||plan.size()>9000||floors.size()!=3072)throw new IllegalStateException("bad edit budget");
                oldRandomTicks=s.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
                s.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0,s);
                pausedRandom=true;
                prepared=true;start=s.getTickCount();
                LogUtils.getLogger().info("QICHENG_TERRACES PREFLIGHT {} soil columns with verified solid support",floors.size());
                return;
            }
            if(s.getTickCount()-start<100)return;
            int end=Math.min(index+128,plan.size());
            for(;index<end;index++){
                var p=plan.get(index);
                if(l.getBlockState(p.p)!=p.old||!l.setBlock(p.p,p.next,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))
                    throw new IllegalStateException("soil conflict "+p.p);
            }
            if(index<plan.size())return;
            for(var p:floors){
                var surface=l.getBlockState(p);var support=l.getBlockState(p.below());
                var head=l.getBlockState(p.above());var high=l.getBlockState(p.above(2));
                if(!(surface.is(Blocks.DIRT)||surface.is(Blocks.GRASS_BLOCK))||
                   !support.isCollisionShapeFullBlock(l,p.below())||
                   !head.getCollisionShape(l,p.above()).isEmpty()||
                   !high.getCollisionShape(l,p.above(2)).isEmpty())
                    throw new IllegalStateException("terrace readback "+p+" surface="+surface+" support="+support+" above="+head+" high="+high);
            }
            restoreRandom(s);
            player.getAbilities().invulnerable=oldInvulnerable;player.onUpdateAbilities();playerId=null;
            Files.writeString(RESULT,"VERIFIED "+floors.size()+" soil columns / "+plan.size()+" actual block edits\n");
            LogUtils.getLogger().info("QICHENG_TERRACES VERIFIED {} soil columns, {} edits; drainage band and wall preserved",floors.size(),plan.size());
            done=true;
        }catch(Exception ex){
            for(int i=index-1;i>=0;i--){var p=plan.get(i);if(l.getBlockState(p.p)==p.next||(p.next.is(Blocks.DIRT)&&l.getBlockState(p.p).is(Blocks.GRASS_BLOCK)))
                l.setBlock(p.p,p.old,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);}
            restore(s);
            done=true;
            try{Files.writeString(RESULT,"REFUSED "+ex+"\n");}catch(Exception ignored){}
            LogUtils.getLogger().warn("QICHENG_TERRACES REFUSED, rolled back {} blocks",index,ex);
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){restore(event.getServer());}
    private static void restoreRandom(net.minecraft.server.MinecraftServer server){
        if(pausedRandom){server.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(oldRandomTicks,server);pausedRandom=false;}
    }
    private static void restore(net.minecraft.server.MinecraftServer server){
        restoreRandom(server);
        if(shownDay){server.overworld().setDayTime(oldDay);shownDay=false;}
        if(playerId!=null){
            var p=server.getPlayerList().getPlayer(playerId);
            if(p!=null){p.getAbilities().invulnerable=oldInvulnerable;p.onUpdateAbilities();}
            playerId=null;
        }
    }
    private static void load(ServerLevel l)throws Exception{
        var m=Path.of("qicheng-east-terraces.tsv");
        if(Files.size(m)>80000)throw new IllegalArgumentException("oversized request");
        for(String line:Files.readAllLines(m)){
            var q=line.split("\t",-1);if(q.length!=4)throw new IllegalArgumentException("row");
            int x=Integer.parseInt(q[0]),z=Integer.parseInt(q[1]),h=Integer.parseInt(q[2]),y=Integer.parseInt(q[3]);
            boolean allowed=x>=MINX&&x<=MAXX&&((z>=12370&&z<=12393&&y==91)||(z>=12408&&z<=12431&&y==93));
            var floor=new BlockPos(x,y,z);
            if(!allowed||h<90||Math.abs(h-y)>2||!floors.add(floor))throw new IllegalArgumentException("outside terraces");
            int observed=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            // The saved audit proved this single prior Dirt placement became grass before
            // rollback. It is already at the intended height with a supported grass cap.
            if(x==-3966&&z==12370&&h==90&&y==91&&observed==91&&
                l.getBlockState(floor).is(Blocks.GRASS_BLOCK))h=observed;
            if(observed!=h)throw new IllegalStateException("terrain changed "+floor);
            int bottom=Math.min(h,y),top=Math.max(h,y)+2;
            for(int dy=1;dy<=2;dy++){
                var support=floor.atY(bottom-dy);var stable=l.getBlockState(support);
                if(!stable.isCollisionShapeFullBlock(l,support)||!stable.getFluidState().isEmpty()||l.getBlockEntity(support)!=null)
                    throw new IllegalStateException("missing solid support "+support+" below "+floor);
            }
            var above=Blocks.AIR.defaultBlockState();var soil=Blocks.DIRT.defaultBlockState();
            for(int yy=top;yy>=bottom;yy--){
                var p=floor.atY(yy);var b=l.getBlockState(p);
                if(l.getBlockEntity(p)!=null||!b.getFluidState().isEmpty()||
                    (yy<=h?!GROUND.contains(b.getBlock()):!(b.isAir()||herb(b))))throw new IllegalStateException("protected block "+p);
                if(yy>h&&yy<=y)for(var entity:l.getEntities((net.minecraft.world.entity.Entity)null,new AABB(p),e->e.isAlive()&&e.isPickable())){
                    if(entity instanceof Animal a&&ordinaryLivestock(a)&&!a.hasCustomName()&&!a.isPassenger()&&!a.isVehicle()&&guideToVerge(l,a,p))
                        throw new WaitForAnimal(p);
                    throw new IllegalStateException("fill path obstructed by "+entity.getType()+" at "+p);
                }
                if(yy<y&&yy<=h)continue;
                var next=yy<=y?soil:above;
                if(b!=next&&!(next.isAir()&&b.isAir()))plan.add(new Edit(p,b,next));
            }
        }
    }
    private static boolean ordinaryLivestock(Animal a){
        return a.getType()==EntityType.COW||a.getType()==EntityType.SHEEP||
               a.getType()==EntityType.PIG||a.getType()==EntityType.CHICKEN;
    }
    private static boolean inPlots(int x,int z) {
        return x>=MINX&&x<=MAXX&&((z>=12370&&z<=12393)||(z>=12408&&z<=12431));
    }
    private static boolean guideToVerge(ServerLevel l,Animal a,BlockPos p){
        for(int r=1;r<=20;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            if(Math.abs(dx)+Math.abs(dz)!=r)continue;
            int x=p.getX()+dx,z=p.getZ()+dz;
            if(x<MINX-3||x>MAXX+3||z<12366||z>12435||
               inPlots(x,z)||inPlots(x+1,z)||inPlots(x-1,z)||inPlots(x,z+1)||inPlots(x,z-1))continue;
            if(l.getChunkSource().getChunkNow(x>>4,z>>4)==null)continue;
            int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            var dst=new BlockPos(x,y,z);
            if(Math.abs(y-a.getY())<=2&&GROUND.contains(l.getBlockState(dst.below()).getBlock())&&
               l.getFluidState(dst).isEmpty()&&l.getBlockState(dst).getCollisionShape(l,dst).isEmpty()&&
               l.getBlockState(dst.above()).getCollisionShape(l,dst.above()).isEmpty()&&
               l.getEntities(a,new AABB(dst).inflate(.3),e->e.isAlive()&&e.isPickable()).isEmpty()){
                // If an ordinary farm animal repeatedly turns back, move that one living
                // animal a few blocks onto adjacent retained grass. Never modify named,
                // mounted or tamed creatures, nor excavate into an occupied fill column.
                a.getNavigation().stop();a.teleportTo(x+.5,y,z+.5);
                LogUtils.getLogger().info("QICHENG_TERRACES kept passive {} alive on adjacent grass {}",a.getType(),dst);
                return true;
            }
        }
        return false;
    }
    private static boolean herb(BlockState s) {
        return s.is(BlockTags.FLOWERS)||s.is(Blocks.SHORT_GRASS)||s.is(Blocks.TALL_GRASS)||s.is(Blocks.FERN)||s.is(Blocks.LARGE_FERN);
    }
}
