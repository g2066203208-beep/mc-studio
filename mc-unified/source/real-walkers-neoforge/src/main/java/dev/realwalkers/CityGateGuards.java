package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Guards are posted off-lane, not admitted by the traveler scheduler. */
@EventBusSubscriber(modid="realwalkers")
public final class CityGateGuards {
    private static final String POST="GodoneCityGatePost";
    private static List<Post> posts=List.of();
    private static final Map<Post,Boolean> roadSafe=new HashMap<>();
    private static Object routeVersion;
    private static boolean capitalResolved;
    private CityGateGuards(){}
    record Post(String id,String faction,BlockPos gate,BlockPos at){
        UUID uuid(long seed){return UUID.nameUUIDFromBytes(("godone/gate/"+seed+"/"+id).getBytes(StandardCharsets.UTF_8));}
    }
    public static boolean ownsMotion(Walker w){return active()&&w.getPersistentData().contains(POST);}
    public static void refreshCapitalPosts(){capitalResolved=false;posts=posts.stream().filter(p->!p.id.startsWith("capital_")).toList();}
    static boolean active(){return !posts.isEmpty();}
    static List<Post> checkpoints(){return posts;}
    static Post parse(String row){
        var p=row.split("\t",-1);
        if(p.length!=8||!p[0].matches("[a-z0-9_-]{1,45}")||!p[1].matches("[a-z0-9_-]{1,24}"))throw new IllegalArgumentException("bad post");
        var gate=new BlockPos(Integer.parseInt(p[2]),Integer.parseInt(p[3]),Integer.parseInt(p[4]));
        var at=new BlockPos(Integer.parseInt(p[5]),Integer.parseInt(p[6]),Integer.parseInt(p[7]));
        double dx=(double)at.getX()-gate.getX(),dz=(double)at.getZ()-gate.getZ(),delta=dx*dx+dz*dz;
        if(delta<36||delta>400||Math.abs((long)gate.getY()-at.getY())>6)throw new IllegalArgumentException("post outside apron");
        return new Post(p[0],p[1],gate,at);
    }
    @SubscribeEvent public static void start(ServerStartedEvent ev){
        posts=List.of();roadSafe.clear();routeVersion=null;capitalResolved=false;
        var f=ev.getServer().getWorldPath(LevelResource.ROOT).resolve("data/godone-city-gate-posts.tsv");
        try{
            if(!Files.isRegularFile(f)||Files.size(f)>8192)return;
            var out=new ArrayList<Post>();var ids=new HashSet<String>();var locs=new HashSet<BlockPos>();var counts=new HashMap<String,Integer>();
            for(String line:Files.readAllLines(f)){
                if(line.isBlank()||line.stripLeading().startsWith("#"))continue;
                Post p=parse(line);
                if(out.size()>=32||!ids.add(p.id)||!locs.add(p.at)||counts.merge(p.faction,1,Integer::sum)>2)throw new IllegalArgumentException("post cap/duplicate");
                out.add(p);
            }
            posts=List.copyOf(out);
            LogUtils.getLogger().info("GODONE_GUARD_POSTS count={}",posts.size());
        }catch(Exception ex){LogUtils.getLogger().warn("Godone city guard posts invalid",ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent e){posts=List.of();roadSafe.clear();routeVersion=null;capitalResolved=false;}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var clock=e.getServer();var level=clock.overworld();int t=clock.getTickCount();
        if(t%10!=0||level.players().isEmpty())return;
        discoverCapitalPosts(level);
        if(posts.isEmpty())return;
        for(int i=0;i<posts.size();i++){
            Post p=posts.get(i);
            if(!level.isPositionEntityTicking(p.at))continue;
            var actor=level.getEntity(p.uuid(level.getSeed()));
            if(!audience(level,p.at)){
                if(actor instanceof Walker guard)settle(guard);
                continue;
            }
            if(actor==null && Math.floorMod(t/10+i,10)==0)spawn(level,p);
            if(actor instanceof Walker guard&&guard.isAlive()&&p.id.equals(guard.getPersistentData().getString(POST))){
                if(p.id.startsWith("capital_")){WhiteTowerArmor.upgradeLegacyShieldPost(guard);GuardKit.issue(guard);}
                hold(level,p,guard);
            }
        }
    }
    private static void discoverCapitalPosts(ServerLevel level){
        if(capitalResolved)return;
        var server=level.getServer();
        var claims=dev.realwalkers.territory.TerritoryHundredRuntime.claims(server);
        var road=dev.realwalkers.territory.TerritoryHundredRuntime.roadNetwork(server);
        var ward=dev.realwalkers.territory.CapitalWard.active(level);
        if(ward==null||claims.isEmpty()||road.isEmpty())return;
        var capital=claims.getFirst();
        var b=dev.realwalkers.territory.VillageCapitalWalls.plan(capital,claims,road.get(),ward,level.getSeed());
        var out=new ArrayList<>(posts);
        var entrances=new ArrayList<>(b.gates());
        entrances.addAll(dev.realwalkers.territory.CapitalAuxiliaryGates.gates(level));
        for(var gate:entrances){
            var origin=new BlockPos(gate.x(),ward.core(),gate.z());
            int outward=gate.alongX()?Integer.signum(gate.z()-capital.centerZ()):Integer.signum(gate.x()-capital.centerX());
            if(outward==0)outward=1;
            // Directions are named from the exterior looking into the opening.
            int inboundSide=gate.alongX()?outward:-outward;
            int[][] layout={{7,8,inboundSide},{10,8,inboundSide},{-7,8,-inboundSide},{-9,8,-inboundSide}};
            String[] suffix={inboundSide>0?"b":"a","in_support",inboundSide>0?"a":"b","out_support"};
            for(int i=0;i<layout.length;i++){
                var q=layout[i];
                var at=gate.alongX()?origin.offset(q[1]*q[2],0,q[0]*outward):origin.offset(q[0]*outward,0,q[1]*q[2]);
                if(ward.contains(at.getX()+.5,at.getY()+.5,at.getZ()+.5))
                    out.add(new Post("capital_"+gate.x()+"_"+gate.z()+"_"+suffix[i],"realm_001",origin,at));
            }
        }
        posts=List.copyOf(out);capitalResolved=true;
        LogUtils.getLogger().info("GODONE_CAPITAL_GUARD_POSTS capital={} posts={}",capital.id(),posts.stream().filter(p->p.faction().equals("realm_001")).count());
    }

    private static void settle(Walker guard){
        if(!guard.getNavigation().isDone())guard.getNavigation().stop();
        if(guard.getTarget()!=null)guard.setTarget(null);
        guard.journeyCombatVisual(false);
    }
    private static boolean audience(ServerLevel level,BlockPos p){
        for(var watch:level.players())if(watch.isAlive()&&!watch.isSpectator()&&watch.distanceToSqr(Vec3.atBottomCenterOf(p))<=54*54)return true;
        return false;
    }
    private static boolean safeRoad(Post p){
        var route=RoadTravelers.registeredRoad();
        if(route!=routeVersion){routeVersion=route;roadSafe.clear();}
        return roadSafe.computeIfAbsent(p,k->{
            for(var q:route)if(Math.abs(p.at.getY()-q.getY())<=2){
                double dx=q.getX()-p.at.getX(),dz=q.getZ()-p.at.getZ();
                if(dx*dx+dz*dz<25)return false;
            }
            return true;
        });
    }
    private static void spawn(ServerLevel w,Post p){
        BlockPos at=p.at;int cx=at.getX()>>4,cz=at.getZ()>>4;
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
            if(!w.isPositionEntityTicking(new BlockPos((cx+dx)*16+8,at.getY(),(cz+dz)*16+8)))return;
        if(!safeRoad(p)||!w.getWorldBorder().isWithinBounds(at)||!w.getFluidState(at).isEmpty()||
                !w.getBlockState(at.below()).isFaceSturdy(w,at.below(),Direction.UP))return;
        Walker guard=Walkers.TYPE.get().create(w);
        if(guard==null)return;
        guard.setUUID(p.uuid(w.getSeed()));Vec3 feet=Vec3.atBottomCenterOf(at);
        float yaw=(float)Math.toDegrees(Math.atan2(at.getX()-p.gate.getX(),p.gate.getZ()-at.getZ()));
        guard.moveTo(feet.x,feet.y,feet.z,yaw,0);
        if(!w.noCollision(guard,guard.getBoundingBox()))return;
        guard.setPersistenceRequired();guard.assignSocial(p.faction,"reserved");guard.getPersistentData().putString(POST,p.id);
        guard.setCustomName(Component.literal(p.faction.equals("realm_001")?"村民城守卫":"Gate Guard"));
        NpcUniforms.forGate(guard,p.faction);
        if(w.addFreshEntity(guard))LogUtils.getLogger().info("GODONE_GATE_GUARD post={} npc={} armor={}",p.id,guard.getUUID(),guard.getItemBySlot(EquipmentSlot.CHEST));
    }
    private static void hold(ServerLevel w,Post p,Walker g){
        if(g.isPassenger()||!g.onGround())return;
        if(g.getTarget()==null&&CityGateInspection.attend(w,p,g))return;
        var home=Vec3.atBottomCenterOf(p.at);
        if(g.distanceToSqr(home)>.65){
            if(g.getNavigation().isDone())g.getNavigation().moveTo(home.x,home.y,home.z,.74);
            return;
        }
        LivingEntity target=null;double best=16;int seen=0;
        for(var mob:w.getEntitiesOfClass(LivingEntity.class,new AABB(p.at).inflate(4,2,4),e->e instanceof Enemy&&e.isAlive())){
            double dist=g.distanceToSqr(mob);
            if(dist<best&&!g.isAlliedTo(mob)&&++seen<=4&&g.hasLineOfSight(mob)){target=mob;best=dist;}
        }
        if(target==null){
            settle(g);
            var outward=home.subtract(Vec3.atBottomCenterOf(p.gate)).multiply(1,0,1);
            // Face the incoming lane; look at a real approaching traveler, not a timed head shake.
            var look=home.add(outward.scale(.65));
            double closest=60;
            for(var visitor:w.getEntitiesOfClass(Walker.class,g.getBoundingBox().inflate(8,2,8),
                    actor->actor.isAlive()&&!ownsMotion(actor)&&actor.getDeltaMovement().horizontalDistanceSqr()>.002)){
                var ahead=visitor.position().subtract(home);
                if(ahead.dot(outward)<0||ahead.lengthSqr()>=closest||!g.hasLineOfSight(visitor))continue;
                closest=ahead.lengthSqr();look=visitor.getEyePosition();
            }
            g.getLookControl().setLookAt(look.x,closest<60?look.y:g.getEyeY()-.12,look.z,25,15);
            return;
        }
        g.setTarget(target);g.lookAt(target,35,30);g.journeyCombatVisual(true);
        if(Duel.weaponEligible(g)){
            if(Duel.battlePending(g)==null&&Duel.inRange(g,target)&&Duel.canContact(g,target))Duel.requestAttack(g,target);
        }else if(best<=4.2){
            g.swing(InteractionHand.MAIN_HAND);g.doHurtTarget(target);
        }
    }
    @SubscribeEvent public static void protectNeutral(LivingIncomingDamageEvent e){
        if(e.getSource().getEntity() instanceof Walker g&&(ownsMotion(g)||RoadThreats.isEscort(g))&&
                (!(e.getEntity() instanceof Enemy)||g.isAlliedTo(e.getEntity())))e.setCanceled(true);
    }
}
