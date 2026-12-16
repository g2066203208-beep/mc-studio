package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Local passage control, independent of the hostile-mob ward and of guard collision. */
@EventBusSubscriber(modid="realwalkers")
public final class CityGateInspection {
    static final TagKey<Item> PROHIBITED=TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath("realwalkers","gate_prohibited"));
    private static final Map<UUID,Visit> visits=new HashMap<>();
    private static List<CityGateGuards.Post> source;
    private static List<Gate> gates=List.of();
    private static long enqueueSequence;
    private record Lane(Gate gate,boolean outbound){}
    private record Frame(Walker actor,Visit visit,Vec3 pos){}

    private CityGateInspection(){}
    // Positive coordinates face out of the city. The queue is between the guard apron and the wall.
    record Gate(String city,BlockPos at,boolean axisX,int sign) {
        double front(Vec3 p){return sign*(axisX?p.x-at.getX()-.5:p.z-at.getZ()-.5);}
        double side(Vec3 p){return axisX?p.z-at.getZ()-.5:p.x-at.getX()-.5;}
        boolean lane(Vec3 p){return p.y>=at.getY()-1&&p.y<=at.getY()+7&&Math.abs(side(p))<=7.5;}
        boolean apron(Vec3 p){return lane(p)&&front(p)>=1&&front(p)<=19;}
        int inboundSide(){return axisX?-sign:sign;}
        Vec3 point(double front,double side){return Vec3.atBottomCenterOf(at).add(axisX?sign*front:side,0,axisX?side:sign*front);}
    }
    private static final class Visit {
        Gate gate; Vec3 last; long queued; boolean waiting; int still; long clearance; long lastPrompt=-100;
        boolean refused, summoned, accepted;
        UUID inspector;
        long inspectUntil,nextPath;
        int examining;
        List<Entity> convoy=List.of();
        int cargoIndex;
        Entity cargo(){return cargoIndex<convoy.size()?convoy.get(cargoIndex):null;}
        Vec3 directionGoal;
        boolean outbound, crossed;
        boolean bagsChecked, found;
        void reset(){queued=0;waiting=false;summoned=false;refused=false;accepted=false;inspector=null;examining=0;bagsChecked=false;found=false;convoy=List.of();cargoIndex=0;nextPath=0;directionGoal=null;outbound=false;crossed=false;}
        Visit(Gate gate,Vec3 last){this.gate=gate;this.last=last;}
    }
    private static List<Gate> gates(){
        var latest=CityGateGuards.checkpoints();
        if(source!=latest){
            var result=new LinkedHashSet<Gate>();
            var known=new HashSet<BlockPos>();
            for(var post:latest){
                var at=post.gate(); int dx=post.at().getX()-at.getX(),dz=post.at().getZ()-at.getZ();
                // Generated posts encode the apron alongside the opening, eight across and seven out.
                if(!post.id().startsWith("capital_")||Math.min(Math.abs(dx),Math.abs(dz))!=7||!known.add(at))continue;
                boolean axisX=Math.abs(dx)==7;
                result.add(new Gate(post.faction(),at,axisX,Integer.signum(axisX?dx:dz)));
            }
            gates=List.copyOf(result);source=latest;
        }
        return gates;
    }
    private static boolean cleared(Visit v,Gate gate,long now){return v!=null&&v.gate.equals(gate)&&v.clearance>now;}
    /** NPCs yield to an on-duty guard; human input is never stopped or changed. */
    public static boolean yields(Walker npc){
        Visit v=visits.get(npc.getUUID());
        return v!=null&&(v.waiting||v.directionGoal!=null||v.summoned&&
            Math.abs(v.gate.front(npc.getVehicle()==null?npc.position():npc.getVehicle().position()))<=20
            &&v.clearance<=npc.level().getGameTime());
    }
    public static Vec3 drivingGoal(Walker npc){
        Visit v=visits.get(npc.getUUID());return v==null?null:v.directionGoal;
    }
    private static Walker guard(ServerLevel level,Gate gate,LivingEntity entrant,boolean outbound){
        Walker best=null;double distance=324;
        for(var post:CityGateGuards.checkpoints()){
            if(!gate.city.equals(post.faction())||!gate.at.equals(post.gate())
                ||Math.signum(gate.side(Vec3.atBottomCenterOf(post.at())))!=gate.inboundSide()*(outbound?-1:1)
                ||Math.signum(gate.front(Vec3.atBottomCenterOf(post.at())))!=(outbound?-1:1)
                ||post.id().endsWith("_support"))continue;
            if(level.getEntity(post.uuid(level.getSeed())) instanceof Walker actor&&actor.isAlive()
                &&CityGateGuards.ownsMotion(actor)&&actor.distanceToSqr(Vec3.atBottomCenterOf(post.at()))<9&&actor.getTarget()==null&&actor.distanceToSqr(entrant)<distance){
                best=actor;distance=actor.distanceToSqr(entrant);
            }
        }
        return best;
    }
    private static boolean guide(ServerLevel l,Walker npc,Visit visit,Vec3 pos,Vec3 goal,double tolerance){
        if(pos.distanceToSqr(goal)<=tolerance*tolerance){visit.directionGoal=null;return true;}
        if(visit.directionGoal==null||visit.directionGoal.distanceToSqr(goal)>.01){visit.directionGoal=goal;visit.nextPath=0;}
        if(!npc.isPassenger()&&l.getGameTime()>=visit.nextPath){
            visit.nextPath=l.getGameTime()+10;
            var block=BlockPos.containing(goal);
            if(l.hasChunkAt(block)&&l.getFluidState(block).isEmpty()&&l.getBlockState(block).getCollisionShape(l,block).isEmpty()){
                var path=npc.getNavigation().createPath(block,0);
                if(path!=null&&path.canReach())npc.getNavigation().moveTo(path,.93);
            }
        }
        return false;
    }
    private static Vec3 searchPoint(Entity target){
        return target.position().add(0,Math.min(target.getBbHeight()*.58,1.1),0);
    }
    private static boolean near(Walker guard,Entity target){
        return guard.isAlive()&&target.isAlive()&&guard.hasLineOfSight(target)
            &&guard.distanceToSqr(target)<=6.25;
    }
    private static boolean facing(Walker guard,Entity target){
        var to=searchPoint(target).subtract(guard.getEyePosition()).multiply(1,0,1).normalize();
        var gaze=Vec3.directionFromRotation(0,guard.getYHeadRot());
        return to.lengthSqr()>.01&&to.dot(gaze)>.82;
    }
    /** The inspector stays at the inbound shoulder while the traveler walks to that station. */
    static boolean attend(ServerLevel level,CityGateGuards.Post post,Walker guard){
        for(var row:visits.entrySet()){
            var v=row.getValue();
            if(!guard.getUUID().equals(v.inspector)||!v.summoned||v.refused||v.clearance>level.getGameTime()
               ||!(level.getEntity(row.getKey()) instanceof Walker visitor)||!visitor.isAlive())continue;
            Entity target=v.bagsChecked&&v.cargo()!=null?v.cargo():visitor;
            var aim=searchPoint(target);
            guard.getLookControl().setLookAt(aim.x,aim.y,aim.z,45,35);
            return true;
        }
        return false;
    }
    private static void announce(Walker guard,LivingEntity entrant,String line){
        guard.lookAt(entrant,45,30);
        WalkerAmbientSpeech.gate(guard,line);
    }
    private static Vec3 passagePosition(Walker actor){
        return actor.getVehicle()==null?actor.position():actor.getVehicle().position();
    }
    private static GateLaneQueue.Entry envelope(ServerLevel l,Lane lane,Frame frame){
        double sign=lane.outbound?-1:1, front=lane.gate.front(frame.pos)*sign;
        var group=new ArrayList<Entity>(GateCargo.attached(l,frame.actor));
        group.add(frame.actor.getVehicle()==null?frame.actor:frame.actor.getVehicle());
        double fore=.35,aft=.35,width=.35;
        for(Entity e:group){
            double half=(lane.gate.axisX?e.getBoundingBox().getXsize():e.getBoundingBox().getZsize())*.5;
            double shift=lane.gate.front(e.position())*sign-front;
            fore=Math.max(fore,half-shift);aft=Math.max(aft,half+shift);
            width=Math.max(width,(lane.gate.axisX?e.getBoundingBox().getZsize():e.getBoundingBox().getXsize())*.5
                +Math.abs(lane.gate.side(e.position())-lane.gate.side(frame.pos)));
        }
        return new GateLaneQueue.Entry(frame.actor.getUUID(),frame.visit.queued,front,fore,aft,width);
    }
    private static boolean nextToOwnLane(Gate g,boolean outbound,Vec3 p,double width){
        return g.side(p)*g.inboundSide()*(outbound?-1:1)>=width;
    }
    private static void waitInLane(ServerLevel l,Lane lane,Frame f,GateLaneQueue.Slot slot,GateLaneQueue.Entry entry){
        Visit v=f.visit;
        v.waiting=true;v.directionGoal=null;
        int sign=lane.outbound?-1:1;
        // No approach behind a vehicle obstructed by an unsafe fit; never enter the other lane.
        if(slot.fits()&&entry.front()>=slot.front()-.8){
            Vec3 goal=lane.gate.point(sign*slot.front(),lane.gate.inboundSide()*sign*slot.lateral());
            if(f.actor.isPassenger()){
                // Driving receives only a same-lane goal, after the current envelope and dry surface agree.
                BlockPos p=BlockPos.containing(goal);
                if(nextToOwnLane(lane.gate,lane.outbound,f.pos,entry.halfWidth())&&l.hasChunkAt(p)
                    &&l.getFluidState(p).isEmpty()&&l.getBlockState(p).getCollisionShape(l,p).isEmpty())
                    guide(l,f.actor,v,f.pos,goal,.6);
            }else if(l.getGameTime()>=v.nextPath) {
                v.nextPath=l.getGameTime()+10;
                var p=BlockPos.containing(goal);
                if(l.hasChunkAt(p)){
                    var path=f.actor.getNavigation().createPath(p,0);
                    if(path!=null&&path.canReach()&&path.getNodeCount()<=48){
                        boolean own=true;
                        for(int i=0;i<path.getNodeCount();i++){
                            var n=path.getNode(i);
                            var at=new BlockPos(n.x,n.y,n.z);
                            if(lane.gate.front(Vec3.atBottomCenterOf(at))*sign<slot.front()-.8||
                               !nextToOwnLane(lane.gate,lane.outbound,Vec3.atBottomCenterOf(at),entry.halfWidth())||
                               !l.hasChunkAt(at)){own=false;break;}
                        }
                        if(own){v.directionGoal=goal;f.actor.getNavigation().moveTo(path,.85);}
                    }
                }
            }else if(!f.actor.getNavigation().isDone())v.directionGoal=goal;
        }
        if(v.directionGoal==null)f.actor.getNavigation().stop();
        v.last=f.pos;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var l=event.getServer().overworld();long now=l.getGameTime();
        var checkpoints=gates();if(checkpoints.isEmpty())return;
        var live=new HashSet<UUID>();
        for(Gate gate:checkpoints){
            if(!l.isPositionEntityTicking(gate.at))continue;
            var area=new AABB(gate.at).inflate(27,9,27);
            var nearby=l.getEntitiesOfClass(Walker.class,area,npc->npc.isAlive()&&!CityGateGuards.ownsMotion(npc)
                    &&(!npc.isPassenger()||npc.getVehicle().getFirstPassenger()==npc));
            nearby.sort(Comparator.comparingDouble((Walker w)->Math.abs(gate.front(passagePosition(w)))).thenComparing(Walker::getUUID));
            var lanes=new LinkedHashMap<Lane,List<Frame>>();
            for(Walker actor:nearby){
                var pos=passagePosition(actor);
                double raw=gate.front(pos);
                if(!gate.lane(pos)||Math.abs(raw)>23||!live.add(actor.getUUID()))continue;
                Visit v=visits.get(actor.getUUID());
                if(v==null||!v.gate.equals(gate)){visits.put(actor.getUUID(),new Visit(gate,pos));continue;}
                if(v.crossed){inspect(l,gate,now,actor,pos);continue;}
                var pace=raw-gate.front(v.last);
                if(v.queued==0){
                    boolean outbound=raw<0;
                    if(Math.abs(raw)>=1&&Math.abs(raw)<=20&&pace*(outbound?-1:1)<-.005){
                        v.outbound=outbound;v.queued=++enqueueSequence;
                    }else{v.last=pos;continue;}
                }else if(!v.summoned&&Math.abs(raw)>21&&pace*Math.signum(raw)>.012){
                    v.reset();v.last=pos;continue;
                }
                lanes.computeIfAbsent(new Lane(gate,v.outbound),unused->new ArrayList<>()).add(new Frame(actor,v,pos));
            }
            for(var row:lanes.entrySet()){
                Lane lane=row.getKey();
                var byActor=new HashMap<UUID,Frame>();
                var entries=new ArrayList<GateLaneQueue.Entry>();
                Frame only=null;
                for(var f:row.getValue()){
                    only=f;byActor.put(f.actor.getUUID(),f);
                }
                if(byActor.size()==1){only.visit.waiting=false;inspect(l,gate,now,only.actor,only.pos);continue;}
                for(var f:row.getValue())entries.add(envelope(l,lane,f));
                var ordered=GateLaneQueue.fifo(entries);
                Frame head=byActor.get(ordered.getFirst().id());
                head.visit.waiting=false;inspect(l,gate,now,head.actor,head.pos);
                var slots=GateLaneQueue.waiting(ordered,8,.45,7.4,23);
                for(int i=0;i<slots.size();i++){
                    var slot=slots.get(i);Frame follower=byActor.get(slot.id());
                    double sign=lane.outbound?-1:1;
                    if(gate.front(follower.pos)*sign<0 && gate.front(follower.visit.last)*sign>=0){
                        Ledger.forLevel(l).mark(gate.city,follower.actor.getUUID());
                        follower.visit.crossed=true;follower.visit.waiting=false;follower.visit.directionGoal=null;
                        follower.visit.last=follower.pos;
                        LogUtils.getLogger().info("GODONE_GATE_WANTED city={} actor={} reason=queue_bypass",gate.city,follower.actor.getUUID());
                    }else waitInLane(l,lane,follower,slot,ordered.get(i+1));
                }
            }
        }
        visits.keySet().retainAll(live);
    }
    private static void inspect(ServerLevel l,Gate gate,long now,Walker actor,Vec3 pos){
        UUID id=actor.getUUID();Visit v=visits.get(id);
        if(v==null||!v.gate.equals(gate)){visits.put(id,new Visit(gate,pos));return;}
        double raw=gate.front(pos), lastRaw=gate.front(v.last);
        if(v.crossed){
            if((v.outbound?raw:-raw)>=2.5){v.directionGoal=null;}
            if(Math.abs(raw)>=12){v.reset();v.clearance=0;}
            // Permit a genuine new approach after a traveler has turned around inside the city.
            if(v.crossed&&Math.abs(raw)>2.5&&(raw-lastRaw)*Math.signum(raw)<-.012){v.reset();v.clearance=0;}
            else{v.last=pos;return;}
        }

        int sign=v.outbound?-1:1, side=gate.inboundSide()*sign;
        double current=raw*sign, previous=lastRaw*sign;
        Walker guard;
        if(v.inspector==null)guard=guard(l,gate,actor,v.outbound);
        else guard=l.getEntity(v.inspector) instanceof Walker onDuty&&onDuty.isAlive()&&onDuty.getTarget()==null?onDuty:null;
        if(v.summoned&&!v.refused&&v.clearance==0&&now>v.inspectUntil){
            if(guard!=null)announce(guard,actor,"这边过不去。先在这儿等等。");
            v.inspectUntil=now+200;v.nextPath=0;
        }
        if(current>=0&&current<=20&&v.queued>0&&!v.summoned&&!cleared(v,gate,now)&&guard!=null){
            v.summoned=true;v.inspector=guard.getUUID();v.inspectUntil=now+200;v.convoy=GateCargo.attached(l,actor);
            guard.setGesture(now,SocialGesture.HERE);
            announce(guard,actor,!v.convoy.isEmpty()?"停一下，人和车都要查。":"先别进。停一下，我查查。");
            LogUtils.getLogger().info("GODONE_GATE_HALT city={} actor={}",gate.city,id);
        }
        if(v.summoned&&previous>=0&&current<0&&v.last.distanceToSqr(pos)<100){
            if(!cleared(v,gate,now)){
                Ledger.forLevel(l).mark(gate.city,id);
                if(guard!=null)announce(guard,actor,"拦住他！没查就进城了。");
                LogUtils.getLogger().info("GODONE_GATE_WANTED city={} actor={}",gate.city,id);
            }else LogUtils.getLogger().info("GODONE_GATE_ENTRY_CLEARED city={} actor={} side={}",gate.city,id,v.outbound?"exit":"entry");
            v.clearance=0;v.summoned=false;v.crossed=true;v.directionGoal=null;
            v.last=pos;return;
        }
        if(v.summoned&&current>=-1&&current<=20&&!cleared(v,gate,now)&&!v.refused&&guard!=null){
            var station=gate.point(gate.front(guard.position()),side*6.15);
            var cargo=v.cargo();
            if(v.bagsChecked&&cargo!=null){
                // Move the entrant only enough to place the real attached cargo by the guard.
                var lead=pos.subtract(cargo.position()).multiply(1,0,1);
                if(lead.horizontalDistanceSqr()<100)station=station.add(lead);
            }
            if(!guide(l,actor,v,pos,station,1.05)){v.last=pos;return;}
            actor.getNavigation().stop();
            if(pos.distanceToSqr(v.last)<.0016)v.still++;else v.still=0;
            if(!v.accepted&&v.still>=9){
                v.accepted=true;
                actor.lookAt(guard,40,30);
                WalkerAmbientSpeech.gate(actor,actor.isPassenger()?"停稳了，你查吧。":"行，你查吧。");
                LogUtils.getLogger().info("GODONE_GATE_NPC_ANSWER city={} actor={}",gate.city,id);
            }
            Entity target=v.bagsChecked&&v.cargo()!=null?v.cargo():actor;
            if(v.accepted&&v.still>=9&&near(guard,target)){
                var aim=searchPoint(target);
                guard.getLookControl().setLookAt(aim.x,aim.y,aim.z,45,35);
                if(facing(guard,target)){
                    if(!GuardKit.bringLens(guard)||!InspectionLens.heldBy(guard)){
                        if(v.examining==0)announce(guard,actor,"我的放大镜不在，暂时不能放行。");
                        v.examining=-1;v.last=pos;return;
                    }
                    if(v.examining<0)v.examining=0;
                    if(++v.examining==1){
                        guard.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                        if(v.bagsChecked)WalkerAmbientSpeech.gate(guard,"我再看看这件随行货物。");
                        LogUtils.getLogger().info("GODONE_GATE_CLOSE_LOOK city={} type={} lens=true blocks={}",gate.city,
                            v.bagsChecked?"cargo":"bag",Math.sqrt(guard.distanceToSqr(target)));
                    }
                    if(v.examining>=22){
                        if(!v.bagsChecked){
                            v.found=GateCargo.scan(((dev.realwalkers.work.WorkerInventory)(Object)actor).realwalkersWorkInventory(),i->i.is(PROHIBITED))==GateCargo.Result.RESTRICTED;
                            v.bagsChecked=true;v.examining=0;v.nextPath=0;
                        }else if(cargo!=null){
                            var contents=GateCargo.attached(l,actor).contains(cargo)?GateCargo.examine(cargo,i->i.is(PROHIBITED)):GateCargo.Result.UNAVAILABLE;
                            if(contents==GateCargo.Result.UNAVAILABLE){
                                v.refused=true;
                                announce(guard,actor,"货物看不清，先别过去。");
                                v.last=pos;
                                return;
                            }
                            v.found|=contents==GateCargo.Result.RESTRICTED;
                            LogUtils.getLogger().info("GODONE_GATE_CARGO_RESULT city={} entity={} type={} result={}",
                                gate.city,cargo.getUUID(),cargo.getType(),contents);
                            v.cargoIndex++;v.examining=0;v.nextPath=0;
                        }
                        if(v.cargo()==null){
                            if(dev.realwalkers.transport.Handcart.ownsCart(actor)&&v.convoy.stream().noneMatch(dev.realwalkers.transport.Handcart.class::isInstance)
                                ||!new HashSet<>(v.convoy).equals(new HashSet<>(GateCargo.attached(l,actor)))){
                                v.refused=true;
                                announce(guard,actor,"随行货物变了，先别过去。");
                                v.last=pos;
                                return;
                            }
                            boolean wanted=Ledger.forLevel(l).wanted(gate.city,id);
                            v.refused=wanted||v.found;
                            if(v.refused)announce(guard,actor,wanted?"通缉册上有你的名字。不能进。":"东西不准带进城。回去吧。");
                            else{v.clearance=now+20*30;announce(guard,actor,"查完了。进去吧。");}
                            LogUtils.getLogger().info("GODONE_GATE_INSPECT city={} actor={} side={} pass={}",gate.city,id,v.outbound?"exit":"entry",!v.refused);
                        }
                    }
                }else v.examining=0;
            }else v.examining=0;
        }else v.still=0;
        if(v.refused&&current>=0&&current<=20.5){
            // Return on the original side, never through the opposite lane or across the checkpoint.
            double turnout=side*7.15;
            v.directionGoal=null;
            if(!actor.isPassenger()&&GateCargo.attached(l,actor).isEmpty()){
                var p=BlockPos.containing(gate.point(sign*20.5,turnout));
                if(l.hasChunkAt(p)&&now>=v.nextPath){
                    v.nextPath=now+10;
                    var path=actor.getNavigation().createPath(p,0);
                    if(path!=null&&path.canReach()&&path.getNodeCount()<=42){
                        boolean own=true;
                        for(int i=0;i<path.getNodeCount();i++){
                            var n=path.getNode(i);var node=Vec3.atBottomCenterOf(new BlockPos(n.x,n.y,n.z));
                            if(gate.front(node)*sign<1||!nextToOwnLane(gate,v.outbound,node,5.65)){own=false;break;}
                        }
                        if(own){v.directionGoal=gate.point(sign*20.5,turnout);actor.getNavigation().moveTo(path,.9);}
                    }
                }else if(!actor.getNavigation().isDone())v.directionGoal=gate.point(sign*20.5,turnout);
            }
            if(v.directionGoal==null)actor.getNavigation().stop();
        }
        if(v.summoned&&cleared(v,gate,now)&&current>0){
            guide(l,actor,v,pos,gate.point(-3*sign,side*3.1),1.0);
        }
        if(current>20&&current>previous){v.reset();v.clearance=0;}
        v.last=pos;
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent ignored){source=null;gates=List.of();visits.clear();enqueueSequence=0;}
    static final class Ledger extends SavedData {
        private final Map<String,Set<UUID>> wanted=new HashMap<>();
        private static final Factory<Ledger> FACTORY=new Factory<>(Ledger::new,Ledger::read,null);
        static Ledger forLevel(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,"godone_city_wanted");}
        boolean wanted(String city,UUID id){return wanted.getOrDefault(city,Set.of()).contains(id);}
        void mark(String city,UUID who){
            if(wanted.computeIfAbsent(city,key->new HashSet<>()).add(who))setDirty();
        }
        static Ledger read(CompoundTag tag,HolderLookup.Provider provider){
            var db=new Ledger();
            for(String city:tag.getAllKeys()){
                var people=tag.getCompound(city);
                for(String id:people.getAllKeys())try{
                    db.wanted.computeIfAbsent(city,key->new HashSet<>()).add(UUID.fromString(id));
                }catch(IllegalArgumentException ignored){}
            }
            return db;
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
            for(var group:wanted.entrySet()){
                var people=new CompoundTag();
                for(UUID id:group.getValue())people.putBoolean(id.toString(),true);
                tag.put(group.getKey(),people);
            }
            return tag;
        }
    }
}
