package dev.realwalkers.territory;

import java.nio.charset.StandardCharsets;
import java.util.*;
import dev.realwalkers.Walker;
import dev.realwalkers.Walkers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The first two-city pedestrian service. Uses the paved alignment and real Walker navigation. */
@EventBusSubscriber(modid="realwalkers")
public final class FactionRoadPedestrians {
    private static final int TRAVELERS=4; // a pair from each end, with bounded loading
    private static final String MARK="GodoneFactionRoad001002";
    private static final TicketType<Integer> TICKET=TicketType.create("godone_pedestrian",Integer::compare);
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final class Ledger extends SavedData {
        private static final Factory<Ledger> FACTORY=new Factory<>(Ledger::new,Ledger::load);
        final boolean[] admitted=new boolean[TRAVELERS];
        final long[] chunks=new long[TRAVELERS];
        static Ledger load(CompoundTag root,HolderLookup.Provider provider){
            var l=new Ledger();
            for(int j=0;j<TRAVELERS;j++){l.admitted[j]=root.getBoolean("Admitted"+j);l.chunks[j]=root.getLong("Chunk"+j);}
            return l;
        }
        @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider provider){
            for(int j=0;j<TRAVELERS;j++){root.putBoolean("Admitted"+j,admitted[j]);root.putLong("Chunk"+j,chunks[j]);}
            return root;
        }
    }
    private static final class Service {
        final ServerLevel level;
        final List<BlockPos> forward,back;
        final Ledger ledger;
        final UUID[] ids=new UUID[TRAVELERS];
        final ChunkPos[] tickets=new ChunkPos[TRAVELERS];
        Service(ServerLevel level,List<FactionRoadAlignment.Mark> alignment){
            this.level=level;forward=lanes(alignment,1);back=lanes(alignment,-1);
            LOG.info("GODONE_CITY_WALKER_ROUTE endpoints={} -> {} nodes={}",forward.getFirst(),back.getLast(),forward.size());
            ledger=level.getDataStorage().computeIfAbsent(Ledger.FACTORY,"godone_pedestrians_001_002_v1");
            for(int j=0;j<TRAVELERS;j++)ids[j]=UUID.nameUUIDFromBytes(("godone/001-002/walker/"+level.getSeed()+"/"+j).getBytes(StandardCharsets.UTF_8));
        }
        void ticket(int i,ChunkPos at){
            if(at.equals(tickets[i]))return;
            var source=level.getChunkSource();
            source.addRegionTicket(TICKET,at,2,i);
            if(tickets[i]!=null)source.removeRegionTicket(TICKET,tickets[i],2,i);
            tickets[i]=at;
        }
        void release(){
            for(int i=0;i<TRAVELERS;i++)if(tickets[i]!=null)level.getChunkSource().removeRegionTicket(TICKET,tickets[i],2,i);
        }
        void step(int slot){
            boolean east=(slot&1)==0;
            if(!(level.getEntity(ids[slot]) instanceof Walker w)){
                int startIndex=east?0:back.size()-1;
                if(slot>=2)startIndex+=east?2:-2;
                var origin=(east?forward:back).get(startIndex);
                var chunk=ledger.admitted[slot]?new ChunkPos(ledger.chunks[slot]):new ChunkPos(origin);
                ticket(slot,chunk);
                if(ledger.admitted[slot])return;
                int first=startIndex,direction=east?1:-1;
                var lane=east?forward:back;
                int entry=first;
                for(int j=0;j<7&&!safe(origin);j++){entry+=direction;origin=lane.get(entry);}
                if(!safe(origin))return;
                chunk=new ChunkPos(origin);
                ticket(slot,chunk);
                var npc=Walkers.TYPE.get().create(level);
                if(npc==null)return;
                npc.setUUID(ids[slot]);npc.setPersistenceRequired();
                npc.moveTo(origin.getX()+.5,origin.getY(),origin.getZ()+.5,east?-90:90,0);
                var n=npc.getPersistentData();n.putBoolean(MARK,true);
                n.putInt("Direction",east?1:-1);
                n.putInt("Node",entry);
                if(!level.noCollision(npc,npc.getBoundingBox())||!level.addFreshEntity(npc))return;
                dev.realwalkers.FactionNightCamp.equipTraveler(npc,east?"realm_001":"realm_002");
                ledger.admitted[slot]=true;ledger.chunks[slot]=chunk.toLong();ledger.setDirty();
                level.getServer().saveEverything(true,false,true);
                LOG.info("GODONE_CITY_WALKER_DEPART slot={} id={} position={}",slot,ids[slot],origin);
                return;
            }
            if(!ownsMotion(w)||!w.isAlive()||w.isPassenger()||!w.onGround()||dev.realwalkers.CityGateInspection.yields(w))return;
            var here=w.chunkPosition();ticket(slot,here);
            if(ledger.chunks[slot]!=here.toLong()){ledger.chunks[slot]=here.toLong();ledger.setDirty();}
            var n=w.getPersistentData();int direction=n.getInt("Direction")<0?-1:1;
            var path=direction>0?forward:back;
            int at=Math.clamp(n.getInt("Node"),0,path.size()-1);
            dev.realwalkers.FactionNightCamp.assignSquad(w,east?"realm_001-bound-party":"realm_002-bound-party");
            if(dev.realwalkers.FactionNightCamp.step(level,w,path,at)){dev.realwalkers.WallRest.interrupt(w);return;}
            if(dev.realwalkers.WallRest.step(level,w))return;

            if(level.getGameTime()<n.getLong("RestUntil"))return;
            var target=path.get(at);
            if(target.distToCenterSqr(w.getX(),w.getY()+.5,w.getZ())<1.21){
                int next=at+direction;
                if(next<0||next>=path.size()){
                    w.getNavigation().stop();
                    n.putInt("Direction",-direction);n.putLong("RestUntil",level.getGameTime()+120);
                    LOG.info("GODONE_CITY_WALKER_ARRIVE slot={} city={} position={}",slot,direction>0?"002":"001",w.blockPosition());
                    return;
                }
                n.putInt("Node",next);
                if(next%24==0)LOG.info("GODONE_CITY_WALKER_ON_ROAD slot={} node={} position={}",slot,next,w.blockPosition());
                w.getNavigation().stop();
                target=path.get(next);
            }
            if(dev.realwalkers.NpcFieldAwareness.step(level,w,target,this::safe,
                    n.getBoolean("GodoneRoadEscort")&&!n.getString("GodoneRoadSquad").isBlank()))return;
            if(w.getNavigation().isDone()&&safe(target)){
                var physicalPath=w.getNavigation().createPath(target,0);
                if(physicalPath!=null&&physicalPath.canReach()){
                    double pace=.82;
                    if(at>=5&&at<path.size()-5){
                        var behind=path.get(at-4);var ahead=path.get(at+4);
                        int straight=Math.max(Math.abs(ahead.getX()-behind.getX()),Math.abs(ahead.getZ()-behind.getZ()));
                        if(straight>=7&&behind.getY()==ahead.getY()){
                            // Stable per walker/segment; changes native path speed, not animation playback.
                            int section=Math.floorMod(at/18+w.getUUID().hashCode(),7);
                            pace=section<=1?1.48:section==2?.91:1.06;
                        }
                    }
                    w.getNavigation().moveTo(physicalPath,pace);
                }
            }
        }
        boolean safe(BlockPos feet){
            var c=new ChunkPos(feet);
            return level.getChunkSource().getChunkNow(c.x,c.z)!=null&&FactionRoadConstructionData.get(level).done.contains(c.toLong())
                &&level.isEmptyBlock(feet)&&level.isEmptyBlock(feet.above())&&
                   (level.getBlockState(feet.below()).isFaceSturdy(level,feet.below(),Direction.UP) ||
                    level.getBlockState(feet.below()).is(net.minecraft.world.level.block.Blocks.DIRT_PATH));
        }
    }
    /** An optional vehicle receives the same route job as a pedestrian, but owns its physics. */
    public record WagonJob(UUID driver,List<BlockPos> waypoints){}
    private static final Map<net.minecraft.world.entity.Entity,WagonJob> wagonJobs=new WeakHashMap<>();
    public static boolean assignWagon(net.minecraft.world.entity.Entity wagon,Walker driver,List<BlockPos> waypoints){
        if(!installWagonJob(wagon,driver,waypoints))return false;
        var squad=driver.getPersistentData().getString("GodoneRoadSquad");
        var crew=new ArrayList<Walker>();
        if(!squad.isBlank())
            for(var rider:wagon.getPassengers()){
                if(!(rider instanceof Walker w)||!squad.equals(w.getPersistentData().getString("GodoneRoadSquad"))){
                    crew.clear();break;
                }
                crew.add(w);
            }
        if(!crew.isEmpty()&&net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(wagon.getType())
                .toString().equals("trotting_wagons:conestoga_wagon"))
            wagonNights.put(wagon,new WagonNight(driver,List.copyOf(crew),List.copyOf(waypoints)));
        else wagonNights.remove(wagon);
        return true;
    }
    static boolean installWagonJob(net.minecraft.world.entity.Entity wagon,Walker driver,List<BlockPos> waypoints){
        if(!(wagon.level() instanceof ServerLevel level)||!level.getServer().isSameThread()
                ||driver.getVehicle()!=wagon||wagon.getFirstPassenger()!=driver||!driver.isAlive()
                ||waypoints.size()<2||waypoints.size()>10_000
                ||!wagon.blockPosition().closerThan(waypoints.getFirst(),4))return false;
        for(int i=0;i<waypoints.size();i++){
            var point=waypoints.get(i);
            if(!FactionRoadConstructionData.get(level).done.contains(new ChunkPos(point).toLong())||
               (i>0&&point.distSqr(waypoints.get(i-1))>5))return false;
        }
        driver.ensureCatalogSkin();
        wagonJobs.put(wagon,new WagonJob(driver.getUUID(),List.copyOf(waypoints)));
        return true;
    }
    public static WagonJob wagonJob(net.minecraft.world.entity.Entity wagon){return wagonJobs.get(wagon);}
    /** Native dismount to distinct, clear exits on the actual shoulder side of a stopped wagon. */
    static boolean dismountCampCrew(ServerLevel l,net.minecraft.world.entity.Entity wagon,List<Walker> crew,
                                    net.minecraft.world.phys.Vec3 outward){
        if(outward.horizontalDistanceSqr()<.5||crew.isEmpty()||!wagon.getPassengers().containsAll(crew))return false;
        var flank=outward.normalize();
        var along=new net.minecraft.world.phys.Vec3(flank.z,0,-flank.x);
        var exits=new ArrayList<net.minecraft.world.phys.Vec3>();
        var reserved=new ArrayList<net.minecraft.world.phys.AABB>();
        for(var w:crew){
            net.minecraft.world.phys.Vec3 exit=null;
            for(double side:new double[]{2.05,2.65,3.15}){
                for(double lane:new double[]{0,.95,-.95,1.9,-1.9,2.65,-2.65}){
                    var point=wagon.position().add(flank.scale(side)).add(along.scale(lane));
                    var base=BlockPos.containing(point);
                    if(!l.hasChunkAt(base)||!l.getBlockState(base.below()).isFaceSturdy(l,base.below(),Direction.UP))continue;
                    var box=w.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(point).inflate(.10,0,.10);
                    if(box.intersects(wagon.getBoundingBox())||!l.noCollision(w,box)||reserved.stream().anyMatch(box::intersects)
                       ||!l.getEntities(w,box,e->e.isAlive()&&!crew.contains(e)).isEmpty())continue;
                    exit=point;reserved.add(box);break;
                }
                if(exit!=null)break;
            }
            if(exit==null)return false;
            exits.add(exit);
        }
        for(int i=crew.size()-1;i>=0;i--){
            var w=crew.get(i);var at=exits.get(i);w.stopRiding();w.dismountTo(at.x,at.y,at.z);w.getNavigation().stop();
        }
        return true;
    }
    private static final Map<net.minecraft.world.entity.Entity,WagonNight> wagonNights=new WeakHashMap<>();
    private static final class WagonNight {
        final Walker driver;
        final List<Walker> crew;
        final List<BlockPos> road;
        List<BlockPos> pullout,campRoad;
        net.minecraft.world.phys.Vec3 last,outboard;
        int node,still,round;
        long lastSearch=-1000,deadline;
        WagonNight(Walker driver,List<Walker> crew,List<BlockPos> road){this.driver=driver;this.crew=crew;this.road=road;}
        boolean step(ServerLevel l,net.minecraft.world.entity.Entity wagon){
            if(wagon.isRemoved()||crew.stream().anyMatch(w->!w.isAlive()||w.isRemoved()||w.level()!=l))return false;
            long now=l.getGameTime(),day=Math.floorMod(l.getDayTime(),24_000);
            if(round==0){
                if(wagon.getPassengers().size()!=crew.size()||!wagon.getPassengers().containsAll(crew))return false;
                if(pullout==null){
                    if(day<12_000||day>=15_000||now-lastSearch<26)return true;
                    lastSearch=now;
                    int nearest=node;double score=Double.POSITIVE_INFINITY;
                    for(int i=node;i<road.size();i++){
                        double d=net.minecraft.world.phys.Vec3.atBottomCenterOf(road.get(i)).subtract(wagon.position()).horizontalDistanceSqr();
                        if(d<score){score=d;nearest=i;}
                    }
                    node=nearest;
                    var found=findShoulder(l,wagon,nearest);
                    if(found!=null&&installWagonJob(wagon,driver,found)){
                        pullout=found;last=wagon.position();deadline=now+650;
                        LOG.info("Godone wagon selected a roadside stop: {}",found.getLast());
                    }
                    return true;
                }
                var stop=net.minecraft.world.phys.Vec3.atBottomCenterOf(pullout.getLast());
                double speed=wagon.position().distanceTo(last);last=wagon.position();
                still=speed<.075&&last.distanceTo(stop)<1.65?still+1:0;
                if(still<6)return now<=deadline; // no unsafe dismount or forced relocation on failure
                // Only a stopped wagon supplies the local campsite anchor.
                var parked=wagon.blockPosition();
                var nearest=road.stream().min(Comparator.comparingDouble(a->a.distSqr(parked))).orElseThrow();
                var away=net.minecraft.world.phys.Vec3.atBottomCenterOf(parked)
                    .subtract(net.minecraft.world.phys.Vec3.atBottomCenterOf(nearest));
                outboard=Math.abs(away.x)>Math.abs(away.z)?new net.minecraft.world.phys.Vec3(Math.signum(away.x),0,0)
                    :new net.minecraft.world.phys.Vec3(0,0,Math.signum(away.z));
                if(outboard.lengthSqr()<.5)return false;
                if(!dismountCampCrew(l,wagon,crew,outboard))return now<=deadline;
                var search=new ArrayList<>(road);search.add(parked);
                campRoad=List.copyOf(search);
                deadline=now+115;round=3;
                LOG.info("Godone wagon stopped at {}; {} travelers dismounted",parked,crew.size());
                return true;
            }
            if(round==3){
                if(dev.realwalkers.FactionNightCamp.step(l,driver,campRoad,campRoad.size()-1)){round=4;return true;}
                return now<deadline;
            }
            // Camp owns supper, prayer, rotation, dialogue, bedtime and dawn cleanup.
            return dev.realwalkers.FactionNightCamp.witness(driver)!=null;
        }
        List<BlockPos> findShoulder(ServerLevel l,net.minecraft.world.entity.Entity wagon,int from){
            for(int end=from+19;end<=Math.min(road.size()-4,from+50);end++){
                var direction=road.get(end+3).subtract(road.get(end-3));
                double length=Math.hypot(direction.getX(),direction.getZ());if(length<3)continue;
                for(int side:new int[]{1,-1}){
                    var candidate=new ArrayList<BlockPos>();
                    for(int i=from;i<=end;i++){
                        var b=road.get(i);double f=(i-from)/(double)(end-from);
                        double shift=side*8.5*f*f*(3-2*f)/length;
                        var n=BlockPos.containing(b.getX()+.5-shift*direction.getZ(),b.getY(),b.getZ()+.5+shift*direction.getX());
                        if(!candidate.isEmpty()&&candidate.getLast().distSqr(n)>5){candidate.clear();break;}
                        if(candidate.isEmpty()||!candidate.getLast().equals(n))candidate.add(n);
                    }
                    if(candidate.size()<2)continue;
                    var last=candidate.getLast();
                    boolean clear=true;
                    // Width for both horses and the cart, not only its center block.
                    for(int x=-2;x<=2&&clear;x++)for(int z=-2;z<=2;z++){
                        var p=last.offset(x,0,z);
                        if(!l.hasChunkAt(p)||!l.isEmptyBlock(p)||!l.isEmptyBlock(p.above())
                            ||!l.getBlockState(p.below()).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)){clear=false;break;}
                    }
                    if(!clear)continue;
                    if(candidate.stream().allMatch(p->l.hasChunkAt(p)&&l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())
                         &&FactionRoadConstructionData.get(l).done.contains(new ChunkPos(p).toLong())))return List.copyOf(candidate);
                }
            }
            return null;
        }
    }
    private static Service active;
    private FactionRoadPedestrians(){}
    public static boolean ownsMotion(Walker w){return w.getPersistentData().getBoolean(MARK);}
    private static List<BlockPos> lanes(List<FactionRoadAlignment.Mark> route,int side){
        var out=new ArrayList<BlockPos>();
        for(int i=0;i<route.size();i+=6)addLane(route,side,out,i);
        addLane(route,side,out,route.size()-1);
        return List.copyOf(out);
    }
    private static void addLane(List<FactionRoadAlignment.Mark> route,int side,List<BlockPos> out,int i){
        var p=route.get(i);var a=route.get(Math.max(0,i-3));var b=route.get(Math.min(route.size()-1,i+3));
        double dx=b.x()-a.x(),dz=b.z()-a.z(),norm=Math.hypot(dx,dz);
        double offset=norm>0?side*1.5/norm:0;
        var pos=BlockPos.containing(p.x()+.5-dz*offset,65,p.z()+.5+dx*offset);
        out.add(pos);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var server=event.getServer();
        wagonNights.entrySet().removeIf(row->row.getKey().level() instanceof ServerLevel l &&
            l.getServer()==server&&!row.getValue().step(l,row.getKey()));
        if(server.getTickCount()%6!=0||server.getPlayerList().getPlayerCount()==0)return;
        if(active==null){
            var level=server.overworld();
            if(!(level.getChunkSource().getGenerator() instanceof FlatLevelSource)
                    ||!"Godone 超平坦".equals(server.getWorldData().getLevelName()))return;
            var graph=TerritoryHundredRuntime.roadNetwork(server).orElse(null);
            if(graph==null)return;
            for(var link:graph.links())if(link.from().equals("realm_001")&&link.to().equals("realm_002")){
                active=new Service(level,FactionRoadAlignment.sample(link,TerritoryHundredRuntime.claims(server)));break;
            }
        }
        if(active!=null&&active.level==server.overworld())for(int i=0;i<TRAVELERS;i++)active.step(i);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){
        if(active!=null&&active.level==event.getServer().overworld()){active.release();active=null;}
        wagonJobs.keySet().removeIf(w->w.level().getServer()==event.getServer());
        wagonNights.keySet().removeIf(w->w.level().getServer()==event.getServer());
    }
}
