package dev.realwalkers;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Lightweight game patrols. The world is queried only where vanilla already ticks entities. */
@EventBusSubscriber(modid="realwalkers")
public final class CityPatrols extends SavedData {
    static final String MEMBER="GodoneCityPatrol";
    static final int CADENCE=10, SCOUT_CADENCE=80, WAKE_RADIUS=56, MAX_TOWNS=100, MAX_PATHS_PER_PULSE=4;
    static final Factory<CityPatrols> FACTORY=new Factory<>(CityPatrols::new,CityPatrols::load,null);
    private static final class StreetMaterial {
      static final Set<Block> BLOCKS=Set.of(Blocks.BRICKS,Blocks.STONE_BRICKS,Blocks.COBBLESTONE,
        Blocks.ANDESITE,Blocks.POLISHED_ANDESITE,Blocks.DIRT_PATH,Blocks.GRAVEL,Blocks.MOSSY_COBBLESTONE,
        Blocks.DEEPSLATE_BRICKS,Blocks.COBBLED_DEEPSLATE,Blocks.STONE,Blocks.COARSE_DIRT);
    }
    static final String[] LABEL={"驻地","巡逻","支援","护送"};
    final Map<String,Town> towns=new LinkedHashMap<>();
    int turn, scouts;
    record Alarm(UUID target,BlockPos place,long expiry) {}
    record Order(UUID escort,long expiry) {}
    static final class Town {
        final List<UUID> roster=new ArrayList<>();
        final Map<UUID,Step> steps=new HashMap<>();
        List<BlockPos> route=List.of();
        Alarm alarm; Order order;
        int reached, repairs;
    }
    static final class Step {int next=-1, mode=-1, failures; long retry; BlockPos goal;}
    static CityPatrols get(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,"godone_city_patrols");}
    public static boolean ownsMotion(Walker w){return w.getPersistentData().contains(MEMBER);}
    static Town enable(ServerLevel l,String area){
        var d=get(l);
        if(area.isEmpty()||d.towns.size()>=MAX_TOWNS&&!d.towns.containsKey(area))return null;
        var town=d.towns.get(area);if(town!=null)return town;
        town=new Town();d.towns.put(area,town);d.setDirty();return town;
    }
    static String area(ServerLevel l,BlockPos p){return WantedWarrants.location(l,p);}
    static boolean loaded(ServerLevel l,BlockPos p){return l.hasChunkAt(p)&&l.isPositionEntityTicking(p);}
    static boolean walkable(ServerLevel l,BlockPos p){
        if(!loaded(l,p)||!l.getWorldBorder().isWithinBounds(p)||!l.getFluidState(p).isEmpty())return false;
        var floor=p.below();
        return l.getBlockState(floor).isFaceSturdy(l,floor,Direction.UP)
            &&l.getBlockState(p).getCollisionShape(l,p).isEmpty()
            &&l.getBlockState(p.above()).getCollisionShape(l,p.above()).isEmpty();
    }
    static boolean street(ServerLevel l,BlockPos p){
        return walkable(l,p)&&StreetMaterial.BLOCKS.contains(l.getBlockState(p.below()).getBlock());
    }
    /** Ground-level samples from the real street surface; no coordinates or city names are authored. */
    static BlockPos pavedAt(ServerLevel l,int x,int z,Integer floor,String area){
        var probe=new BlockPos(x,l.getSeaLevel(),z); if(!loaded(l,probe))return null;
        int top=floor==null?l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z):floor+2;
        int bottom=floor==null?top:floor-2;
        for(int y=top;y>=bottom;y--){
            var p=new BlockPos(x,y,z);
            if(street(l,p)&&area.equals(area(l,p)))return p;
        }
        return null;
    }
    static List<BlockPos> survey(ServerLevel l,BlockPos from,String area){
        // A bounded local sample on the block grid; chunk ownership is checked before drafting points.
        var ward=dev.realwalkers.territory.CapitalWard.active(l);
        Integer floor=ward!=null&&ward.contains(from.getX()+.5,ward.core(),from.getZ()+.5)?ward.core():null;
        var result=new ArrayList<BlockPos>(); int spacing=4;
        for(int dz=-20;dz<=20;dz+=spacing)for(int dx=-20;dx<=20;dx+=spacing){
            var p=pavedAt(l,from.getX()+dx,from.getZ()+dz,floor,area);
            if(p!=null)result.add(p);
        }
        return result;
    }
    static boolean sameLoadedPath(ServerLevel l,Path path,String area){
        if(path==null||!path.canReach())return false;
        for(int i=0;i<path.getNodeCount();i++){
            var p=path.getNodePos(i);
            if(!loaded(l,p)||!area.equals(area(l,p)))return false;
        }
        return true;
    }
    static List<BlockPos> calculatedRoute(BlockPos anchor,List<BlockPos> points){
        var list=new ArrayList<BlockPos>();
        // Select one point in each quadrant; a single straight road still gets two endpoints.
        for(int sector=0;sector<4;sector++){
            final int s=sector;
            points.stream().filter(p->sector(anchor,p)==s&&p.distSqr(anchor)>=36&&p.distSqr(anchor)<=460)
                .min(Comparator.comparingDouble((BlockPos p)->Math.abs(p.distSqr(anchor)-150)).thenComparingLong(BlockPos::asLong))
                .ifPresent(list::add);
        }
        if(list.size()<2)return List.of();
        list.addFirst(anchor);return List.copyOf(list);
    }
    static int sector(BlockPos anchor,BlockPos p){
        return (p.getX()>=anchor.getX()?(p.getZ()>=anchor.getZ()?0:3):(p.getZ()>=anchor.getZ()?1:2));
    }
    static List<BlockPos> spawnPlaces(ServerLevel l,BlockPos end,List<BlockPos> points){
        var nearby=points.stream().filter(p->p.distSqr(end)<=82).sorted(Comparator
            .comparingDouble((BlockPos p)->p.distSqr(end)).thenComparingLong(BlockPos::asLong)).toList();
        return nearby.size()>=2?nearby:List.of();
    }
    static void scout(ServerLevel l,String area,Town town,ServerPlayer p){
        if(!town.roster.isEmpty()||p.isSpectator())return;
        var points=survey(l,p.blockPosition(),area);
        if(points.size()<8)return;
        var anchor=points.stream().min(Comparator.comparingDouble((BlockPos x)->x.distSqr(p.blockPosition()))
            .thenComparingLong(BlockPos::asLong)).orElseThrow();
        var route=calculatedRoute(anchor,points);
        if(route.size()<3)return;
        var spots=spawnPlaces(l,anchor,points);
        for(var at:spots){
            if(town.roster.size()==2)break;
            var w=Walkers.TYPE.get().create(l);if(w==null)break;
            var v=Vec3.atBottomCenterOf(at);
            if(p.distanceToSqr(v)<9) continue;
            w.moveTo(v.x,v.y,v.z,p.getYRot(),0);
            if(!l.noCollision(w,w.getBoundingBox())||!l.getEntities(w,w.getBoundingBox(),e->!e.isSpectator()).isEmpty())continue;
            w.setPersistenceRequired();w.assignSocial(area,"reserved");w.stopWalking();
            w.getPersistentData().putString(MEMBER,area);
            w.setCustomName(Component.literal(town.roster.isEmpty()?"城市巡逻 · 队长":"城市巡逻 · 队员"));
            NpcUniforms.forEscort(w);
            if(l.addFreshEntity(w))town.roster.add(w.getUUID());
        }
        if(!town.roster.isEmpty()){town.route=route;get(l).setDirty();}
    }
    static boolean audience(ServerLevel l,Walker w){
        for(var p:l.players())if(p.isAlive()&&p.distanceToSqr(w)<=WAKE_RADIUS*WAKE_RADIUS)return true;
        return false;
    }
    static int shift(long day){long t=Math.floorMod(day,24000);return t>=12000&&t<23000?1:0;}
    static boolean request(ServerLevel l,String area,LivingEntity suspect,BlockPos p){
        if(area.isEmpty()||!area.equals(area(l,p))||!loaded(l,p))return false;
        var town=get(l).towns.get(area);if(town==null||town.route.size()<3)return false;
        var previous=town.alarm;long now=l.getGameTime();UUID id=suspect==null?null:suspect.getUUID();
        if(previous!=null&&previous.expiry>now){
            if(!Objects.equals(previous.target,id)||previous.place.distSqr(p)<16)return false;
        }
        town.alarm=new Alarm(id,p.immutable(),now+400);return true;
    }
    @SubscribeEvent public static void attacked(LivingIncomingDamageEvent e){
        if(!(e.getEntity() instanceof Walker w)||!ownsMotion(w)||!(w.level() instanceof ServerLevel l)
          ||!(e.getSource().getEntity() instanceof Enemy)||!(e.getSource().getEntity() instanceof LivingEntity hostile)
          ||!w.hasLineOfSight(hostile))return;
        request(l,w.getPersistentData().getString(MEMBER),hostile,hostile.blockPosition());
    }
    static BlockPos stopNear(ServerLevel l,BlockPos center,String area,int idx){
        var dirs=Direction.Plane.HORIZONTAL;
        for(var d:dirs){
            var q=center.relative(idx==0?d:d.getOpposite(),2);
            for(int dy:new int[]{0,1,-1}){var p=q.above(dy);if(walkable(l,p)&&area.equals(area(l,p)))return p;}
        }
        return null;
    }
    static int steer(ServerLevel l,String area,Town town,Walker w,int idx,int permits){
        if(CivicCell.busy(l,w))return permits;
        var nav=w.getNavigation();var s=town.steps.computeIfAbsent(w.getUUID(),k->new Step());long now=l.getGameTime();
        if(!loaded(l,w.blockPosition())||!audience(l,w)||w.isPassenger()||w.isLawfullyRestrained()||!w.isAlive()){
            if(!w.isLawfullyRestrained()&&s.goal!=null)nav.stop();
            s.goal=null;s.mode=-1;return permits;
        }
        int shift=shift(l.getDayTime());
        int mode=town.roster.size()==1||idx==shift?1:0;
        BlockPos to=null;
        var alarm=town.alarm;
        if(alarm!=null&&alarm.expiry>now&&mode==1){
            var entity=alarm.target==null?null:l.getEntity(alarm.target);
            var place=entity instanceof LivingEntity x&&x.isAlive()&&area.equals(area(l,x.blockPosition()))
                &&(!CitySafety.isReported(l,area,x.getUUID())||w.hasLineOfSight(x))?x.blockPosition():alarm.place;
            if(place.distSqr(w.blockPosition())<=48*48&&loaded(l,place)){
                to=stopNear(l,place,area,idx);
                if(to!=null){
                    mode=2;
                    if(entity instanceof LivingEntity x&&x.isAlive()&&w.hasLineOfSight(x)){
                        w.getLookControl().setLookAt(x,30,25);
                        if(CitySafety.attend(l,area,w,x)){town.alarm=null;nav.stop();return permits;}
                        if(x instanceof Enemy&&w.distanceToSqr(x)<5&&now%20==0){w.swing(InteractionHand.MAIN_HAND);w.doHurtTarget(x);}
                    }
                }
            }
        }
        if(mode!=2&&mode==1&&town.order!=null&&town.order.expiry>now&&town.order.escort!=null
                &&l.getEntity(town.order.escort) instanceof ServerPlayer p&&p.isAlive()&&!p.isSpectator()
                &&area.equals(area(l,p.blockPosition()))&&p.distanceToSqr(w)<=48*48){
            to=stopNear(l,p.blockPosition(),area,idx);if(to!=null)mode=3;
        }
        if(s.mode!=mode){s.mode=mode;s.goal=null;s.retry=now;s.next=-1;s.failures=0;nav.stop();}
        if(mode==0){to=town.route.getFirst();if(town.roster.size()>1){var q=stopNear(l,to,area,idx);if(q!=null)to=q;}}
        if(mode==1){
            if(s.next<0)s.next=1;
            to=town.route.get(s.next);
            if(w.reached(to)){
                town.reached++;s.next=(s.next+1)%town.route.size();s.failures=0;s.retry=now+20;
                to=town.route.get(s.next);nav.stop();s.goal=null;
            }
        }
        if(to==null||w.reached(to)||!walkable(l,to)||!area.equals(area(l,to))||now<s.retry||permits<=0)return permits;
        if(!nav.isDone()&&s.goal!=null&&(s.goal.equals(to)||s.goal.distSqr(to)<9))return permits;
        if(!nav.isDone()&&now<s.retry+10)return permits;
        var path=nav.createPath(to,0);permits--;
        if(sameLoadedPath(l,path,area)&&nav.moveTo(path,mode==2?1.0:.72)){
            s.goal=to;s.retry=now+30;s.failures=0;
        }else{
            s.retry=now+Math.min(200,40+20L*s.failures++);s.goal=null;
            if(mode==1&&s.failures>=3){s.next=(s.next+1)%town.route.size();s.failures=0;town.repairs++;}
        }
        return permits;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var l=e.getServer().overworld();int t=e.getServer().getTickCount();
        if(t%CADENCE!=0||l.players().isEmpty())return;
        var db=get(l);if(db.towns.isEmpty())return;
        if(t%SCOUT_CADENCE==0){
            var candidates=l.players();var p=candidates.get(Math.floorMod(db.scouts++,candidates.size()));
            var a=area(l,p.blockPosition());var town=db.towns.get(a);
            if(town!=null)scout(l,a,town,p);
        }
        int permits=MAX_PATHS_PER_PULSE;var entries=new ArrayList<>(db.towns.entrySet());
        int start=Math.floorMod(db.turn++,entries.size());
        for(int k=0;k<entries.size();k++){
            var entry=entries.get((start+k)%entries.size());var town=entry.getValue();
            if(town.route.size()<3)continue;
            for(int i=0;i<town.roster.size();i++){
                if(l.getEntity(town.roster.get(i)) instanceof Walker w&&entry.getKey().equals(w.getPersistentData().getString(MEMBER)))
                    permits=steer(l,entry.getKey(),town,w,i,permits);
            }
        }
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var root=Commands.literal("godone_city_patrol");
        root.then(Commands.literal("enable").requires(s->s.hasPermission(2)).executes(c->{
            var p=c.getSource().getPlayerOrException();var l=p.serverLevel();var a=area(l,p.blockPosition());var town=enable(l,a);
            if(town==null){c.getSource().sendFailure(Component.literal("请先进入领地。"));return 0;}
            c.getSource().sendSuccess(()->Component.literal("巡逻已启用：自动从加载中的道路选点。"),true);return 1;
        }));
        root.then(Commands.literal("status").executes(c->{
            var p=c.getSource().getPlayerOrException();var l=p.serverLevel();var town=get(l).towns.get(area(l,p.blockPosition()));
            if(town==null){c.getSource().sendFailure(Component.literal("这里还没有巡逻编制。"));return 0;}
            var modes=town.roster.stream().filter(id->l.getEntity(id) instanceof Walker).map(id->town.steps.get(id))
                .filter(Objects::nonNull).filter(s->s.mode>=0).map(s->LABEL[s.mode]).toList();
            c.getSource().sendSuccess(()->Component.literal("编制 "+town.roster.size()+"｜路线点 "+town.route.size()+"｜已抵达 "+town.reached+" 次｜当前 "+modes),false);return 1;
        }));
        root.then(Commands.literal("rally").requires(s->s.hasPermission(2)).then(Commands.argument("point",BlockPosArgument.blockPos()).executes(c->{
            var p=c.getSource().getPlayerOrException();var l=p.serverLevel();var at=BlockPosArgument.getLoadedBlockPos(c,"point");
            if(p.distanceToSqr(Vec3.atBottomCenterOf(at))>48*48||!request(l,area(l,p.blockPosition()),null,at)){
                c.getSource().sendFailure(Component.literal("集结点须为附近本领地，且当前没有其他警情。"));return 0;}
            c.getSource().sendSuccess(()->Component.literal("当班巡逻队已收到集结令。"),true);return 1;
        })));
        root.then(Commands.literal("escort").requires(s->s.hasPermission(2)).executes(c->{
            var p=c.getSource().getPlayerOrException();var l=p.serverLevel();var town=get(l).towns.get(area(l,p.blockPosition()));
            if(town==null||town.roster.isEmpty())return 0;
            town.order=new Order(p.getUUID(),l.getGameTime()+1200);
            c.getSource().sendSuccess(()->Component.literal("巡逻队护送已请求，限本领地一分钟。"),true);return 1;
        }));
        e.getDispatcher().register(root);
    }
    static CityPatrols load(CompoundTag n,HolderLookup.Provider p){
        var d=new CityPatrols();
        for(var raw:n.getList("Towns",Tag.TAG_COMPOUND)){
            if(d.towns.size()>=MAX_TOWNS)break;
            var row=(CompoundTag)raw;var name=row.getString("Territory");
            if(name.isEmpty()||d.towns.containsKey(name))continue;
            var t=new Town();var route=Arrays.stream(row.getLongArray("Route")).limit(5).mapToObj(BlockPos::of).distinct().toList();
            if(route.size()>=3){
                t.route=route;
                for(var item:row.getList("Roster",Tag.TAG_COMPOUND))
                    if(t.roster.size()<2&&((CompoundTag)item).hasUUID("Id")){var id=((CompoundTag)item).getUUID("Id");if(!t.roster.contains(id))t.roster.add(id);}
            }
            d.towns.put(name,t);
        }
        return d;
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider p){
        var list=new ListTag();
        towns.forEach((name,t)->{
            var row=new CompoundTag();row.putString("Territory",name);
            row.putLongArray("Route",t.route.stream().mapToLong(BlockPos::asLong).toArray());
            var roster=new ListTag();for(var id:t.roster){var tag=new CompoundTag();tag.putUUID("Id",id);roster.add(tag);}
            row.put("Roster",roster);list.add(row);
        });
        n.put("Towns",list);return n;
    }
}
