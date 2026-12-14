package dev.realwalkers;

import com.mojang.logging.LogUtils;
import dev.realwalkers.transport.Handcart;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Low-count native Godone travelers on the installed intercity pavement. No chunk tickets or position writes after spawning. */
@EventBusSubscriber(modid="realwalkers")
public final class RoadTravelers {
    public static final String TRIP="GodoneIntercityTrip", MODE="GodoneIntercityMode",
        INDEX="GodoneIntercityIndex", DIRECTION="GodoneIntercityDirection";
    private static final String MEMBER="GodoneIntercityMember", TARGET="GodoneIntercityTarget";
    private static final int VISIBILITY=86, NEAR_SPAWN=27, MAX_LIVE=9, MAX_PATHS=2;
    private static final List<Slot> schedule=List.of(new Slot("qicheng-couriers",.035,2,1,"foot"),
        new Slot("qicheng-walker",.095,1,1,"foot"),new Slot("marsh-friends",.46,2,-1,"foot"),
        new Slot("mech-walker",.90,1,-1,"foot"),new Slot("mech-couriers",.945,2,-1,"foot"),
        new Slot("intercity-quartermaster",.61,1,1,"handcart"));
    private static final List<Slot> QA=List.of(new Slot("qa-friends",.034,2,1,"foot"),
        new Slot("qa-solitary",.055,1,-1,"foot"),new Slot("qa-hauler",.050,1,-1,"handcart"));
    private record Slot(String key,double start,int size,int dir,String kind) {}
    private record Goal(int index,BlockPos feet) {}
    private static List<BlockPos> road=List.of();
    private static final Map<UUID,Walker> live=new LinkedHashMap<>();
    private static final Set<UUID> admitted=new HashSet<>();
    private static final Map<UUID,Long> retries=new HashMap<>();
    private static Path roster;
    private static long latestSpawn, nextProbePrint, pathQueries;
    private RoadTravelers(){}
    public static boolean ownsMotion(Walker walker){return !walker.getPersistentData().getString(TRIP).isEmpty();}
    public static List<BlockPos> registeredRoad(){return road;}

