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

/** Qicheng-only, bounded paved streets, district floors and structural wall footings. Never move the wall. */
@EventBusSubscriber(modid="aeroprobe")
public final class QichengStreets {
    private static final Path ARM=Path.of(".jj-qicheng-streets.ready");
    private static final Path GO=Path.of(".jj-qicheng-streets.build");
    private static final boolean DISTRICT=Boolean.getBoolean("realwalkers.qichengStreetsDistrict");
    private static final Path PLAN=Path.of(DISTRICT?"qicheng-streets-district.tsv":"qicheng-streets.tsv");
    private static final boolean REPAIR=Boolean.getBoolean("realwalkers.qichengStreetsRepair");
    private static final Path PRIMARY_AUDIT=Path.of("qicheng-streets-physical.tsv");
    private static final Path AUDIT=DISTRICT?Path.of("qicheng-streets-district-physical.tsv"):REPAIR?Path.of("qicheng-streets-repair-physical.tsv"):PRIMARY_AUDIT;
    private static final Path RESULT=Path.of(DISTRICT?"qicheng-streets-district-summary.txt":REPAIR?"qicheng-streets-repair-summary.txt":"qicheng-streets-summary.txt");
    private static final int MIN_X=-4240, MIN_Z=12192, WIDTH=352, AREA=91392;
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final Set<Block> GROUND=Set.of(Blocks.GRASS_BLOCK,Blocks.DIRT,Blocks.COARSE_DIRT,
        Blocks.STONE,Blocks.ANDESITE,Blocks.DIORITE,Blocks.GRANITE,Blocks.TUFF,Blocks.CALCITE,
        Blocks.SAND,Blocks.SANDSTONE,Blocks.RED_SAND,Blocks.RED_SANDSTONE,Blocks.COAL_ORE);
    private static final Set<Block> HERBS=Set.of(Blocks.SHORT_GRASS,Blocks.TALL_GRASS,Blocks.FERN,
        Blocks.LARGE_FERN,Blocks.SUNFLOWER,Blocks.ROSE_BUSH,Blocks.LILAC,Blocks.PEONY);
    private static final ArrayDeque<Row> TODO=new ArrayDeque<>();
    private static final List<Row> retry=new ArrayList<>();
    private static BufferedWriter audit;
    private static ServerPlayer camera;
    private static ServerLevel world;
    private static Vec3 oldPos;
    private static GameType oldMode;
    private static float oldYaw,oldPitch;
    private static long oldDay,oldTick,readyTick;
    private static int randomTicks, edited, blocks, blocked, waitingRounds, pass;
    private static boolean pausedRandom,done,overhead,settled;
    private static int appliedTick, roadColumns, foundationColumns;
    private record Row(int x,int z,int old,int goal,int kind) {}
    private record Edit(BlockPos pos,BlockState from,BlockState to) {}
    private QichengStreets() {}

