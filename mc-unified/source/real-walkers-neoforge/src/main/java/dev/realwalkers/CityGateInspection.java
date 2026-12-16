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
    private static final GateSquadTickets<Lane> squadTickets=new GateSquadTickets<>();
    private static final Map<GateSquadTickets.Ticket,Map<UUID,CargoRead>> ticketCargo=new WeakHashMap<>();
    private record CargoRead(List<net.minecraft.world.item.ItemStack> stacks,GateCargo.Result result){}
    private static String squad(Walker w){
        String id=w.getPersistentData().getString("GodoneRoadSquad");
        return id.isBlank()?"":w.social.faction+"/"+id;
    }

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
        Gate gate; Vec3 last; long queued,nextWitness; boolean waiting; int still; long clearance; long lastPrompt=-100;
        boolean refused, summoned, accepted, holdForCustody;
        final List<GateLaw.Finding> observedGoods=new ArrayList<>();
        UUID inspector;
        long inspectUntil,nextPath;
        int examining;
        List<Entity> convoy=List.of();
        int cargoIndex,passengerIndex;
        GateSquadTickets.Ticket ticket;
        final List<UUID> manifest=new ArrayList<>();
        final Set<UUID> deniedPassengers=new HashSet<>();
        Set<UUID> clearedPassengers=Set.of();
        void leaveTicket(UUID actor){
            squadTickets.leave(new Lane(gate,outbound),ticket,actor);ticket=null;
        }
        long queueOrder(){return ticket==null?queued:ticket.order;}

        Entity cargo(){return cargoIndex<convoy.size()?convoy.get(cargoIndex):null;}
        Vec3 directionGoal, vehicleStop;
        boolean outbound, crossed;
        boolean bagsChecked, found;
        void reset(){nextWitness=0;manifest.clear();deniedPassengers.clear();clearedPassengers=Set.of();passengerIndex=0;queued=0;waiting=false;summoned=false;refused=false;accepted=false;inspector=null;examining=0;bagsChecked=false;found=false;convoy=List.of();cargoIndex=0;nextPath=0;directionGoal=null;vehicleStop=null;outbound=false;crossed=false;}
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
    private static boolean throughWagon(Walker npc) {
        var cart=npc.getVehicle();
        return cart!=null&&cart.getFirstPassenger()==npc&&
            net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(cart.getType()).toString().equals("trotting_wagons:conestoga_wagon");
    }
    private static boolean atWagonStation(Walker guard,Entity target,Vec3 pos,Visit v){
        var at=v.vehicleStop;
        return at!=null&&pos.distanceToSqr(at)<=1.1025&&guard.isAlive()&&target.isAlive()
               &&guard.distanceToSqr(target)<=81&&guard.hasLineOfSight(target);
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
            var rider=v.bagsChecked&&v.passengerIndex<v.manifest.size()?riders(visitor).get(v.manifest.get(v.passengerIndex)):null;
            Entity target=rider!=null?rider:v.bagsChecked&&v.cargo()!=null?v.cargo():visitor;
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
        if(!GateQaMetrics.enabled()){tickWork(event);return;}
        long ns=System.nanoTime();
        try{tickWork(event);}finally{GateQaMetrics.observe(event.getServer(),ns);}
    }
    private static void tickWork(ServerTickEvent.Post event){
        if(GateQaMetrics.enabled()&&Boolean.getBoolean("godone.qa.gateDisableInspection"))return;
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
                if(v!=null&&!v.gate.equals(gate))v.leaveTicket(actor.getUUID());
                if(v==null||!v.gate.equals(gate)){visits.put(actor.getUUID(),new Visit(gate,pos));continue;}
                if(v.crossed){inspect(l,gate,now,actor,pos);continue;}
                var pace=raw-gate.front(v.last);
                if(v.queued==0){
                    boolean outbound=raw<0;
                    if(Math.abs(raw)>=1&&Math.abs(raw)<=20&&pace*(outbound?-1:1)<-.005){
                        v.outbound=outbound;v.queued=++enqueueSequence;
                        v.ticket=squadTickets.enter(new Lane(gate,outbound),squad(actor),v.queued,actor.getUUID(),
                            anchor->l.getEntity(anchor) instanceof Walker present&&present.isAlive()&&present.distanceToSqr(actor)<=144);
                    }else{v.last=pos;continue;}
                }else if(!v.summoned&&Math.abs(raw)>21&&pace*Math.signum(raw)>.012){
                    v.leaveTicket(actor.getUUID());v.reset();v.last=pos;continue;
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
                var ordered=entries.stream().sorted(Comparator.comparingLong(GateLaneQueue.Entry::order)
                    .thenComparingLong(e->byActor.get(e.id()).visit.queued)).toList();
                Frame head=byActor.get(ordered.getFirst().id());
                head.visit.waiting=false;inspect(l,gate,now,head.actor,head.pos);
                var slots=GateLaneQueue.waiting(ordered,8,.45,7.4,23);
                for(int i=0;i<slots.size();i++){
                    var slot=slots.get(i);Frame follower=byActor.get(slot.id());
                    double sign=lane.outbound?-1:1;
                    if(gate.front(follower.pos)*sign<0 && gate.front(follower.visit.last)*sign>=0){
                        Ledger.forLevel(l).mark(gate.city,follower.actor.getUUID());
                        follower.visit.leaveTicket(follower.actor.getUUID());follower.visit.crossed=true;follower.visit.waiting=false;follower.visit.directionGoal=null;
                        follower.visit.last=follower.pos;
                        LogUtils.getLogger().info("GODONE_GATE_WANTED city={} actor={} reason=queue_bypass",gate.city,follower.actor.getUUID());
                    }else waitInLane(l,lane,follower,slot,ordered.get(i+1));
                }
            }
        }
        visits.entrySet().removeIf(e->{
            if(live.contains(e.getKey()))return false;
            e.getValue().leaveTicket(e.getKey());return true;
        });
    }
    private static void inspect(ServerLevel l,Gate gate,long now,Walker actor,Vec3 pos){
        UUID id=actor.getUUID();Visit v=visits.get(id);
        if(v==null||!v.gate.equals(gate)){visits.put(id,new Visit(gate,pos));return;}
        double raw=gate.front(pos), lastRaw=gate.front(v.last);
        if(v.crossed){
            if((v.outbound?raw:-raw)>=2.5){v.directionGoal=null;}
            if(Math.abs(raw)>=12){v.leaveTicket(id);v.reset();v.clearance=0;}
            // Permit a genuine new approach after a traveler has turned around inside the city.
            if(v.crossed&&Math.abs(raw)>2.5&&(raw-lastRaw)*Math.signum(raw)<-.012){v.leaveTicket(id);v.reset();v.clearance=0;}
            else{v.last=pos;return;}
        }

        int sign=v.outbound?-1:1, side=gate.inboundSide()*sign;
        double current=raw*sign, previous=lastRaw*sign;
        Walker guard;
        if(v.inspector==null)guard=guard(l,gate,actor,v.outbound);
        else guard=l.getEntity(v.inspector) instanceof Walker onDuty&&onDuty.isAlive()&&onDuty.getTarget()==null?onDuty:null;
        if(v.summoned&&cleared(v,gate,now)&&current>=-3&&(now>=v.nextWitness||previous>=0&&current<0)){
            v.nextWitness=now+6;
            List<Walker> witnesses=new ArrayList<>();
            if(guard!=null&&guard.isAlive()&&guard.getTarget()==null&&CityGateGuards.ownsMotion(guard))witnesses.add(guard);
            for(var post:CityGateGuards.checkpoints()){
                if(!post.gate().equals(gate.at)||!post.faction().equals(gate.city)
                    ||Math.signum(gate.front(Vec3.atBottomCenterOf(post.at())))!=(v.outbound?-1:1))continue;
                if(l.getEntity(post.uuid(l.getSeed())) instanceof Walker w&&w.isAlive()&&w.getTarget()==null
                    &&CityGateGuards.ownsMotion(w)&&!witnesses.contains(w))witnesses.add(w);
            }
            var currentCargo=GateCargo.attached(l,actor);
            if(GateVisualWitness.seesChangedAssociation(l,actor,v.convoy,currentCargo,witnesses)){
                v.clearance=0;v.nextPath=0;v.accepted=false;v.summoned=false;v.waiting=true;
                v.convoy=List.of();v.manifest.clear();v.cargoIndex=0;v.passengerIndex=0;
                v.bagsChecked=false;v.deniedPassengers.clear();v.examining=0;v.still=0;
                v.found=false;v.holdForCustody=false;v.observedGoods.clear();v.directionGoal=null;v.clearedPassengers=Set.of();
                LogUtils.getLogger().info("GODONE_GATE_WITNESSED_CHANGE city={} actor={} guards={}",gate.city,id,witnesses.size());
                if(previous>=0&&current<0){Ledger.forLevel(l).mark(gate.city,id);v.crossed=true;v.waiting=false;v.leaveTicket(id);v.last=pos;return;}
            }
        }
        if(v.summoned&&!v.refused&&v.clearance==0&&now>v.inspectUntil){
            if(guard!=null)announce(guard,actor,"这边过不去。先在这儿等等。");
            v.inspectUntil=now+200;v.nextPath=0;
        }
        if(current>=0&&current<=20&&v.queued>0&&!v.summoned&&!cleared(v,gate,now)&&guard!=null){
            v.summoned=true;v.inspector=guard.getUUID();v.inspectUntil=now+200;v.convoy=GateCargo.attached(l,actor);
            if(throughWagon(actor)){
                // Along the same heading and lateral offset, never behind an already arriving wagon.
                // Stop abreast of the fixed inspector; the native vehicle still steers and brakes.
                double measured=Math.abs(gate.front(guard.position()));
                double inFront=Math.min(current,Math.max(2,Math.min(18,measured)));
                var stop=gate.point(sign*inFront,gate.side(pos));
                var feet=BlockPos.containing(stop);
                if(l.hasChunkAt(feet)&&l.getFluidState(feet).isEmpty()&&
                    l.getBlockState(feet.below()).isFaceSturdy(l,feet.below(),net.minecraft.core.Direction.UP)&&
                    l.getBlockState(feet).getCollisionShape(l,feet).isEmpty()&&
                    l.getBlockState(feet.above()).getCollisionShape(l,feet.above()).isEmpty()){
                    v.vehicleStop=stop;
                    LogUtils.getLogger().info("GODONE_GATE_WAGON_STATION {} stop={}", gate.at, stop);
                }
            }
            if(v.ticket!=null){
                v.ticket.sealed=true;v.manifest.addAll(riders(actor).keySet());
                LogUtils.getLogger().info("GODONE_GATE_SQUAD_SEALED city={} ticket={} actor={} registeredPresent={} riders={}",
                    gate.city,v.ticket.order,id,v.ticket.members.size(),v.manifest.size());
            }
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
            v.leaveTicket(id);v.clearance=0;v.summoned=false;v.crossed=true;v.directionGoal=null;
            v.last=pos;return;
        }
        if(v.summoned&&current>=-1&&current<=20&&!cleared(v,gate,now)&&!v.refused&&guard!=null){
            var station=v.vehicleStop!=null?v.vehicleStop:gate.point(gate.front(guard.position()),side*6.15);
            var cargo=v.cargo();
            Walker rider=v.bagsChecked&&v.passengerIndex<v.manifest.size()
                ? riders(actor).get(v.manifest.get(v.passengerIndex)):null;
            if(v.bagsChecked&&v.passengerIndex<v.manifest.size()&&rider==null){
                v.passengerIndex++;v.examining=0;v.last=pos;return;
            }
            if(v.vehicleStop==null&&v.bagsChecked&&rider==null&&cargo!=null){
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
            Entity target=rider!=null?rider:v.bagsChecked&&v.cargo()!=null?v.cargo():actor;
            if(v.accepted&&v.still>=9&&(v.vehicleStop!=null?atWagonStation(guard,target,pos,v):near(guard,target))){
                var aim=searchPoint(target);
                guard.getLookControl().setLookAt(aim.x,aim.y,aim.z,45,35);
                if(facing(guard,target)){
                    if(++v.examining==1){
                        guard.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                        if(v.bagsChecked)WalkerAmbientSpeech.gate(guard,"我再看看这件随行货物。");
                        LogUtils.getLogger().info("GODONE_GATE_CLOSE_LOOK city={} type={} blocks={}",gate.city,
                            v.bagsChecked?"cargo":"bag",Math.sqrt(guard.distanceToSqr(target)));
                    }
                    if(v.examining>=22){
                        if(!v.bagsChecked){
                            var observed=GateLaw.inspectPack(l,actor);v.observedGoods.addAll(observed);v.found=!observed.isEmpty();
                            v.bagsChecked=true;v.examining=0;v.nextPath=0;
                        }else if(rider!=null){
                            var observed=GateLaw.inspectPack(l,rider);
                            var riderCase=GateLaw.resolve(l,gate.city,guard,rider,observed);
                            boolean refused=Ledger.forLevel(l).wanted(gate.city,rider.getUUID())||!observed.isEmpty();
                            if(riderCase.held())v.holdForCustody=true;
                            if(refused)v.deniedPassengers.add(rider.getUUID());
                            LogUtils.getLogger().info("GODONE_GATE_SQUAD_PASSENGER_PACK city={} actor={} driver={} pass={}",gate.city,rider.getUUID(),id,!refused);
                            v.passengerIndex++;v.examining=0;v.nextPath=0;
                        }else if(cargo!=null){
                            var contents=GateCargo.attached(l,actor).contains(cargo)?cargoRead(v,cargo):GateCargo.Result.UNAVAILABLE;
                            if(contents==GateCargo.Result.UNAVAILABLE){
                                v.refused=true;
                                announce(guard,actor,"货物看不清，先别过去。");
                                v.last=pos;
                                return;
                            }
                            var observed=GateLaw.inspectCargo(l,actor,cargo);
                            if(observed.isEmpty()){
                                v.refused=true;announce(guard,actor,"货箱暂时打不开，先停在本侧。");v.last=pos;return;
                            }
                            v.observedGoods.addAll(observed.get());
                            v.found|=contents==GateCargo.Result.RESTRICTED||!observed.get().isEmpty();
                            LogUtils.getLogger().info("GODONE_GATE_CARGO_RESULT city={} entity={} type={} result={}",
                                gate.city,cargo.getUUID(),cargo.getType(),contents);
                            v.cargoIndex++;v.examining=0;v.nextPath=0;
                        }
                        if(v.cargo()==null&&v.passengerIndex>=v.manifest.size()){
                            if(v.ticket!=null){
                                var present=riders(actor);
                                // A newly seated person has no clearance on this sealed vehicle. Only dismount
                                // when vanilla can leave that person on the safe, same side of the road.
                                for(var entry:present.entrySet()){
                                    if(v.manifest.contains(entry.getKey())&&!v.deniedPassengers.contains(entry.getKey()))continue;
                                    if(!v.deniedPassengers.contains(entry.getKey())&&(!near(guard,entry.getValue())||!facing(guard,entry.getValue())))continue;
                                    if(!safeDismount(l,gate,v,entry.getValue())){
                                        v.refused=true;
                                        announce(guard,actor,"有乘客还不能过，先在本侧下车。");
                                        v.last=pos;return;
                                    }
                                    LogUtils.getLogger().info("GODONE_GATE_SQUAD_RIDER_SEPARATED city={} rider={} driver={} late={}",
                                        gate.city,entry.getKey(),id,!v.manifest.contains(entry.getKey()));
                                }
                            }
                            if(dev.realwalkers.transport.Handcart.ownsCart(actor)&&v.convoy.stream().noneMatch(dev.realwalkers.transport.Handcart.class::isInstance)){
                                v.refused=true;
                                announce(guard,actor,"随行货物变了，先别过去。");
                                v.last=pos;
                                return;
                            }
                            boolean wanted=Ledger.forLevel(l).wanted(gate.city,id);
                            var caseResult=GateLaw.resolve(l,gate.city,guard,actor,v.observedGoods);
                            v.holdForCustody|=caseResult.held();
                            v.refused=wanted||v.found||v.holdForCustody;
                            if(v.refused)announce(guard,actor,wanted?"通缉册上有你的名字。不能过。":
                                caseResult.reply().isEmpty()?"这批货暂时不能过。":caseResult.reply());
                            else{
                                v.clearedPassengers=v.ticket==null?Set.of():Set.copyOf(riders(actor).keySet());
                                v.clearance=now+20*30;announce(guard,actor,"查完了。进去吧。");
                            }
                            LogUtils.getLogger().info("GODONE_GATE_INSPECT city={} actor={} side={} pass={}",gate.city,id,v.outbound?"exit":"entry",!v.refused);
                        }
                    }
                }else v.examining=0;
            }else v.examining=0;
        }else v.still=0;
        if(v.holdForCustody){
            v.directionGoal=null;
            if(!dev.realwalkers.encounter.CityCustody.ownsMotion(actor))actor.getNavigation().stop();
        }
        if(v.refused&&!v.holdForCustody&&current>=0&&current<=20.5){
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
            if(v.vehicleStop!=null)v.directionGoal=null;
            else guide(l,actor,v,pos,gate.point(-3*sign,side*3.1),1.0);
        }
        if(current>20&&current>previous){v.leaveTicket(id);v.reset();v.clearance=0;}
        v.last=pos;
    }
    private static boolean badPack(Walker w){
        return GateCargo.scan(((dev.realwalkers.work.WorkerInventory)(Object)w).realwalkersWorkInventory(),
            i->i.is(PROHIBITED))==GateCargo.Result.RESTRICTED;
    }
    private static Map<UUID,Walker> riders(Walker driver){
        Map<UUID,Walker> out=new LinkedHashMap<>();
        var vehicle=driver.getVehicle();
        if(vehicle==null)return out;
        for(Entity e:vehicle.getPassengers())if(e instanceof Walker rider&&rider!=driver&&rider.isAlive()){
            out.put(rider.getUUID(),rider);
        }
        return out;
    }
    private static GateCargo.Result cargoRead(Visit v,Entity cargo){
        if(v.ticket==null)return GateCargo.examine(cargo,i->i.is(PROHIBITED));
        var cache=ticketCargo.computeIfAbsent(v.ticket,k->new HashMap<>());
        var stacks=new ArrayList<net.minecraft.world.item.ItemStack>();
        var open=GateCargo.examine(cargo,i->{stacks.add(i.copy());return false;});
        if(open==GateCargo.Result.UNAVAILABLE)return open;
        var previous=cache.get(cargo.getUUID());
        if(previous!=null&&net.minecraft.world.item.ItemStack.listMatches(previous.stacks,stacks))return previous.result;
        var result=GateCargo.scan(stacks,i->i.is(PROHIBITED));
        cache.put(cargo.getUUID(),new CargoRead(List.copyOf(stacks),result));
        return result;
    }
    private static boolean safeDismount(ServerLevel l,Gate gate,Visit v,Walker rider){
        Entity vehicle=rider.getVehicle();if(vehicle==null)return true;
        Vec3 p=vehicle.getDismountLocationForPassenger(rider);
        double dir=v.outbound?-1:1;
        var cell=BlockPos.containing(p);
        if(gate.front(p)*dir<1||gate.side(p)*gate.inboundSide()*dir<.8||!l.hasChunkAt(cell)
            ||!l.getBlockState(cell.below()).isFaceSturdy(l,cell.below(),net.minecraft.core.Direction.UP)
            ||!l.getFluidState(cell).isEmpty()||!l.noCollision(rider,rider.getBoundingBox().move(p.subtract(rider.position()))))return false;
        rider.stopRiding();return rider.getVehicle()==null;
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent ignored){source=null;gates=List.of();visits.clear();squadTickets.clear();ticketCargo.clear();enqueueSequence=0;}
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
