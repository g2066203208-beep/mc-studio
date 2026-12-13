package dev.realwalkers.worldgen;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A real masonry wall in the authorized Qicheng save, with a four-block-wide inner gallery. */
@EventBusSubscriber(modid="realwalkers")
public final class QichengWallCourse {
    static final Path RUN=Path.of(".jj-qicheng-wall.ready"), START=Path.of("qicheng-wall-walk.start"),
        COMPLETE=Path.of("qicheng-wall-walk.complete"), FAIL=Path.of("qicheng-wall-walk.failed");
    private static final Path TRACE=Path.of("qicheng-wall-walk.csv");
    static final int FLOOR=116;
    record Site(int x,int z,int depth,int h,boolean pier,boolean crest) {}
    record Change(BlockPos p,BlockState old,BlockState next) {}
    private static final Map<ChunkPos,List<Site>> sites=new LinkedHashMap<>();
    private static final Map<Long,Integer> depths=new HashMap<>();
    private static final List<Change> edits=new ArrayList<>();
    private static final Set<ChunkPos> temporaryTickets=new LinkedHashSet<>();
    static final List<BlockPos> corners=new ArrayList<>();
    private static Iterator<ChunkPos> chunkPlan;
    private static boolean readOnly;
    private static int step,built,arrival,planSize,traceTicks,lastMoveTick;
    private static double distance,px,py,pz;
    private static boolean qaApplied,priorInvulnerable,priorDayCycle;
    private static long priorDayTime;
    private static java.util.UUID qaPlayer;
    private static boolean done,walking,positioned;
    private static final int[][] RING={{-4240,12288},{-4208,12288},{-4208,12192},{-3888,12192},{-3888,12384},
        {-3904,12384},{-3904,12464},{-4240,12464},{-4240,12288}};

