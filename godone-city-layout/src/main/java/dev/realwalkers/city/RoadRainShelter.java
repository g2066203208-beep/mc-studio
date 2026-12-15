package dev.realwalkers.city;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

final class RoadRainShelter {
    static final RoadRainShelter NONE=new RoadRainShelter(Map.of());
    private record Site(BlockPos feet,BlockPos entrance){}
    private final Map<Integer,List<Site>> byRow;
    private RoadRainShelter(Map<Integer,List<Site>> byRow){this.byRow=byRow;}
    static RoadRainShelter read(Path path,int y,int north,int south,IntUnaryOperator center) throws IOException {
        if(!Files.isRegularFile(path)||Files.size(path)>4096)return NONE;
        var rows=Files.readAllLines(path);
        if(rows.size()>65||rows.isEmpty()||!rows.getFirst().equals("x\tz"))throw new IOException("invalid shelter manifest");
        Map<Integer,List<Site>> index=new HashMap<>();
        var seen=new java.util.HashSet<BlockPos>();
        for(int i=1;i<rows.size();i++){
            var fields=rows.get(i).split("\\t",-1);
            if(fields.length!=2)throw new IOException("invalid shelter row");
            int x,z;
            try{x=Integer.parseInt(fields[0]);z=Integer.parseInt(fields[1]);}
            catch(NumberFormatException e){throw new IOException("invalid shelter coordinates",e);}
            if(z<north+18||z>south-18)throw new IOException("shelter too close to gate or outside route");
            int median=center.applyAsInt(z);
            long offset=(long)x-median;
            if(Math.abs(offset)<6||Math.abs(offset)>10)throw new IOException("shelter outside signed route shoulder range");
            var feet=new BlockPos(x,y,z);
            if(!seen.add(feet))throw new IOException("duplicate shelter");
            var entrance=new BlockPos(x-Long.signum(offset),y,z);
            index.computeIfAbsent(z>>4,j->new ArrayList<>()).add(new Site(feet,entrance));
        }
        index.replaceAll((j,sites)->List.copyOf(sites));
        return new RoadRainShelter(Map.copyOf(index));
    }
    private static boolean walkable(ServerLevel level,BlockPos p){
        var chunk=level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);
        if(chunk==null)return false;
        var below=p.below();
        return chunk.getBlockState(below).isFaceSturdy(level,below,Direction.UP)
            &&chunk.getFluidState(p).isEmpty()&&chunk.getFluidState(p.above()).isEmpty()
            &&chunk.getBlockState(p).getCollisionShape(level,p).isEmpty()
            &&chunk.getBlockState(p.above()).getCollisionShape(level,p.above()).isEmpty();
    }
    private static boolean valid(ServerLevel level,Site s){
        if(!walkable(level,s.feet)||!walkable(level,s.entrance))return false;
        var chunk=level.getChunkSource().getChunkNow(s.feet.getX()>>4,s.feet.getZ()>>4);
        if(chunk==null)return false;
        for(int gap=2;gap<=5;gap++){
            var p=s.feet.above(gap);
            if(chunk.getBlockState(p).isFaceSturdy(level,p,Direction.DOWN))return !level.canSeeSky(s.feet);
        }
        return false;
    }
    private static double distance(FlatRoadPedestrian npc,BlockPos p){
        return npc.distanceToSqr(p.getX()+.5,p.getY(),p.getZ()+.5);
    }
    private static AABB bay(Site site) {
        return new AABB(site.feet).inflate(.35,1,.35);
    }
    private static boolean free(ServerLevel level,Site site,FlatRoadPedestrian npc){
        return level.getEntitiesOfClass(FlatRoadPedestrian.class,bay(site),
            n->n!=npc&&n.isAlive()).isEmpty();
    }
    private List<Site> candidates(FlatRoadPedestrian npc){
        var choices=new ArrayList<Site>();
        int row=npc.getBlockZ()>>4;
        for(int a=row-1;a<=row+1;a++)for(var site:byRow.getOrDefault(a,List.of())){
            if(distance(npc,site.feet)<=NpcDailyIntent.REACH*NpcDailyIntent.REACH)choices.add(site);
        }
        choices.sort(Comparator.comparingDouble((Site s)->distance(npc,s.feet)).thenComparingLong(s->s.feet.asLong()));
        return choices;
    }
    static final class Session {
        private Site target;
        private boolean sheltered;
        private long abortAt,retryAfter,rejoinUntil;
        private BlockPos rejoin;
        boolean reset(){
            boolean active=target!=null||rejoin!=null;target=null;sheltered=false;rejoin=null;return active;
        }
        private boolean beginRejoin(ServerLevel level,FlatRoadPedestrian npc,long tick){
            int x=npc.getBlockX(), z=npc.getBlockZ();
            if(Math.abs(x-FlatTradeRoadGeometry.centerX(z))<=3)return false;
            int side=Integer.signum(x-FlatTradeRoadGeometry.centerX(z));
            for(int dz:new int[]{0,1,-1,2,-2}){
                var feet=new BlockPos(FlatTradeRoadGeometry.centerX(z+dz)+side*2,npc.getBlockY(),z+dz);
                if(!walkable(level,feet))continue;
                var path=npc.getNavigation().createPath(feet,0);
                if(path==null||!path.canReach()||path.getNodeCount()>32)continue;
                boolean loaded=true;
                for(int i=0;i<path.getNodeCount();i++){
                    var n=path.getNode(i);
                    if(Math.abs(n.x-x)>14||Math.abs(n.z-z)>8||level.getChunkSource().getChunkNow(n.x>>4,n.z>>4)==null){loaded=false;break;}
                }
                if(loaded&&npc.getNavigation().moveTo(path,1.0)){
                    rejoin=feet;rejoinUntil=tick+180;return true;
                }
            }
            return false;
        }
        /** Called only for active feet-on-road civilian context; no tickets or teleport. */
        boolean tick(RoadRainShelter registry,ServerLevel level,FlatRoadPedestrian npc){
            long tick=level.getGameTime();
            if(rejoin!=null){
                if(npc.getTarget()!=null||tick>=rejoinUntil||distance(npc,rejoin)<.81||npc.getNavigation().isDone()){
                    rejoin=null;npc.getNavigation().stop();return false;
                }
                return true;
            }
            if(target!=null){
                if(!level.isRaining()&&npc.getTarget()==null){
                    reset();npc.getNavigation().stop();retryAfter=tick+NpcDailyIntent.PERIOD*3;
                    if(beginRejoin(level,npc,tick))return true;
                    return false;
                }
                if(npc.getTarget()!=null||(!sheltered&&tick>=abortAt)){
                    reset();npc.getNavigation().stop();retryAfter=tick+NpcDailyIntent.PERIOD*3;return false;
                }
                if(!NpcDailyIntent.due(npc.getUUID(),tick))return true;
                if(!valid(level,target)||!free(level,target,npc)){
                    reset();npc.getNavigation().stop();retryAfter=tick+NpcDailyIntent.PERIOD*3;return false;
                }
                if(distance(npc,target.feet)<.64&&npc.onGround()){
                    sheltered=true;npc.getNavigation().stop();return true;
                }
                if(sheltered||npc.getNavigation().isDone()){
                    reset();retryAfter=tick+NpcDailyIntent.PERIOD*3;return false;
                }
                return true;
            }
            if(registry.byRow.isEmpty()||tick<retryAfter||!level.isRaining()||!npc.onGround()
                ||!NpcDailyIntent.due(npc.getUUID(),tick)||npc.getTarget()!=null
                ||!level.isRainingAt(npc.blockPosition()))return false;
            retryAfter=tick+NpcDailyIntent.PERIOD*3;
            for(var site:registry.candidates(npc)){
                if(!valid(level,site)||!free(level,site,npc))continue;
                if(NpcDailyIntent.choose(NpcDailyIntent.Role.FOOT_TRAVELER,true,true,true,false,false)
                    !=NpcDailyIntent.Intent.SEEK_SHELTER)continue;
                var path=npc.getNavigation().createPath(site.feet,0);
                if(path==null||!path.canReach()||path.getNodeCount()>64)continue;
                boolean loadedRoute=true;
                for(int i=0;i<path.getNodeCount();i++){
                    var node=path.getNode(i);
                    if(Math.abs((long)node.x-npc.getBlockX())>15||Math.abs((long)node.z-npc.getBlockZ())>15||
                        level.getChunkSource().getChunkNow(node.x>>4,node.z>>4)==null){loadedRoute=false;break;}
                }
                if(!loadedRoute||!npc.getNavigation().moveTo(path,.88))continue;
                target=site;abortAt=tick+240;return true;
            }
            return false;
        }
    }
}