    @SubscribeEvent public static void tick(ServerTickEvent.Post ev) {
        if(done||!Boolean.getBoolean("realwalkers.qichengStreets"))return;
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
                world=l;camera=p;oldPos=p.position();oldMode=p.gameMode.getGameModeForPlayer();
                oldYaw=p.getYRot();oldPitch=p.getXRot();oldDay=l.getDayTime();oldTick=l.getGameTime();
                p.setGameMode(GameType.SPECTATOR);l.setDayTime(3700);
                p.connection.teleport(-4064,425,12328,180f,89.99f);
                overhead=true;
                LogUtils.getLogger().info("QICHENG_STREETS OVERHEAD {} planned columns, historic wall crest and route preserved",TODO.size());
                return;
            }
            if(settled){
                long dt=l.getGameTime()-readyTick;
                if(dt>=80&&dt<260&&dt%2==0){
                    double t=(dt-80)/180.0;t=t*t*(3-2*t);
                    p.connection.teleport(-4064-10*t,425-226*t,12328-56*t,(float)(180-180*t),(float)(89.99-38*t));
                }
                if(dt>=360)finish(server,"APPLIED");
                return;
            }
            if(!Files.isRegularFile(GO))return;
            if(!pausedRandom){
                randomTicks=server.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
                server.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0,server);
                pausedRandom=true;
                LogUtils.getLogger().info("QICHENG_STREETS EARTHWORK START");
            }
            // Hard cap per game tick; skip rather than synchronously generate terrain.
            final int cap=72;
            for(int i=0;i<cap&&!TODO.isEmpty();i++){
                var r=TODO.removeFirst();
                if(l.getChunkSource().getChunkNow(r.x>>4,r.z>>4)==null){retry.add(r);continue;}
                int count=r.kind==7?footing(l,r):apply(l,r);
                if(count==-2){retry.add(r);continue;}
                if(count<0){blocked++;write(r,"protected",0);}
                else {edited++;blocks+=count;if(r.kind==7)foundationColumns++;else roadColumns++;write(r,"verified",count);}
            }
            if(++appliedTick%40==0){
                audit.flush();
                LogUtils.getLogger().info("QICHENG_STREETS {} columns / {} blocks, {} remaining",edited,blocks,TODO.size()+retry.size());
            }
            if(!TODO.isEmpty())return;
            if(!retry.isEmpty()&&pass<7){
                if(++waitingRounds<20)return;
                TODO.addAll(retry);retry.clear();pass++;waitingRounds=0;return;
            }
            for(var r:retry){blocked++;write(r,"occupied_or_not_loaded",0);}
            retry.clear();
            audit.flush();settled=true;readyTick=l.getGameTime();
            LogUtils.getLogger().info("QICHENG_STREETS APPLIED {} physically verified columns / {} edits ; {} left protected",edited,blocks,blocked);
        }catch(Exception e){
            LogUtils.getLogger().error("QICHENG_STREETS halted for safety",e);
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
        if(Files.size(PLAN)>440000)throw new IOException("oversized plan");
        var ring=new BitSet(AREA+5000);
        int n=0;
        var bases=new ArrayList<Row>();
        for(String line:Files.readAllLines(Path.of("qicheng-wall-course.tsv"))){
            String[] a=line.split("\\s+");
            if(a.length!=6)throw new IOException("bad wall row");
            int x=Integer.parseInt(a[0]),z=Integer.parseInt(a[1]),d=Integer.parseInt(a[2]),ground=Integer.parseInt(a[3]);n++;
            if(!inside(x,z))throw new IOException("wall row outside city");
            ring.set(intKey(x,z));
            if(d==6){
                if(ground<64||ground>112)throw new IOException("wall ground unknown");
                bases.add(new Row(x,z,ground,114,7));
            }
        }
        if(n!=7344||bases.size()!=1204)throw new IOException("wall manifest not verified");
        var seen=new BitSet(AREA+5000);
        for(String line:Files.readAllLines(PLAN)){
            String[] a=line.split("\t");
            if(a.length!=5)throw new IOException("bad row");
            var r=new Row(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]),Integer.parseInt(a[3]),Integer.parseInt(a[4]));
            if(!inside(r.x,r.z)||ring.get(intKey(r.x,r.z))||r.old<85||r.old>112||
               r.goal<85||Math.abs(r.old-r.goal)>4||r.kind<1||r.kind>6||seen.get(intKey(r.x,r.z)))
                throw new IOException("unsafe paving row: "+r);
            if(r.x>=-4003&&r.x<-3930&&r.z>=12367&&r.z<12434)throw new IOException("retained crop shelves");
            seen.set(intKey(r.x,r.z));TODO.add(r);
        }
        if(TODO.size()<5000||TODO.size()>18000)throw new IOException("unexpected city plan size");
        if(!DISTRICT)TODO.addAll(bases);
        if(DISTRICT){
            var older=new BitSet(AREA+5000);
            for(String line:Files.readAllLines(Path.of("qicheng-streets.tsv"))){
                String[] c=line.split("\t");
                int x=Integer.parseInt(c[0]),z=Integer.parseInt(c[1]);
                if(inside(x,z))older.set(intKey(x,z));
            }
            for(var r:TODO)if(older.get(intKey(r.x,r.z)))throw new IOException("existing paved trunk obstructed");
        }
        if(REPAIR){
            var gaps=new BitSet(AREA+5000);
            for(String line:Files.readAllLines(PRIMARY_AUDIT)){
                String[] c=line.split("\t");
                if(c.length!=7)throw new IOException("incomplete original audit");
                int x=Integer.parseInt(c[0]),z=Integer.parseInt(c[1]);
                if(inside(x,z)&&!"verified".equals(c[4]))gaps.set(intKey(x,z));
            }
            TODO.removeIf(row->!gaps.get(intKey(row.x,row.z)));
            if(TODO.size()>400)throw new IOException("repair must be limited to logged omissions");
        }
    }

    private static boolean ramp(Row r){return r.kind==5||r.kind==6;}
    private static BlockState surface(Row r){return switch(r.kind){
        case 2,4,6 -> Blocks.POLISHED_ANDESITE.defaultBlockState();
        case 3 -> Blocks.STONE_BRICKS.defaultBlockState();
        default -> Blocks.SMOOTH_STONE.defaultBlockState();
    };}

    private static int footing(ServerLevel l,Row r){
        final var cap=new BlockPos(r.x,115,r.z);
        if(!l.getBlockState(cap).is(Blocks.STONE_BRICKS)||!l.getBlockState(cap.above()).is(Blocks.STONE_BRICKS))return -1;
        var changes=new ArrayList<Edit>(42);
        int ground=r.old;
        for(int y=114;y>=r.old-3;y--){
            var pos=cap.atY(y);var state=l.getBlockState(pos);
            if(!state.getFluidState().isEmpty()||l.getBlockEntity(pos)!=null)return -1;
            if(state.is(Blocks.STONE_BRICKS)||state.is(Blocks.POLISHED_ANDESITE))continue;
            if(GROUND.contains(state.getBlock())){
                ground=y;break;
            }
            if(!state.isAir()&&!herb(state))return -1;
            if(y==r.old-3)return -1;
            var next=(y<=r.old+2?Blocks.POLISHED_ANDESITE:Blocks.STONE_BRICKS).defaultBlockState();
            changes.add(new Edit(pos,state,next));
        }
        var foot=cap.atY(ground);
        if(!GROUND.contains(l.getBlockState(foot).getBlock()))return -1;
        if(!l.getBlockState(foot.below()).isCollisionShapeFullBlock(l,foot.below())||
           !l.getFluidState(foot.below()).isEmpty()||l.getBlockEntity(foot.below())!=null)return -1;
        if(!changes.isEmpty()){
            var area=new AABB(r.x-.22,ground+1,r.z-.22,r.x+1.22,115,r.z+1.22);
            if(!l.getEntitiesOfClass(LivingEntity.class,area,e->e.isAlive()&&!e.isSpectator()).isEmpty())return -2;
        }
        int done=0;
        try{
            // Fill from the bearing ground upward, never alter existing blocks of the wall.
            for(int i=changes.size()-1;i>=0;i--){
                var e=changes.get(i);
                if(l.getBlockState(e.pos)!=e.from||!l.setBlock(e.pos,e.to,FLAGS))throw new IllegalStateException("footing conflict");
                done++;
            }
            for(int y=ground+1;y<=115;y++){
                var b=cap.atY(y);var s=l.getBlockState(b);
                if(!s.is(Blocks.STONE_BRICKS)&&!s.is(Blocks.POLISHED_ANDESITE))throw new IllegalStateException("unbonded footing");
            }
            return done;
        }catch(RuntimeException e){
            for(int j=changes.size()-done;j<changes.size();j++){
                var change=changes.get(j);
                if(l.getBlockState(change.pos)==change.to)l.setBlock(change.pos,change.from,FLAGS);
            }
            return -1;
        }
    }

    private static int apply(ServerLevel l,Row r) {
        var pos=new BlockPos(r.x,r.goal,r.z);
        int top=l.getHeight(Heightmap.Types.WORLD_SURFACE,r.x,r.z)-1;
        int ground=top;
        while(ground>=r.old && herb(l.getBlockState(pos.atY(ground))))ground--;
        if(ground!=r.old)return -1;
        int bottom=Math.min(r.old,r.goal),upper=Math.max(top,r.goal+(ramp(r)?3:2));
        if(upper>r.old+7)return -1;
        for(int depth=1;depth<=2;depth++){
            var at=pos.atY(bottom-depth);var support=l.getBlockState(at);
            if(!support.isCollisionShapeFullBlock(l,at)||!support.getFluidState().isEmpty()||l.getBlockEntity(at)!=null)return -1;
        }
        // Do not bury, drop or move wildlife, villagers, players or other living entities.
        var occupied=new AABB(r.x-.20,bottom,r.z-.20,r.x+1.20,upper+1,r.z+1.20);
        var occupiedNow=l.getEntitiesOfClass(LivingEntity.class,occupied,e->e.isAlive()&&!e.isSpectator());
        if(!occupiedNow.isEmpty()){
            if(REPAIR||DISTRICT)for(var creature:occupiedNow)if(creature instanceof net.minecraft.world.entity.animal.Animal a&&
               !a.isPassenger()&&!a.isVehicle()&&!a.hasCustomName())guideClear(l,a,r);
            return -2;
        }
        var changes=new ArrayList<Edit>(7);
        for(int y=upper;y>=bottom;y--){
            var at=pos.atY(y);var s=l.getBlockState(at);
            if(l.getBlockEntity(at)!=null||!s.getFluidState().isEmpty()||
               (y<=r.old?!GROUND.contains(s.getBlock()):!s.isAir()&&!herb(s)))return -1;
            var next=y==r.goal+1&&ramp(r)?Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState():
                y>r.goal?Blocks.AIR.defaultBlockState():y==r.goal?surface(r):Blocks.DIRT.defaultBlockState();
            if(s!=next&&!(s.isAir()&&next.isAir()))changes.add(new Edit(at,s,next));
        }
        int i=0;
        try {
            for(;i<changes.size();i++){
                var e=changes.get(i);
                if(l.getBlockState(e.pos)!=e.from||!l.setBlock(e.pos,e.to,FLAGS))throw new IllegalStateException("conflict");
            }
            if(l.getBlockState(pos)!=surface(r)||
                !l.getBlockState(pos.below()).isCollisionShapeFullBlock(l,pos.below())||
                (ramp(r)?!l.getBlockState(pos.above()).is(Blocks.POLISHED_ANDESITE_SLAB):
                    !l.getBlockState(pos.above()).getCollisionShape(l,pos.above()).isEmpty())||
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
    private static void guideClear(ServerLevel l,net.minecraft.world.entity.animal.Animal a,Row r){
        if(a.getType()!=net.minecraft.world.entity.EntityType.COW&&a.getType()!=net.minecraft.world.entity.EntityType.SHEEP&&
           a.getType()!=net.minecraft.world.entity.EntityType.CHICKEN&&a.getType()!=net.minecraft.world.entity.EntityType.PIG)return;
        for(int d=4;d<=10;d++)for(int[] v:new int[][]{{d,0},{-d,0},{0,d},{0,-d}}){
            int x=r.x+v[0],z=r.z+v[1];
            if(!inside(x,z)||l.getChunkSource().getChunkNow(x>>4,z>>4)==null)continue;
            int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            var dest=new BlockPos(x,y,z);
            if(Math.abs(a.getY()-y)>2||!GROUND.contains(l.getBlockState(dest.below()).getBlock())||
               !l.getFluidState(dest).isEmpty()||!l.getBlockState(dest).getCollisionShape(l,dest).isEmpty())continue;
            if(a.getNavigation().moveTo(x+.5,y,z+.5,.9))return;
        }
    }
    private static boolean herb(BlockState b){return HERBS.contains(b.getBlock())||b.is(BlockTags.FLOWERS);}
    private static void write(Row row,String status,int edits) throws IOException {
        audit.write(row.x+"\t"+row.z+"\t"+row.old+"\t"+row.goal+"\t"+status+"\t"+edits+"\t"+row.kind+"\n");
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
            if(!Files.exists(RESULT))Files.writeString(RESULT,state+" columns="+edited+" blocks="+blocks+
                " paving="+roadColumns+" feet="+foundationColumns+" protected_or_unloaded="+blocked+" queue="+(TODO.size()+retry.size())+"\n");
        }catch(IOException e){LogUtils.getLogger().error("QICHENG_STREETS report",e);}
        LogUtils.getLogger().info("QICHENG_STREETS RESULT {} {} {} {} normal camera restored",state,edited,blocks,blocked);
    }
    @SubscribeEvent public static void stopping(ServerStoppingEvent e){
        if(camera!=null)finish(e.getServer(),"STOPPED");
    }
}