    @SubscribeEvent public static void server(ServerTickEvent.Post event) {
        if(done||!Boolean.getBoolean("realwalkers.qichengWallCourse")||!Files.isRegularFile(RUN))return;
        var s=event.getServer();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<100||
           !"Qicheng".equals(s.getWorldData().getLevelName()))return;
        var l=s.overworld();
        ServerPlayer p=s.getPlayerList().getPlayers().getFirst();
        if(l.getSeed()!=162601||l.getHeight()<1000||p.level()!=l||p.isSpectator()||p.getAbilities().flying)return;
        try {
            if(walking){checkLap(p,s.getTickCount());if(done)restoreWalkSettings(s);return;}
            if(chunkPlan==null) {
                readOnly=Boolean.getBoolean("realwalkers.qichengWallWalkOnly");
                load();
                chunkPlan=sites.keySet().iterator();
                LogUtils.getLogger().info("QICHENG_WALL PREPARING {} distinct columns, {} actual chunks",depths.size(),sites.size());
            }
            if(chunkPlan.hasNext()){
                var c=chunkPlan.next();
                if(!l.getForcedChunks().contains(c.toLong())){
                    l.getChunkSource().updateChunkForced(c,true);
                    temporaryTickets.add(c);
                }
                var actual=l.getChunk(c.x,c.z);
                if(!readOnly)for(var q:sites.get(c))planColumn(l,q);
                return;
            }
            if(!readOnly&&planSize==0) {
                if(edits.size()<38000||edits.size()>200000)throw new IllegalStateException("unexpected wall size "+edits.size());
                planSize=edits.size();
                LogUtils.getLogger().info("QICHENG_WALL PREFLIGHT approved {} existing-terrain block changes",planSize);
            }
            int end=Math.min(built+740,planSize);
            for(;built<end;built++) {
                var a=edits.get(built);
                if(l.getBlockState(a.p)!=a.old||
                   !l.setBlock(a.p,a.next,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))
                    throw new IllegalStateException("stale wall block "+a.p);
            }
            if(built<planSize)return;
            if(!positioned) {
                for(var a:edits)if(l.getBlockState(a.p)!=a.next)throw new IllegalStateException("wall readback "+a.p);
                for(var q:depths.entrySet()) {
                    var b=BlockPos.of(q.getKey()).atY(FLOOR);
                    if(!l.getBlockState(b).is(Blocks.STONE_BRICKS))throw new IllegalStateException("broken wall floor "+b);
                    if(q.getValue()>=2&&q.getValue()<=5&&
                      (!l.getBlockState(b.above()).getCollisionShape(l,b.above()).isEmpty()||
                       !l.getBlockState(b.above(2)).getCollisionShape(l,b.above(2)).isEmpty()))
                        throw new IllegalStateException("obstructed inner gallery "+b);
                }
                LogUtils.getLogger().info("QICHENG_WALL CHECKED readOnly={} changedBlocks={} continuousColumns={} deckY={}",readOnly,built,depths.size(),FLOOR);
                if(Boolean.getBoolean("realwalkers.qichengQuietWallWalk")){
                    qaApplied=true;qaPlayer=p.getUUID();priorInvulnerable=p.getAbilities().invulnerable;
                    priorDayCycle=s.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);priorDayTime=l.getDayTime();
                    s.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,s);
                    l.setDayTime(6000);
                    p.getAbilities().invulnerable=true;p.onUpdateAbilities();
                    LogUtils.getLogger().info("QICHENG_WALL daylight geometry QA, temporary player protection; no flight");
                }
                // The only repositioning is the setup at the wall start, before any recorded lap steps.
                var b=corners.getFirst();
                p.connection.teleport(b.getX()+.5,FLOOR+1,b.getZ()+.5,90,9);
                arrival=s.getTickCount()+55;
                positioned=true;
                return;
            }
            if(s.getTickCount()<arrival)return;
            var b=corners.getFirst();
            if(p.distanceToSqr(b.getX()+.5,FLOOR+1,b.getZ()+.5)>1.0||!p.onGround()) return;
            Files.writeString(TRACE,"tick,x,y,z,corner,grounded\n",StandardOpenOption.CREATE_NEW);
            px=p.getX();py=p.getY();pz=p.getZ();
            lastMoveTick=s.getTickCount();
            walking=true;
            Files.writeString(START,"1220 nominal blocks; no teleport after start\n",StandardOpenOption.CREATE_NEW);
            LogUtils.getLogger().info("QICHENG_WALL START walk at {},{},{}",px,py,pz);
            // Release preflight pinning. Actual player movement drives normal visible chunk loads.
            release(l);
        }catch(Exception ex){
            if(!positioned)for(int i=built-1;i>=0;i--){
                var a=edits.get(i);
                if(l.getBlockState(a.p)==a.next)l.setBlock(a.p,a.old,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            }
            release(l);restoreWalkSettings(s);done=true;
            LogUtils.getLogger().error("QICHENG_WALL FAILED built={} verified={}",built,positioned,ex);
            try{Files.writeString(FAIL,ex.toString()+"\n");}catch(Exception ignored){}
        }
    }
    private static void load() throws Exception{
        var m=Path.of("qicheng-wall-course.tsv");
        if(Files.size(m)>260000)throw new IllegalArgumentException("oversized manifest");
        for(String a:Files.readAllLines(m)){
            String[] t=a.split("\t",-1);if(t.length!=6)throw new IllegalArgumentException("malformed footprint");
            int x=Integer.parseInt(t[0]),z=Integer.parseInt(t[1]),d=Integer.parseInt(t[2]),h=Integer.parseInt(t[3]);
            if(!contains(x,z)||d!=nearestDepth(x,z)||d<1||d>6||h<65||h>113)
                throw new IllegalArgumentException("out of scope "+a);
            var p=new BlockPos(x,0,z);
            if(depths.put(p.asLong(),d)!=null)throw new IllegalArgumentException("duplicate");
            sites.computeIfAbsent(new ChunkPos(p),k->new ArrayList<>()).add(new Site(x,z,d,h,"1".equals(t[4]),"1".equals(t[5])));
        }
        if(depths.size()!=7344)throw new IllegalArgumentException("incomplete footprint");
        for(String line:Files.readAllLines(Path.of("qicheng-wall-waypoints.tsv"))){
            String[] t=line.split("\t",-1);
            var p=new BlockPos(Integer.parseInt(t[0]),0,Integer.parseInt(t[1]));
            if(!depths.containsKey(p.asLong()))throw new IllegalArgumentException("corner outside wall");
            corners.add(p);
        }
        if(corners.size()!=9||!corners.getFirst().equals(corners.getLast()))throw new IllegalArgumentException("open course");
    }
    private static boolean contains(int x,int z){
        return (x>=-4240&&x< -3904&&z>=12288&&z<12464)
            ||(x>=-4208&&x< -3888&&z>=12192&&z<12384);
    }
    private static int nearestDepth(int x,int z){
        for(int d=1;d<=6;d++)for(int i=-d;i<=d;i++)for(int j=-d;j<=d;j++)
            if(Math.max(Math.abs(i),Math.abs(j))==d&&!contains(x+i,z+j))return d;
        return 0;
    }
    private static void planColumn(ServerLevel l,Site q){
        int ground=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,q.x,q.z)-1;
        if(ground>113||ground<64||ground>q.h+1||q.h-ground>12)throw new IllegalStateException("terrain mismatch "+q+" "+ground);
        int top=q.depth==1?(q.crest?119:118):(q.depth==6?117:116);
        int first=q.pier?ground+1:115;
        for(int y=first;y<=top;y++){
            var p=new BlockPos(q.x,y,q.z);
            var state=l.getBlockState(p);
            if(l.getBlockEntity(p)!=null||!state.getFluidState().isEmpty()||state.is(Blocks.STONE_BRICKS))
                throw new IllegalStateException("protected/previous wall block "+p);
            if(!state.isAir()&&state.isCollisionShapeFullBlock(l,p)){
                if(y<115)continue;  // native rock/log can remain below protected masonry
                throw new IllegalStateException("unexpected solid corridor obstacle "+p);
            }
            Block next=(y>=115||q.depth!=1)?Blocks.STONE_BRICKS:
                (y<=ground+2||y%12==0?Blocks.POLISHED_ANDESITE:Blocks.STONE_BRICKS);
            edits.add(new Change(p,state,next.defaultBlockState()));
        }
    }
    private static void release(ServerLevel l){for(var p:temporaryTickets)l.getChunkSource().updateChunkForced(p,false);temporaryTickets.clear();}
    @SubscribeEvent public static void stopping(ServerStoppingEvent e){restoreWalkSettings(e.getServer());}
    private static void restoreWalkSettings(net.minecraft.server.MinecraftServer s){
        if(!qaApplied)return;
        s.overworld().setDayTime(priorDayTime);
        s.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(priorDayCycle,s);
        var player=s.getPlayerList().getPlayer(qaPlayer);
        if(player!=null){player.getAbilities().invulnerable=priorInvulnerable;player.onUpdateAbilities();}
        qaApplied=false;
        LogUtils.getLogger().info("QICHENG_WALL restored normal world time and movement protection");
    }
    private static void checkLap(ServerPlayer p,int tick) throws Exception {
        double x=p.getX(),y=p.getY(),z=p.getZ(),d=Math.hypot(x-px,z-pz);
        if(d>12.0||Math.abs(y-(FLOOR+1))>.49||Math.abs(py-y)>.49)
            throw new IllegalStateException("walk departed gallery or discontinuous at "+x+","+y+","+z);
        if(d>.01)lastMoveTick=tick;
        if(tick-lastMoveTick>440||++traceTicks>16000)throw new IllegalStateException("walk stalled or exceeded time budget");
        double oldX=px,oldZ=pz;
        distance+=d;px=x;py=y;pz=z;
        if(traceTicks%8==0)Files.writeString(TRACE,tick+","+x+","+y+","+z+","+step+","+p.onGround()+"\n",StandardOpenOption.APPEND);
        if(step+1>=corners.size())return;
        var target=corners.get(step+1);
        double tx=target.getX()+.5,tz=target.getZ()+.5;
        double now=Math.hypot(tx-x,tz-z);
        double t=d==0?0:Math.max(0,Math.min(1,((tx-oldX)*(x-oldX)+(tz-oldZ)*(z-oldZ))/(d*d)));
        double nearest=Math.hypot(tx-(oldX+t*(x-oldX)),tz-(oldZ+t*(z-oldZ)));
        if((step==7 ? now>.8 : nearest>1.22)||!p.onGround())return;
        step++;
        LogUtils.getLogger().info("QICHENG_WALL CORNER {}/8 distance={} at {},{},{}",step,distance,x,y,z);
        p.displayClientMessage(Component.literal("城墙巡道 "+step+" / 8"),true);
        if(step==8){
            if(distance<1214)throw new IllegalStateException("insufficient native walking distance "+distance);
            Files.writeString(TRACE,tick+","+x+","+y+","+z+","+step+","+p.onGround()+"\n",StandardOpenOption.APPEND);
            Files.writeString(COMPLETE,"ground lap "+distance+" blocks, 8/8, returned to start\n");
            LogUtils.getLogger().info("QICHENG_WALL WALK_COMPLETE grounded path {} blocks, returned to start",distance);
            done=true;
        }
    }
}
