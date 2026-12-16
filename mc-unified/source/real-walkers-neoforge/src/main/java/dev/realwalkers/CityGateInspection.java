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
        boolean apron(Vec3 p){return lane(p)&&front(p)>=2&&front(p)<=13;}
    }
    private static final class Visit {
        Gate gate; Vec3 last; int still; long clearance; long lastPrompt=-100;
        boolean refused, summoned, accepted;
        UUID inspector;
        long inspectUntil;
        void reset(){summoned=false;refused=false;accepted=false;inspector=null;}
        Visit(Gate gate,Vec3 last){this.gate=gate;this.last=last;}
    }
    private static List<Gate> gates(){
        var latest=CityGateGuards.checkpoints();
        if(source!=latest){
            var result=new LinkedHashSet<Gate>();
            for(var post:latest){
                var at=post.gate(); int dx=post.at().getX()-at.getX(),dz=post.at().getZ()-at.getZ();
                // Generated posts encode the apron alongside the opening, eight across and seven out.
                if(!post.id().startsWith("capital_")||Math.min(Math.abs(dx),Math.abs(dz))!=7)continue;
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
        return v!=null&&v.summoned&&v.gate.apron(npc.getVehicle()==null?npc.position():npc.getVehicle().position())
            &&v.clearance<=npc.level().getGameTime();
    }
    private static Walker guard(ServerLevel level,Gate gate,LivingEntity entrant){
        Walker best=null;double distance=196;
        for(var post:CityGateGuards.checkpoints()){
            if(!gate.city.equals(post.faction())||!gate.at.equals(post.gate()))continue;
            if(level.getEntity(post.uuid(level.getSeed())) instanceof Walker actor&&actor.isAlive()
                &&CityGateGuards.ownsMotion(actor)&&actor.getTarget()==null&&actor.distanceToSqr(entrant)<distance){
                best=actor;distance=actor.distanceToSqr(entrant);
            }
        }
        return best;
    }
    /** Move the active inspector a couple of blocks up the verge, never across the lane. */
    static boolean attend(ServerLevel level,CityGateGuards.Post post,Walker guard){
        for(var row:visits.entrySet()){
            var v=row.getValue();
            if(!guard.getUUID().equals(v.inspector)||!v.summoned||v.refused||v.clearance>level.getGameTime()
               ||!(level.getEntity(row.getKey()) instanceof Walker visitor)||!visitor.isAlive())continue;
            var pos=visitor.getVehicle()==null?visitor.position():visitor.getVehicle().position();
            if(!v.gate.apron(pos))continue;
            var g=v.gate;int side=(int)Math.signum(g.side(Vec3.atBottomCenterOf(post.at())));
            var at=g.axisX?post.at().offset(0,0,-2*side):post.at().offset(-2*side,0,0);
            if(level.hasChunkAt(at)&&level.getBlockState(at.below()).isFaceSturdy(level,at.below(),net.minecraft.core.Direction.UP)){
                var dst=Vec3.atBottomCenterOf(at);
                if(guard.distanceToSqr(dst)>.72&&guard.getNavigation().isDone()&&
                    level.noCollision(guard,guard.getBoundingBox().move(dst.subtract(guard.position()))))
                    guard.getNavigation().moveTo(dst.x,dst.y,dst.z,.65);
            }
            guard.getLookControl().setLookAt(visitor,45,30);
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
    private static boolean cargoRestricted(ServerLevel level,LivingEntity actor){
        Entity mount=actor.getVehicle();
        if(mount!=null&&cargoContains(mount))return true;
        var nearby=level.getEntities(actor,actor.getBoundingBox().inflate(6,3,6),e->
            net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("astikorcartsredux"));
        for(Entity cart:nearby)try{
            var puller=cart.getClass().getMethod("getPulling").invoke(cart);
            if((puller==actor||(mount!=null&&puller==mount))&&cargoContains(cart))return true;
        }catch(ReflectiveOperationException ex){
            LogUtils.getLogger().debug("No native tow hook on {}",cart.getType(),ex);
        }
        return false;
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
                if(!gate.lane(pos)||gate.front(pos)<-8||gate.front(pos)>23||!live.add(actor.getUUID()))continue;
                inspect(l,gate,now,actor,pos);
            }
        }
        visits.keySet().retainAll(live);
    }
    private static void inspect(ServerLevel l,Gate gate,long now,Walker actor,Vec3 pos){
        UUID id=actor.getUUID();Visit v=visits.get(id);
        if(v==null||!v.gate.equals(gate)){visits.put(id,new Visit(gate,pos));return;}
        double current=gate.front(pos), previous=gate.front(v.last);
        Walker guard;
        if(v.inspector==null)guard=guard(l,gate,actor);
        else guard=l.getEntity(v.inspector) instanceof Walker onDuty&&onDuty.isAlive()&&onDuty.getTarget()==null?onDuty:null;
        if(v.summoned&&v.clearance==0&&now>v.inspectUntil){v.reset();}
        if(gate.apron(pos)&&current<previous-.005&&!v.summoned&&!cleared(v,gate,now)&&guard!=null){
            v.summoned=true;v.inspector=guard.getUUID();v.inspectUntil=now+160;
            guard.setGesture(now,SocialGesture.HERE);
            announce(guard,actor,actor.getVehicle()!=null?"靠边停一下。人和车都要查。":"先别进。停一下，我查查。");
            LogUtils.getLogger().info("GODONE_GATE_HALT city={} actor={}",gate.city,id);
        }
        if(v.summoned&&previous>=0&&current<0&&v.last.distanceToSqr(pos)<100){
            if(!cleared(v,gate,now)){
                Ledger.forLevel(l).mark(gate.city,id);
                if(guard!=null)announce(guard,actor,"拦住他！没查就进城了。");
                LogUtils.getLogger().info("GODONE_GATE_WANTED city={} actor={}",gate.city,id);
            }else LogUtils.getLogger().info("GODONE_GATE_ENTRY_CLEARED city={} actor={}",gate.city,id);
            v.clearance=0;v.reset();
        }
        if(v.summoned&&gate.apron(pos)&&!cleared(v,gate,now)&&!v.refused&&guard!=null){
            actor.getNavigation().stop();
            if(pos.distanceToSqr(v.last)<.0016)v.still++;else v.still=0;
            if(!v.accepted&&v.still>=9){
                v.accepted=true;
                actor.lookAt(guard,40,30);
                WalkerAmbientSpeech.gate(actor,actor.isPassenger()?"停稳了，你查吧。":"行，你查吧。");
                LogUtils.getLogger().info("GODONE_GATE_NPC_ANSWER city={} actor={}",gate.city,id);
            }
            if(v.accepted&&v.still>=33){
                boolean wanted=Ledger.forLevel(l).wanted(gate.city,id);
                var inventory=((dev.realwalkers.work.WorkerInventory)(Object)actor).realwalkersWorkInventory();
                boolean contraband=restricted(inventory)||cargoRestricted(l,actor);
                v.refused=wanted||contraband;
                if(v.refused)announce(guard,actor,wanted?"通缉册上有你的名字。不能进。":"东西不准带进城。回去吧。");
                else{v.clearance=now+20*30;announce(guard,actor,"查完了。进去吧。");}
                LogUtils.getLogger().info("GODONE_GATE_INSPECT city={} actor={} pass={}",gate.city,id,!v.refused);
                v.still=0;
            }
        }else v.still=0;
        if(current>16&&current>previous){v.reset();v.clearance=0;}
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