    @SubscribeEvent public static void start(ServerStartedEvent event){
        road=List.of();live.clear();admitted.clear();retries.clear();latestSpawn=0;nextProbePrint=0;pathQueries=0;
        if(!Boolean.getBoolean("godone.intercityTravelers"))return;
        var s=event.getServer();var root=s.getWorldPath(LevelResource.ROOT).resolve("data");
        roster=root.resolve("godone-intercity-admitted.tsv");
        try {
            var lines=root.resolve("godone-intercity-road.tsv");
            if(!Files.isRegularFile(lines)||Files.size(lines)>220000)return;
            var p=new ArrayList<BlockPos>();
            for(String row:Files.readAllLines(lines)){
                if(row.isBlank()||row.startsWith("#"))continue;
                String[] f=row.split("\t");
                if(f.length!=3||p.size()>=9000)throw new IllegalArgumentException("bad road sample");
                BlockPos pt=new BlockPos(Integer.parseInt(f[0]),Integer.parseInt(f[1]),Integer.parseInt(f[2]));
                if(!p.isEmpty()&&p.getLast().distSqr(pt)>17)throw new IllegalArgumentException("discontinuous registered road "+pt);
                p.add(pt);
            }
            if(p.size()<8)throw new IllegalArgumentException("road has too few points");
            if(Files.isRegularFile(roster))for(String row:Files.readAllLines(roster))if(!row.isBlank())admitted.add(UUID.fromString(row));
            road=List.copyOf(p);
            LogUtils.getLogger().info("GODONE_INTERCITY_TRAFFIC points={} permanent roster={} max paths/tick slice={}",road.size(),admitted.size(),MAX_PATHS);
        }catch(Exception ex){LogUtils.getLogger().warn("Godone intercity travelers disabled",ex);}
    }
    @SubscribeEvent public static void add(EntityJoinLevelEvent event){
        if(event.getLevel() instanceof ServerLevel && event.getEntity() instanceof Walker w&&ownsMotion(w))live.put(w.getUUID(),w);
    }
    @SubscribeEvent public static void remove(EntityLeaveLevelEvent event){
        if(event.getLevel() instanceof ServerLevel && event.getEntity() instanceof Walker w&&ownsMotion(w)){
            live.remove(w.getUUID(),w);retries.remove(w.getUUID());
        }
    }
    @SubscribeEvent public static void died(LivingDeathEvent event){
        if(event.getEntity().level() instanceof ServerLevel&&event.getEntity() instanceof Walker w&&ownsMotion(w)){
            if(admitted.remove(w.getUUID()))saveRoster();
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){saveRoster();}

    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var server=event.getServer();var level=server.overworld();int t=server.getTickCount();
        if(road.isEmpty()||t%6!=0)return;
        int remaining=MAX_PATHS;
        for(var w:new ArrayList<>(live.values())){
            if(!w.isAlive()||w.level()!=level||w.isPassenger())continue;
            var mode=w.getPersistentData().getString(MODE);
            if(!"foot".equals(mode)&&!"handcart".equals(mode))continue;
            if("handcart".equals(mode)&&!Handcart.towReady(level,w)){w.getNavigation().stop();continue;}
            if(!hasAudience(level,w.position(),false)){if(!w.getNavigation().isDone())w.getNavigation().stop();continue;}
            if(remaining>0&&step(level,w,t))remaining--;
        }
        if(t%60==0 && t-latestSpawn>=(Boolean.getBoolean("godone.intercityTrafficProbe")?60:140) && live.size()<MAX_LIVE &&
                (server.getCurrentSmoothedTickTime()<48||Boolean.getBoolean("godone.intercityTrafficProbe"))){
            var table=Boolean.getBoolean("godone.intercityTrafficProbe")?QA:schedule;
            int shift=Boolean.getBoolean("godone.intercityTrafficProbe")?0:level.random.nextInt(table.size());
            for(int i=0;i<table.size();i++){
                Slot slot=table.get((i+shift)%table.size());
                if(live.size()+slot.size<=MAX_LIVE && trySpawn(level,slot)){latestSpawn=t;break;}
            }
        }
        if(Boolean.getBoolean("godone.intercityTrafficProbe")&&t>=nextProbePrint){
            nextProbePrint=t+120;
            LogUtils.getLogger().info("GODONE_INTERCITY_TRAFFIC live={} queries={} mspt={}",live.size(),pathQueries,server.getCurrentSmoothedTickTime());
        }
    }
    private static boolean hasAudience(ServerLevel level,Vec3 here,boolean spawn){
        boolean near=false;
        for(var p:level.players()){
            if(p.isSpectator()||!p.isAlive())continue;
            double d=p.distanceToSqr(here.x,here.y,here.z);
            if(spawn&&d<NEAR_SPAWN*NEAR_SPAWN)return false;
            if(d>VISIBILITY*VISIBILITY)continue;
            near=true;
            if(spawn){
                var eye=p.getEyePosition();var to=here.add(0,1,0);
                if(p.getViewVector(1).dot(to.subtract(eye).normalize())>.60&&
                  level.clip(new ClipContext(eye,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS)return false;
            }
        }
        return near;
    }
    private static UUID id(ServerLevel level,Slot s,int member){
        return UUID.nameUUIDFromBytes(("godone/intercity/"+level.getSeed()+"/"+s.key+"/"+member).getBytes(StandardCharsets.UTF_8));
    }
    private static boolean trySpawn(ServerLevel level,Slot slot){
        int origin=(int)((road.size()-1)*slot.start);
        List<Walker> append=new ArrayList<>();
        for(int j=0;j<slot.size;j++){
            UUID id=id(level,slot,j);
            if(admitted.contains(id)||level.getEntity(id)!=null)return false;
            int at=Math.clamp(origin-slot.dir*(j*3),0,road.size()-1);
            int side=slot.dir;
            var feet=feet(level,at,side,j%2==1?.75:0);
            if(feet==null||!hasAudience(level,Vec3.atBottomCenterOf(feet),true))return false;
            for(var earlier:append)if(earlier.blockPosition().distSqr(feet)<2)return false;
            Walker w=Walkers.TYPE.get().create(level);if(w==null)return false;
            w.setUUID(id);w.setPersistenceRequired();
            var from=road.get(at);var next=road.get(Math.clamp(at+slot.dir*6,0,road.size()-1));
            float yaw=(float)Math.toDegrees(Math.atan2(from.getX()-next.getX(),next.getZ()-from.getZ()));
            w.moveTo(feet.getX()+.5,feet.getY(),feet.getZ()+.5,yaw,0);
            w.assignSocial(slot.dir>0?"village":"mechanical","reserved");
            var n=w.getPersistentData();n.putString(TRIP,slot.key);n.putString(MODE,slot.kind);n.putInt(MEMBER,j);
            n.putInt(INDEX,at);n.putInt(DIRECTION,slot.dir);n.putInt(TARGET,-1);
            if(!level.noCollision(w,w.getBoundingBox()))return false;
            append.add(w);
        }
        int accepted=0;
        for(var w:append)if(level.addFreshEntity(w)){
            if("handcart".equals(slot.kind)){
                var cart=Handcart.hitchNew(level,w,w.getYRot());
                if(cart==null){w.discard();continue;}
                cart.loadTradeGoods(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WHEAT,12));
            }
            admitted.add(w.getUUID());accepted++;
        }
        if(accepted>0){
            saveRoster();
            LogUtils.getLogger().info("GODONE_INTERCITY_DEPARTURE trip={} party={} index={} direction={}",slot.key,accepted,origin,slot.dir);
        }
        return accepted>0;
    }
    private static boolean step(ServerLevel w,Walker npc,int tick){
        var nav=npc.getNavigation();var n=npc.getPersistentData();
        int raw=n.getInt(INDEX), at=Math.clamp(raw,0,road.size()-1), dir=n.getInt(DIRECTION)<0?-1:1;
        int target=n.getInt(TARGET);
        if(target>=0 && target<road.size() && closeAlong(npc,road.get(target))){
            n.putInt(INDEX,target);at=target;n.putInt(TARGET,-1);
        }
        if(at==0&&dir<0||at==road.size()-1&&dir>0){
            if("handcart".equals(n.getString(MODE))){nav.stop();return false;} // do not U-turn a coupled cart in a one-block space
            dir=-dir;n.putInt(DIRECTION,dir);
            n.putLong("GodoneIntercityPause",tick+80+25*n.getInt(MEMBER));
            LogUtils.getLogger().info("GODONE_INTERCITY_AT_DESTINATION trip={} end={} nativeActor={}",n.getString(TRIP),at,npc.getUUID());
            nav.stop();return false;
        }
        if(n.getLong("GodoneIntercityPause")>tick||!nav.isDone()||!npc.onGround()||
          retries.getOrDefault(npc.getUUID(),0L)>tick)return false;
        int delta=10;
        int member=n.getInt(MEMBER);
        if(member>0){
            for(var lead:live.values()){
                var t=lead.getPersistentData();
                if(t.getInt(MEMBER)!=0||!n.getString(TRIP).equals(t.getString(TRIP))||!lead.isAlive())continue;
                int gap=(t.getInt(INDEX)-at)*dir;
                if(t.getInt(DIRECTION)==dir&&gap<2&&npc.distanceToSqr(lead)<12)return false;
                if(gap>0&&gap<14)delta=Math.max(3,Math.min(delta,gap-2));
                break;
            }
        }
        Goal g=null;
        for(int length=delta;length>=2&&g==null;length-=2){
            int ii=Math.clamp(at+dir*length,0,road.size()-1);
            if(ii==at)continue;
            for(int sign:new int[]{dir,-dir}){
                BlockPos p=feet(w,ii,sign,member%2==1?.7:0);
                if(p!=null){g=new Goal(ii,p);break;}
            }
        }
        retries.put(npc.getUUID(),(long)tick+(g==null?48:18)+member*3);
        if(g==null)return false;
        pathQueries++;
        var path=nav.createPath(g.feet,0);
        if(path==null||!path.canReach())return true;
        int low=Math.max(0,Math.min(at,g.index)-5),hi=Math.min(road.size()-1,Math.max(at,g.index)+5);
        for(int i=0;i<path.getNodeCount();i++){
            BlockPos p=path.getNodePos(i);
            if(w.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)==null||!belongs(p,low,hi))return true;
        }
        if(nav.moveTo(path,"handcart".equals(n.getString(MODE))?.67:member==0?.83:.88))n.putInt(TARGET,g.index);
        return true;
    }
    private static boolean closeAlong(Walker w,BlockPos p){
        double x=w.getX()-p.getX()-.5,z=w.getZ()-p.getZ()-.5;
        return x*x+z*z<=27&&Math.abs(w.getY()-p.getY())<=3.1;
    }
    private static boolean belongs(BlockPos p,int from,int to){
        double best=100;
        for(int j=from;j<=to;j++){
            var q=road.get(j);double x=p.getX()-q.getX(),z=p.getZ()-q.getZ();
            if(Math.abs(q.getY()-p.getY())<=3)best=Math.min(best,x*x+z*z);
        }
        return best>=1 && best<=53;
    }
    private static BlockPos feet(ServerLevel w,int at,int side,double bias){
        var p=road.get(at);var first=road.get(Math.max(0,at-4));var last=road.get(Math.min(road.size()-1,at+4));
        int dx=last.getX()-first.getX(),dz=last.getZ()-first.getZ();
        double len=Math.hypot(dx,dz);if(len<.5)return null;
        for(double width:new double[]{3.1+bias,2.15+bias,4.15+bias}){
            int x=p.getX()+(int)Math.round(-dz*width*side/len),z=p.getZ()+(int)Math.round(dx*width*side/len);
            LevelChunk chunk=w.getChunkSource().getChunkNow(x>>4,z>>4);if(chunk==null)continue;
            for(int dv:new int[]{0,1,-1,2,-2,3}){
                var b=new BlockPos(x,p.getY()+dv,z);
                if(chunk.getBlockState(b.below()).isFaceSturdy(w,b.below(),Direction.UP)&&
                   chunk.getBlockState(b).getCollisionShape(w,b).isEmpty()&&
                   chunk.getBlockState(b.above()).getCollisionShape(w,b.above()).isEmpty()&&
                   chunk.getFluidState(b).isEmpty())return b;
            }
        }
        return null;
    }
    private static void saveRoster(){
        if(roster==null||road.isEmpty())return;
        try{
            var dest=roster.resolveSibling(roster.getFileName()+".tmp");
            Files.write(dest,admitted.stream().map(UUID::toString).sorted().toList());
            Files.move(dest,roster,StandardCopyOption.REPLACE_EXISTING);
        }catch(Exception ex){LogUtils.getLogger().warn("Could not checkpoint intercity NPC roster",ex);}
    }
}
