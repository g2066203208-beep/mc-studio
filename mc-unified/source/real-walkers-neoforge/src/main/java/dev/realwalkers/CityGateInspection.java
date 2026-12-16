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
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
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
        Gate gate; Vec3 last; int still; long clearance; long lastPrompt=-100;
        boolean refused, summoned, accepted;
        UUID inspector;
        long inspectUntil,nextPath;
        int examining;
        Entity cargo;
        Vec3 directionGoal;
        boolean outbound, crossed;
        boolean bagsChecked, found;
        void reset(){summoned=false;refused=false;accepted=false;inspector=null;examining=0;bagsChecked=false;found=false;cargo=null;nextPath=0;directionGoal=null;outbound=false;crossed=false;}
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
        return v!=null&&(v.directionGoal!=null||v.summoned&&!v.refused&&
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
            Entity target=v.bagsChecked&&v.cargo!=null?v.cargo:visitor;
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
    private static boolean restricted(Container inventory){
        for(int i=0;i<inventory.getContainerSize();i++)if(inventory.getItem(i).is(PROHIBITED))return true;
        return false;
    }
    private static Entity carriedVehicle(ServerLevel level,LivingEntity actor){
        Entity mount=actor.getVehicle();
        var nearby=level.getEntities(actor,actor.getBoundingBox().inflate(6,3,6),e->
            net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("astikorcartsredux"));
        for(Entity cart:nearby)try{
            var puller=cart.getClass().getMethod("getPulling").invoke(cart);
            if(puller==actor||(mount!=null&&puller==mount))return cart;
        }catch(ReflectiveOperationException ex){
            LogUtils.getLogger().debug("No native tow hook on {}",cart.getType(),ex);
        }
        return mount;
    }
    private static boolean cargoContains(Entity vehicle){
        var cap=vehicle.getCapability(Capabilities.ItemHandler.ENTITY);
        if(cap!=null)for(int i=0;i<cap.getSlots();i++)if(cap.getStackInSlot(i).is(PROHIBITED))return true;
        if(!net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType()).getNamespace().equals("astikorcartsredux"))return false;
        try{
            if(vehicle.getClass().getMethod("getCargo").invoke(vehicle) instanceof Iterable<?> stacks)
                for(Object stack:stacks)if(stack instanceof ItemStack item&&item.is(PROHIBITED))return true;
        }catch(ReflectiveOperationException ignored){} // passenger carts need not have storage
        return false;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var l=event.getServer().overworld();long now=l.getGameTime();
        var checkpoints=gates();if(checkpoints.isEmpty())return;
        var live=new HashSet<UUID>();
        for(Gate gate:checkpoints){
            if(!l.isPositionEntityTicking(gate.at))continue;
            var area=new AABB(gate.at).inflate(26,9,26);
            for(Walker actor:l.getEntitiesOfClass(Walker.class,area,npc->npc.isAlive()&&!CityGateGuards.ownsMotion(npc)
                    &&(!npc.isPassenger()||npc.getVehicle().getFirstPassenger()==npc))){
                var pos=actor.getVehicle()==null?actor.position():actor.getVehicle().position();
                if(!gate.lane(pos)||gate.front(pos)<-15||gate.front(pos)>23||!live.add(actor.getUUID()))continue;
                inspect(l,gate,now,actor,pos);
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
        if(!v.summoned)v.outbound=raw<0;
        int sign=v.outbound?-1:1, side=gate.inboundSide()*sign;
        double current=raw*sign, previous=lastRaw*sign;
        Walker guard;
        if(v.inspector==null)guard=guard(l,gate,actor,v.outbound);
        else guard=l.getEntity(v.inspector) instanceof Walker onDuty&&onDuty.isAlive()&&onDuty.getTarget()==null?onDuty:null;
        if(v.summoned&&!v.refused&&v.clearance==0&&now>v.inspectUntil){
            if(guard!=null)announce(guard,actor,"这边过不去。先在这儿等等。");
            v.inspectUntil=now+200;v.nextPath=0;
        }
        if(current>=1&&current<=19&&current<previous-.005&&!v.summoned&&!cleared(v,gate,now)&&guard!=null){
            v.summoned=true;v.inspector=guard.getUUID();v.inspectUntil=now+200;v.cargo=carriedVehicle(l,actor);
            guard.setGesture(now,SocialGesture.HERE);
            announce(guard,actor,v.cargo!=null?"停一下，人和车都要查。":"先别进。停一下，我查查。");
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
            if(v.bagsChecked&&v.cargo!=null){
                // The puller advances just enough to bring the actual cargo alongside the station.
                var lead=actor.position().subtract(v.cargo.position()).multiply(1,0,1);
                if(actor.getVehicle()==null&&lead.horizontalDistanceSqr()<36)
                    station=station.add(lead);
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
            Entity target=v.bagsChecked&&v.cargo!=null?v.cargo:actor;
            if(v.accepted&&v.still>=9&&near(guard,target)){
                var aim=searchPoint(target);
                guard.getLookControl().setLookAt(aim.x,aim.y,aim.z,45,35);
                if(facing(guard,target)){
                    if(++v.examining==1){
                        guard.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                        if(v.bagsChecked)WalkerAmbientSpeech.gate(guard,"我再看看车上。");
                        LogUtils.getLogger().info("GODONE_GATE_CLOSE_LOOK city={} type={} blocks={}",gate.city,
                            v.bagsChecked?"cargo":"bag",Math.sqrt(guard.distanceToSqr(target)));
                    }
                    if(v.examining>=22){
                        if(!v.bagsChecked){
                            v.found=restricted(((dev.realwalkers.work.WorkerInventory)(Object)actor).realwalkersWorkInventory());
                            v.bagsChecked=true;v.examining=0;v.nextPath=0;
                        }else if(v.cargo!=null)v.found|=cargoContains(v.cargo);
                        if(v.cargo==null||v.examining>=22){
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
        if(v.summoned&&cleared(v,gate,now)&&current>0){
            guide(l,actor,v,pos,gate.point(-3*sign,side*3.1),1.0);
        }
        if(current>20&&current>previous){v.reset();v.clearance=0;}
        v.last=pos;
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent ignored){source=null;gates=List.of();visits.clear();}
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
