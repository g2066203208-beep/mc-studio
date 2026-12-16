package dev.realwalkers;

import com.mojang.logging.LogUtils;
import dev.realwalkers.camp.NativeCampfirePlacement;
import dev.realwalkers.camp.NativeCampCooking;
import dev.realwalkers.camp.NightCampClock;
import dev.realwalkers.camp.CampRoles;
import dev.realwalkers.camp.CampRoles.Duty;
import dev.realwalkers.work.WorkerInventory;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Camps for generated faction roads: actual travel, supplies, prayer, meals and poses. */
@EventBusSubscriber(modid="realwalkers")
public final class FactionNightCamp {
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static final Map<UUID,Camp> camps=new HashMap<>();
    private static final String EQUIPPED="GodoneFactionCampSupplies";
    private static final String LAST_DAY="GodoneFactionCampLastDay";
    private static final String SQUAD="GodoneRoadSquad";
    private static final class Camp {
        final ServerLevel level;final long day,began;
        final BlockPos fire;final Walker host,cook,quartermaster,server;final List<Walker> members;
        final List<Set<Duty>> duties;
        final Map<UUID,Long> lastDefense=new HashMap<>();
        final List<BlockPos> spots;final Map<Walker,ArmorStand> seats=new HashMap<>();
        final Set<Walker> prayer=new HashSet<>();
        final Map<Walker,Long> individualPrayer=new HashMap<>();
        final Map<Walker,BlockPos> prayerSpots=new HashMap<>();
        long nextPrayerPlan;
        final Map<Walker,Long> lastStep=new HashMap<>();
        final Set<Walker> bed=new HashSet<>();
        final Map<Walker,BlockPos> sleepGoals=new HashMap<>();
        long packingAt=-1;int packingStage;
        final BlockPos pot;
        Display.TextDisplay bubble;
        Walker bubbleSpeaker,bubbleListener;
        long prayerAt=-1, nextCook, nextLine,eatAt;
        int ingredients, lines, meals, served, sleeping;
        boolean fired,usesPot,brew,vanillaFuel,done,heldForClick;
        NativeSupperPot.Plan plan;
        long lastTick=-1;
        Camp(ServerLevel l,BlockPos fire,Walker host,List<Walker> members,List<BlockPos> spots){
            this.level=l;this.fire=fire;this.host=host;this.members=members;this.spots=spots;this.pot=fire.above();
            this.duties=CampRoles.assign(members.size());
            this.cook=holder(Duty.COOK);this.quartermaster=holder(Duty.SUPPLIES);this.server=holder(Duty.SERVE);
            began=l.getGameTime();day=NightCampClock.campDay(l.getDayTime());
        }
        Walker holder(Duty duty){
            for(int i=0;i<members.size();i++)if(duties.get(i).contains(duty))return members.get(i);
            throw new IllegalStateException("missing "+duty);
        }
    }
    private FactionNightCamp(){}
    public static void assignSquad(Walker w,String squad){
        if(squad!=null&&!squad.isBlank()&&squad.length()<=64&&w.getPersistentData().getString(SQUAD).isEmpty())
            w.getPersistentData().putString(SQUAD,squad);
    }
    static boolean ownsMotion(Walker w){return camps.containsKey(w.getUUID());}
    static UUID wardHousehold(Walker w){
        var camp=camps.get(w.getUUID());
        return camp==null?w.getUUID():camp.host.getUUID();
    }
    static dev.realwalkers.camp.PrayerPerimeter.Prayer wardEnvelope(Walker walker){
        var camp=camps.get(walker.getUUID());
        if(camp==null)return new dev.realwalkers.camp.PrayerPerimeter.Prayer(walker.getX(),walker.getZ(),3.0);
        double loX=camp.fire.getX()+.5,hiX=loX,loZ=camp.fire.getZ()+.5,hiZ=loZ;
        for(var work:camp.spots){
            loX=Math.min(loX,work.getX()+.5);hiX=Math.max(hiX,work.getX()+.5);
            loZ=Math.min(loZ,work.getZ()+.5);hiZ=Math.max(hiZ,work.getZ()+.5);
        }
        // Stable envelope from the work area chosen for this specific camp,
        // rather than independent radius circles that leave blind notches.
        return new dev.realwalkers.camp.PrayerPerimeter.Prayer((loX+hiX)*.5,(loZ+hiZ)*.5,
                Math.max(2.5,(hiX-loX)*.5+1.55),Math.max(2.5,(hiZ-loZ)*.5+1.55));
    }
    public record Witness(BlockPos fire,int group,int prayed,int meals,int seats,int exchanges,int asleep,boolean lit){}
    public static Witness witness(Walker host){
        var c=camps.get(host.getUUID());
        return c==null?null:new Witness(c.fire,c.members.size(),c.prayer.size(),c.meals,c.seats.size(),c.lines,c.sleeping,c.fired);
    }
    private static net.minecraft.world.SimpleContainer pack(Walker w){
        return ((WorkerInventory)(Object)w).realwalkersWorkInventory();
    }
    public static void equipTraveler(Walker w,String faction){
        var n=w.getPersistentData();if(n.getBoolean(EQUIPPED))return;
        n.putBoolean(EQUIPPED,true);
        if(w.social.faction.isEmpty())w.assignSocial(faction,"reserved");
        if(n.getString("GodoneDeity").isBlank())n.putString("GodoneDeity","godone:"+w.social.faction);
        keep(w,new ItemStack(Items.CAMPFIRE));
        if(NativeSupperPot.item()!=Items.AIR){
            keep(w,new ItemStack(NativeSupperPot.item()));
            for(var it:NativeSupperPot.RECIPE)keep(w,new ItemStack(it,2));
        }
        keep(w,new ItemStack(Items.POTATO,2));
        // Issued once at departure, never materialized in the middle of a trip.
        provisionFieldKit(w);
    }
    private static void provisionFieldKit(Walker w){
        boolean guard=w.getPersistentData().getBoolean(RoadThreats.ESCORT)||
            Math.floorMod(w.getUUID().hashCode(),4)==0;
        if(guard)w.getPersistentData().putBoolean(RoadThreats.ESCORT,true);
        var tool=guard?Items.IRON_SWORD:Items.STONE_AXE;
        if(w.getMainHandItem().isEmpty())w.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(tool));
        else keep(w,new ItemStack(tool));
        equipIfEmpty(w,EquipmentSlot.HEAD,guard?Items.CHAINMAIL_HELMET:Items.LEATHER_HELMET);
        equipIfEmpty(w,EquipmentSlot.CHEST,guard?Items.CHAINMAIL_CHESTPLATE:Items.LEATHER_CHESTPLATE);
        equipIfEmpty(w,EquipmentSlot.FEET,guard?Items.CHAINMAIL_BOOTS:Items.LEATHER_BOOTS);
        keep(w,new ItemStack(Items.BREAD,4));
        keep(w,new ItemStack(Items.TORCH,4));
        keep(w,net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION,
            net.minecraft.world.item.alchemy.Potions.WATER));
        if(guard)keep(w,new ItemStack(Items.SHIELD));
        else keep(w,new ItemStack(Items.FLINT_AND_STEEL));
    }
    private static void equipIfEmpty(Walker w,EquipmentSlot slot,Item item){
        if(w.getItemBySlot(slot).isEmpty())w.setItemSlot(slot,new ItemStack(item));
    }
    private static void keep(Walker w,ItemStack item){
        var extra=pack(w).addItem(item);if(!extra.isEmpty())w.spawnAtLocation(extra);
    }
    private static boolean hold(Walker w, Item item){
        if(w.getMainHandItem().is(item))return true;
        if(!w.getMainHandItem().isEmpty()){keep(w,w.getMainHandItem().copy());w.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);}
        var bag=pack(w);
        for(int i=0;i<bag.getContainerSize();i++)if(bag.getItem(i).is(item)){
            w.setItemInHand(InteractionHand.MAIN_HAND,bag.removeItem(i,1));return true;
        }
        return false;
    }
    private static void stow(Walker w){
        if(w.getMainHandItem().isEmpty())return;
        var stack=w.getMainHandItem().copy();w.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);keep(w,stack);
    }
    public static boolean step(ServerLevel l,Walker w,List<BlockPos> road,int node){
        var current=camps.get(w.getUUID());if(current!=null){advance(current);return true;}
        long local=Math.floorMod(l.getDayTime(),NightCampClock.DAY);long day=NightCampClock.campDay(l.getDayTime());
        if(local<NightCampClock.DUSK||local>=15_200||w.isPassenger()||!w.isAlive()||!w.onGround()||
                !w.getPersistentData().getBoolean(EQUIPPED)||w.getPersistentData().getString("GodoneDeity").isBlank()
                ||(w.getPersistentData().contains(LAST_DAY)&&w.getPersistentData().getLong(LAST_DAY)==day)
                ||(!pack(w).hasAnyOf(Set.of(Items.CAMPFIRE))&&!w.getMainHandItem().is(Items.CAMPFIRE)))return false;
        var squad=w.getPersistentData().getString(SQUAD);
        var members=new ArrayList<Walker>();members.add(w);
        if(!squad.isBlank())l.getEntitiesOfClass(Walker.class,w.getBoundingBox().inflate(12,2,12),n->n!=w&&n.isAlive()&&n.onGround()&&!n.isPassenger()&&
            n.getPersistentData().getBoolean(EQUIPPED)&&!ownsMotion(n)&&
            squad.equals(n.getPersistentData().getString(SQUAD))&&
            (!n.getPersistentData().contains(LAST_DAY)||n.getPersistentData().getLong(LAST_DAY)!=day))
            .stream().sorted(Comparator.comparingDouble(w::distanceToSqr)).forEach(members::add);
        var anchor=road.get(Math.clamp(node,0,road.size()-1));
        int ring=Math.max(2,(int)Math.ceil(members.size()/4.0));
        for(int radius:new int[]{10,12,14,16})for(Direction side:Direction.Plane.HORIZONTAL){
            var site=anchor.relative(side,radius);
            var spots=nearbyWorkSpots(l,site,road,members,ring);
            if(spots.size()!=members.size()||!clear(l,site)||spots.stream().anyMatch(p->!clear(l,p))||!l.isEmptyBlock(site.above(2))
                    ||nearRoad(road,site)||spots.stream().anyMatch(p->nearRoad(road,p))
                    ||camps.values().stream().anyMatch(c->c.level==l&&c.fire.distSqr(site)<144))continue;
            var camp=new Camp(l,site,w,members,spots);
            for(var a:members){a.getPersistentData().putLong(LAST_DAY,day);a.getNavigation().stop();camps.put(a.getUUID(),camp);}
            LOG.info("GODONE_FACTION_NIGHT_SETUP fire={} group={} squad={} duties={}",site,members.size(),squad,camp.duties);
            advance(camp);return true;
        }
        return false;
    }
    private static List<BlockPos> nearbyWorkSpots(ServerLevel level,BlockPos fire,List<BlockPos> road,
                                                    List<Walker> members,int ring){
        var candidates=new ArrayList<BlockPos>();
        for(int dx=-ring-1;dx<=ring+1;dx++)for(int dz=-ring-1;dz<=ring+1;dz++){
            double r=Math.hypot(dx,dz);
            if(r<1.6||r>ring+1)continue;
            var p=fire.offset(dx,0,dz);
            if(clear(level,p)&&!nearRoad(road,p))candidates.add(p);
        }
        var result=new ArrayList<BlockPos>();
        for(int i=0;i<members.size();i++){
            var walker=members.get(i);
            final boolean fireWorker=i==0,cookWorker=i==1;
            var best=candidates.stream()
                .filter(p->!fireWorker&&!cookWorker||p.distSqr(fire)<=8)
                .filter(p->result.stream().noneMatch(q->q.distSqr(p)<3.9))
                .min(Comparator.comparingDouble(p->walker.position().distanceToSqr(Vec3.atBottomCenterOf(p))
                          +(fireWorker||cookWorker?.27*p.distSqr(fire):0))).orElse(null);
            if(best==null)return List.of();
            result.add(best);candidates.remove(best);
        }
        return List.copyOf(result);
    }
    private static boolean nearRoad(List<BlockPos> road,BlockPos p){
        return road.stream().anyMatch(q->p.distSqr(q)<81);
    }
    private static boolean clear(ServerLevel l,BlockPos p){
        return l.hasChunkAt(p)&&l.getWorldBorder().isWithinBounds(p)&&l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())
            &&l.getBlockState(p.below()).is(Blocks.GRASS_BLOCK);
    }
    private static void advance(Camp c){
        if(c.done)return;
        var l=c.level;long now=l.getGameTime();
        if(c.lastTick==now)return;c.lastTick=now;
        long local=Math.floorMod(l.getDayTime(),NightCampClock.DAY);
        if(c.members.stream().anyMatch(w->!w.isAlive()||w.isRemoved()||w.level()!=l)){end(c);return;}
        if(c.day!=NightCampClock.campDay(l.getDayTime())||local<NightCampClock.DUSK){packAtDawn(c,now);return;}
        if(defend(c,now))return;
        if(c.fired&&local>=NightCampClock.NIGHT&&c.prayerSpots.isEmpty()&&now>=c.nextPrayerPlan){
            c.nextPrayerPlan=now+33;
            planPrayerStandings(c);
        }
        var ready=new HashSet<Walker>();
        for(int i=0;i<c.members.size();i++){
            var w=c.members.get(i);
            var prayerSpot=local>=NightCampClock.NIGHT&&!c.prayer.contains(w)?c.prayerSpots.get(w):null;
            var p=prayerSpot!=null?prayerSpot:choreSpot(c,i,local,now);
            if(c.seats.containsKey(w)||w.getPose()==Pose.SLEEPING)continue;
            var approach=w.position().subtract(Vec3.atBottomCenterOf(p));
            boolean leavesFireClear=!w.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(c.fire).inflate(.10,0,.10));
            boolean atSpot=approach.horizontalDistance()<=(prayerSpot==null?1.45:.67)&&Math.abs(approach.y)<1.1&&leavesFireClear&&
                 (w!=c.host||w.distanceToSqr(c.fire.getCenter())<=8.6);
            if(!atSpot){
                if(now-c.began>700&&!c.fired){end(c);return;}
                var nav=w.getNavigation();
                if(nav.isDone()||now-c.lastStep.getOrDefault(w,-100L)>32){
                    c.lastStep.put(w,now);
                    var path=nav.createPath(p,0);
                    if(path!=null&&path.canReach())nav.moveTo(path,.84);
                    if(Boolean.getBoolean("godone.qa.factionNight")&&now%40==0)
                        LOG.info("GODONE_FACTION_NIGHT_APPROACH actor={} actual={} target={} canReach={} away={}",w.getUUID(),w.position(),p,path!=null&&path.canReach(),approach.horizontalDistance());
                }
            }else {ready.add(w);w.getNavigation().stop();}
        }
        if(!c.fired){
            if(!ready.contains(c.host))return;
            face(c.host,c.fire);
            if(!hold(c.host,Items.CAMPFIRE)||(now-c.began>770)){end(c);return;}
            if(c.nextCook==0){c.nextCook=now+15;return;}
            if(now<c.nextCook)return;
            c.fired=NativeCampfirePlacement.place(l,c.host,InteractionHand.MAIN_HAND,c.fire,Direction.NORTH);
            c.nextCook=0;
            if(c.fired)LOG.info("GODONE_FACTION_NIGHT_FIRE held_and_placed {}",c.fire);
            else if(Boolean.getBoolean("godone.qa.factionNight"))LOG.info("GODONE_FACTION_NIGHT_FIRE_RETRY at={} host={} block={}",c.fire,c.host.position(),l.getBlockState(c.fire));
            return;
        }
        if(local<NightCampClock.NIGHT){
            if(ready.contains(c.cook)&&!c.cook.equals(c.host)&&now-c.began>35){
                face(c.cook,c.fire);
                if(c.plan==null&&NativeSupperPot.item()!=Items.AIR)
                    c.plan=NativeSupperPot.choose(l,c.members.stream().flatMap(w->pack(w).getItems().stream()).toList(),c.members.size());
                if(c.plan!=null&&!c.plan.clicks().isEmpty())prepare(c,c.plan.clicks().getFirst());
            }
            return;
        }
        if(c.prayerAt<0)c.prayerAt=now;
        for(int i=0;i<c.members.size();i++){
            var w=c.members.get(i);
            if(c.prayer.contains(w)||!c.prayerSpots.containsKey(w)||!ready.contains(w)||now<c.prayerAt+(i*9L+Math.floorMod(w.getUUID().hashCode(),8)))continue;
            face(w,c.fire);
            var begun=c.individualPrayer.get(w);
            if(begun==null){
                c.individualPrayer.put(w,now);w.setGesture(now,SocialGesture.PRAY);
                continue;
            }
            if(now-begun>=54&&RoadPrayerWard.start(l,w)){
                c.prayer.add(w);w.clearGesture();
                LOG.info("GODONE_FACTION_NIGHT_PRAYER at={} deity={}",w.position(),w.getPersistentData().getString("GodoneDeity"));
            }
        }
        if(local>=NightCampClock.BEDTIME){
            clearBubble(c);
            for(int i=0;i<c.members.size();i++){
                var w=c.members.get(i);
                if(c.bed.contains(w)||local<NightCampClock.BEDTIME+8*i||w.isUsingItem())continue;
                if(c.seats.containsKey(w)){w.stopRiding();c.seats.remove(w).discard();}
                var ground=c.sleepGoals.get(w);
                if(ground==null||!sleepSite(c,w,ground)){
                    ground=nearestSleep(c,w);
                    if(ground==null){c.sleepGoals.remove(w);continue;}
                    c.sleepGoals.put(w,ground);
                }
                var feet=Vec3.atBottomCenterOf(ground);
                if(w.position().subtract(feet).horizontalDistance()>.58||Math.abs(w.getY()-feet.y)>.65){
                    if(w.getNavigation().isDone()||now-c.lastStep.getOrDefault(w,-100L)>32){
                        c.lastStep.put(w,now);
                        var path=w.getNavigation().createPath(ground,0);
                        if(path!=null&&path.canReach())w.getNavigation().moveTo(path,.82);
                        else c.sleepGoals.remove(w);
                    }
                    continue;
                }
                if(!w.onGround())continue;
                w.getNavigation().stop();w.clearGesture();face(w,c.fire);w.setXRot(0);
                w.setPose(Pose.SLEEPING);
                if(w.getPose()==Pose.SLEEPING){c.bed.add(w);c.sleeping=c.bed.size();
                    LOG.info("GODONE_FACTION_NIGHT_SLEEP actor={} feet={} count={} time={}",w.getUUID(),w.position(),c.sleeping,local);}
            }
            return;
        }
        if(c.meals<c.members.size()){
            if(!c.cook.isUsingItem()&&ready.contains(c.cook)&&c.prayer.contains(c.cook))cook(c,now);
            if(c.meals==0)return;
        }
        if(c.served<c.members.size()&&c.served<c.meals){
            int recipient=c.served;
            var w=diner(c,recipient);
            if(!c.prayer.contains(w)||(w==c.cook&&c.meals<c.members.size()))return;
            if(!c.seats.containsKey(w)){sit(c,w,recipient);if(!c.seats.containsKey(w))return;}
            c.served++;
            if(hold(w,c.usesPot?c.plan.output():Items.BAKED_POTATO)){w.startUsingItem(InteractionHand.MAIN_HAND);c.eatAt=now;}
        }
        // Do not interrupt the real held-item eating animation with a gesture.
        if(c.served<c.members.size()||c.members.stream().anyMatch(Walker::isUsingItem)||now-c.eatAt<40)return;
        if(c.nextLine==0)c.nextLine=now+12;
        if(c.bubble!=null&&c.bubbleSpeaker!=null){
            placeBubble(c.bubble,c.bubbleSpeaker);
            if(c.bubbleListener!=null){turnToward(c,c.bubbleSpeaker,c.bubbleListener);turnToward(c,c.bubbleListener,c.bubbleSpeaker);}
        }
        if(now>=c.nextLine&&c.members.size()>1&&c.lines<4){
            var speaker=c.members.get(c.lines%c.members.size());var listener=c.members.get((c.lines+1)%c.members.size());
            String[] lines={"火够暖。你那边还好吧？","好。吃完了就歇一会儿。","明早再赶路。","嗯，我把碗收起来。"};
            turnToward(c,speaker,listener);turnToward(c,listener,speaker);
            // Reuse the normal Walker gesture channel: the same emote renderer
            // used by daytime greetings also receives this seated conversation.
            if(c.lines==0)speaker.setGesture(now,SocialGesture.WAVE);
            else if(c.lines==1)speaker.setGesture(now,SocialGesture.CLAP);
            show(c,speaker,lines[c.lines]);c.bubbleListener=listener;c.lines++;c.nextLine=now+72;
            LOG.info("GODONE_FACTION_NIGHT_TALK exchange={} actor={}",c.lines,speaker.getUUID());
        }else if(c.lines>=4&&now>=c.nextLine)clearBubble(c);
    }
    /** Choose positions whose independent wards jointly cover the useful camp area. */
    private static void planPrayerStandings(Camp c){
        var wanted=new ArrayList<Vec3>();
        wanted.add(c.fire.getCenter());
        int minX=c.fire.getX(),maxX=minX,minZ=c.fire.getZ(),maxZ=minZ;
        for(var p:c.spots){
            minX=Math.min(minX,p.getX());maxX=Math.max(maxX,p.getX());
            minZ=Math.min(minZ,p.getZ());maxZ=Math.max(maxZ,p.getZ());
        }
        // Cover the real work spots, their four body-clearance corners,
        // and the links to the fire; do not invent unused rectangular corners.
        var center=c.fire.getCenter();
        for(var work:c.spots){
            var at=Vec3.atBottomCenterOf(work);
            for(double dx:new double[]{-.58,.58})for(double dz:new double[]{-.58,.58})wanted.add(at.add(dx,0,dz));
            var delta=at.subtract(center);double length=delta.horizontalDistance();
            if(length>.001){
                var side=new Vec3(-delta.z/length,0,delta.x/length).scale(.42);
                for(double t:new double[]{.25,.50,.75}){
                    var mid=center.lerp(at,t);
                    wanted.add(mid.add(side));wanted.add(mid.subtract(side));
                }
            }
        }
        var candidates=new ArrayList<BlockPos>();
        for(int x=minX-1;x<=maxX+1;x++)for(int z=minZ-1;z<=maxZ+1;z++){
            var p=new BlockPos(x,c.fire.getY(),z);
            if(clear(c.level,p)&&p.distSqr(c.fire)>=2.0&&p.distSqr(c.fire)<=42)candidates.add(p);
        }
        var coverage=new HashMap<BlockPos,BitSet>();
        for(var p:candidates){
            var bits=new BitSet(wanted.size());
            for(int j=0;j<wanted.size();j++){
                var point=wanted.get(j);
                if(Math.abs(point.x-p.getX()-.5)<=RoadPrayerWard.CAMP_HALF_SIZE-.67&&Math.abs(point.z-p.getZ()-.5)<=RoadPrayerWard.CAMP_HALF_SIZE-.67)bits.set(j);
            }
            coverage.put(p,bits);
        }
        var choices=new LinkedHashMap<Walker,BlockPos>();
        for(int pass=0;pass<4;pass++)for(int i=0;i<c.members.size();i++){
            var w=c.members.get((i+pass)%c.members.size());choices.remove(w);
            var others=new BitSet();
            for(var p:choices.values())others.or(coverage.get(p));
            BlockPos best=null;double score=-Double.MAX_VALUE;
            for(var p:candidates){
                if(choices.values().stream().anyMatch(q->q.distSqr(p)<1.9))continue;
                var extra=(BitSet)coverage.get(p).clone();extra.andNot(others);
                double sc=extra.cardinality()*100-w.position().distanceToSqr(Vec3.atBottomCenterOf(p));
                if(sc>score){score=sc;best=p;}
            }
            if(best==null)return;choices.put(w,best);
        }
        var combined=new BitSet();choices.values().forEach(p->combined.or(coverage.get(p)));
        if(combined.cardinality()!=wanted.size())return; // no false assurance when the ground cannot support the full outline
        c.prayerSpots.putAll(choices);
        LOG.info("GODONE_CAMP_PERSONAL_WARD_PLAN members={} samplePoints={}",choices.size(),wanted.size());
    }
    private static BlockPos nearestSleep(Camp c,Walker w){
        var start=w.blockPosition();BlockPos best=null;double distance=Double.POSITIVE_INFINITY;
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++){
            var p=start.offset(x,0,z);
            if(!sleepSite(c,w,p))continue;
            double d=w.position().distanceToSqr(Vec3.atBottomCenterOf(p));
            if(d<distance){best=p;distance=d;}
        }
        return best;
    }
    private static boolean sleepSite(Camp c,Walker w,BlockPos p){
        if(!clear(c.level,p)||!RoadPrayerWard.protectsGround(c.level,p))return false;
        double fromFire=Math.hypot(p.getX()-c.fire.getX(),p.getZ()-c.fire.getZ());
        if(fromFire<1.9||fromFire>4.1)return false;
        for(var e:c.sleepGoals.entrySet())if(e.getKey()!=w&&e.getValue().distSqr(p)<5)return false;
        var at=Vec3.atBottomCenterOf(p);
        return c.level.getEntities(w,new net.minecraft.world.phys.AABB(at.x-.65,at.y,at.z-.65,
             at.x+.65,at.y+.8,at.z+.65),other->other instanceof net.minecraft.world.entity.LivingEntity&&other.isAlive()).isEmpty();
    }
    private static Walker diner(Camp c,int position){
        if(position==c.members.size()-1)return c.cook;
        int i=0;
        for(var w:c.members)if(w!=c.cook&&i++==position)return w;
        return c.cook;
    }
    private static void turnToward(Camp c,Walker speaker,Walker listener){
        var difference=listener.position().subtract(speaker.position());
        if(difference.horizontalDistanceSqr()<.2)return;
        float target=(float)Math.toDegrees(Math.atan2(-difference.x,difference.z));
        float yaw=speaker.getYRot()+net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(target-speaker.getYRot()),-18f,18f);
        var seat=c.seats.get(speaker);
        if(seat!=null)seat.setYRot(yaw);
        speaker.setYRot(yaw);speaker.setYHeadRot(yaw);speaker.setYBodyRot(yaw);
        speaker.getLookControl().setLookAt(listener,22,15);
    }
    private static void face(Walker w,BlockPos target){
        var at=target.getCenter();
        var delta=at.subtract(w.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        float pitch=(float)Math.toDegrees(Math.atan2(-delta.y,delta.horizontalDistance()));
        w.getLookControl().setLookAt(at.x,at.y,at.z,35,35);
        w.setYRot(yaw);w.setYBodyRot(yaw);w.setYHeadRot(yaw);w.setXRot(pitch);
    }
    private static BlockPos choreSpot(Camp c,int i,long local,long now){
        var w=c.members.get(i);var stand=c.spots.get(i);var jobs=c.duties.get(i);
        if(!jobs.contains(Duty.GUARD)||w==c.host||w==c.cook||
            (local>=NightCampClock.NIGHT&&!c.prayer.contains(w))||c.meals>=c.members.size())return stand;
        int dx=Integer.signum(stand.getX()-c.fire.getX()),dz=Integer.signum(stand.getZ()-c.fire.getZ());
        int side=((now-c.began+Math.floorMod(w.getUUID().hashCode(),45))/80)%2==0?1:-1;
        var outer=stand.offset(dx+dz*side,0,dz-dx*side);
        return clear(c.level,outer)&&RoadPrayerWard.protects(w)==(local>=NightCampClock.NIGHT)?outer:stand;
    }
    private static boolean defend(Camp c,long now){
        boolean engaged=false;
        for(int i=0;i<c.members.size();i++){
            var guard=c.members.get(i);
            if(!c.duties.get(i).contains(Duty.GUARD)||guard.getPose()==Pose.SLEEPING||
                    RoadPrayerWard.protects(guard)||guard.isPassenger())continue;
            var threat=c.level.getEntitiesOfClass(Mob.class,guard.getBoundingBox().inflate(2.8,1.6,2.8),
                    m->m.isAlive()&&m.getType().getCategory()==MobCategory.MONSTER&&guard.hasLineOfSight(m)
                        &&c.members.contains(m.getTarget())).stream()
                 .min(Comparator.comparingDouble(guard::distanceToSqr)).orElse(null);
            if(threat==null)continue;
            engaged|=guard==c.host;
            guard.getLookControl().setLookAt(threat,30,25);
            if(guard.distanceToSqr(threat)<=6.25&&now>=c.lastDefense.getOrDefault(guard.getUUID(),0L)){
                guard.swing(InteractionHand.MAIN_HAND,true);
                guard.doHurtTarget(threat);
                c.lastDefense.put(guard.getUUID(),now+22);
                LOG.info("GODONE_FACTION_NIGHT_DEFENSE guard={} threat={}",guard.getUUID(),threat.getType());
            }
        }
        return engaged&&!c.fired;
    }
    private static boolean prepare(Camp c,Item item){
        var cook=c.cook;
        if(!cook.getMainHandItem().is(item)&&!pack(cook).hasAnyOf(Set.of(item))){
            var suppliers=new ArrayList<Walker>();suppliers.add(c.quartermaster);suppliers.addAll(c.members);
            supplier:for(var helper:suppliers)if(helper!=cook){
                var spare=pack(helper);
                for(int i=0;i<spare.getContainerSize();i++)if(spare.getItem(i).is(item)){
                    keep(cook,spare.removeItem(i,1));helper.swing(InteractionHand.MAIN_HAND,true);break supplier;
                }
            }
        }
        return hold(cook,item);
    }
    private static void cook(Camp c,long now){
        var l=c.level;var w=c.cook;face(w,c.usesPot?c.pot:c.fire);if(now<c.nextCook)return;
        if(!c.brew){
            if(c.plan==null&&NativeSupperPot.item()!=Items.AIR){
                var carried=c.members.stream().flatMap(member->pack(member).getItems().stream()).toList();
                c.plan=NativeSupperPot.choose(l,carried,c.members.size());
            }
            if(c.plan==null){c.brew=true;return;}
            if(!c.heldForClick){
                if(!prepare(c,NativeSupperPot.item())){c.brew=true;return;}
                c.heldForClick=true;c.nextCook=now+16;return;
            }
            if(NativeSupperPot.place(l,w,c.pot)){w.swing(InteractionHand.MAIN_HAND,true);c.usesPot=true;LOG.info("GODONE_FACTION_NIGHT_POT pos={} recipe={}",c.pot,c.plan.recipe());}
            else if(Boolean.getBoolean("godone.qa.factionNight"))LOG.info("GODONE_FACTION_NIGHT_POT_REFUSED position={} cookDistance={} item={}",c.pot,w.distanceToSqr(c.pot.getCenter()),w.getMainHandItem());
            c.heldForClick=false;c.brew=true;c.nextCook=now+18;return;
        }
        if(c.usesPot){
            int slots=c.plan.clicks().size(),targets=c.members.size()*slots;
            if(c.ingredients<targets){
                int next=c.ingredients%slots;var item=c.plan.clicks().get(next);
                if(!c.heldForClick){
                    if(!prepare(c,item))return;
                    c.heldForClick=true;c.nextCook=now+13;return;
                }
                if(NativeSupperPot.add(l,w,c.pot,c.plan,next)){
                    w.swing(InteractionHand.MAIN_HAND,true);c.ingredients++;c.heldForClick=false;LOG.info("GODONE_FACTION_NIGHT_CLICK ingredient={}",item);
                }
                c.nextCook=now+15;
            }
            var meal=NativeSupperPot.serve(l,w,c.pot,c.plan);
            if(!meal.isEmpty()){
                w.swing(InteractionHand.MAIN_HAND,true);
                var recipient=diner(c,c.meals);
                if(c.server!=recipient){keep(c.server,meal);give(c.server,recipient,c.plan.output());}
                else keep(recipient,meal);
                c.meals++;
                LOG.info("GODONE_FACTION_NIGHT_MEAL native_pot={} recipe={} recipient={}",c.pot,c.plan.recipe(),recipient.getUUID());
            }
        }else{
            if(!c.vanillaFuel&&prepare(c,Items.POTATO)){
                c.vanillaFuel=NativeCampCooking.tryCook(l,w,InteractionHand.MAIN_HAND,c.fire,
                    ()->NativeCampfirePlacement.owns(l,c.host,c.fire))==NativeCampCooking.Result.STARTED;
            }
            for(var e:l.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(c.fire).inflate(1),
                    item->item.getItem().is(Items.BAKED_POTATO))){
                var recipient=diner(c,c.meals);
                keep(recipient,e.getItem().copy());e.discard();c.meals++;c.vanillaFuel=false;break;
            }
            c.nextCook=now+10;
        }
    }
    private static void give(Walker from,Walker to,Item item){
        var inventory=pack(from);
        for(int i=0;i<inventory.getContainerSize();i++)if(inventory.getItem(i).is(item)){
            keep(to,inventory.removeItem(i,1));from.swing(InteractionHand.MAIN_HAND,true);return;
        }
    }
    private static void sit(Camp c,Walker w,int index){
        if(w.isPassenger())return;
        var at=w.position();
        var feet=w.blockPosition();
        if(!w.onGround()||!clear(c.level,feet)||w.distanceToSqr(c.fire.getCenter())<1.7||!RoadPrayerWard.protects(w))return;
        var seat=new ArmorStand(c.level,at.x,feet.getY()+.13,at.z);
        var flags=new CompoundTag();flags.putBoolean("Marker",true);flags.putBoolean("Invisible",true);
        flags.putBoolean("NoGravity",true);flags.putBoolean("Invulnerable",true);seat.load(flags);
        seat.setPos(at.x,feet.getY()+.16,at.z);
        seat.addTag("godone_ephemeral_camp_seat");
        var d=c.fire.getCenter().subtract(seat.position());float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        seat.setYRot(yaw);w.setYRot(yaw);w.setYBodyRot(yaw);w.setYHeadRot(yaw);
        if(c.level.addFreshEntity(seat)&&w.startRiding(seat,true)){c.seats.put(w,seat);LOG.info("GODONE_FACTION_NIGHT_SIT actor={}",w.getUUID());}
        else seat.discard();
    }
    private static void clearBubble(Camp c){if(c.bubble!=null){c.bubble.discard();c.bubble=null;c.bubbleSpeaker=null;c.bubbleListener=null;}}
    private static void show(Camp c,Walker w,String line){
        clearBubble(c);
        var text=EntityType.TEXT_DISPLAY.create(c.level);if(text==null)return;
        var tag=new CompoundTag();
        tag.putString("text",Component.Serializer.toJson(Component.literal("▸ ").withColor(0xe9c98d)
            .append(Component.literal(line).withColor(0xfff3dc)),c.level.registryAccess()));
        tag.putString("billboard","center");tag.putString("alignment","center");tag.putInt("background",0xe52a211c);
        tag.putBoolean("shadow",true);tag.putInt("line_width",120);tag.putFloat("view_range",.42f);
        var light=new CompoundTag();light.putInt("block",15);light.putInt("sky",15);tag.put("brightness",light);
        text.load(tag);placeBubble(text,w);text.addTag("godone_ephemeral_camp_seat");
        if(c.level.addFreshEntity(text)){c.bubble=text;c.bubbleSpeaker=w;}
    }
    private static void placeBubble(Display.TextDisplay text,Walker speaker){
        text.setPos(speaker.getX(),speaker.getEyeY()+.42,speaker.getZ());
    }
    private static void packAtDawn(Camp c,long now){
        if(c.packingAt<0){
            c.packingAt=now;clearBubble(c);
            for(var w:c.members){
                RoadPrayerWard.stop(w);w.clearGesture();w.setShiftKeyDown(false);
                if(w.getPose()==Pose.SLEEPING&&w.getSleepingPos().isEmpty())w.setPose(Pose.STANDING);
                if(c.seats.containsKey(w)){w.stopRiding();c.seats.remove(w).discard();}
            }
        }
        long age=now-c.packingAt;
        if(c.packingStage==0&&age>=12){
            var cook=c.cook;
            if(c.usesPot&&cook.distanceToSqr(c.pot.getCenter())<=10.0&&NativeSupperPot.pack(c.level,cook,c.pot)){
                face(cook,c.pot);cook.swing(InteractionHand.MAIN_HAND,true);
                stow(cook);cook.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(NativeSupperPot.item()));
                LOG.info("GODONE_FACTION_NIGHT_PACK_POT actor={}",cook.getUUID());
            }
            c.packingStage=1;
        }
        if(c.packingStage==1&&age>=32){
            var host=c.host;
            if(host.distanceToSqr(c.fire.getCenter())<=9&&c.level.isEmptyBlock(c.pot)&&
                NativeCampfirePlacement.owns(c.level,host,c.fire)&&
                NativeCampfirePlacement.finish(c.level,host,c.fire)&&c.level.removeBlock(c.fire,false)){
                face(host,c.fire);host.swing(InteractionHand.MAIN_HAND,true);
                stow(host);host.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CAMPFIRE));
                LOG.info("GODONE_FACTION_NIGHT_PACK_FIRE actor={}",host.getUUID());
            }
            c.packingStage=2;
        }
        if(age>=58)end(c);
    }
    private static void end(Camp c){
        if(c.done)return;c.done=true;clearBubble(c);
        for(var w:c.members){camps.remove(w.getUUID(),c);RoadPrayerWard.stop(w);w.setShiftKeyDown(false);if(w.greetingGesture()==SocialGesture.PRAY)w.clearGesture();
            if(c.seats.containsKey(w)){w.stopRiding();c.seats.remove(w).discard();}
            if(w.getPose()==Pose.SLEEPING&&w.getSleepingPos().isEmpty())w.setPose(Pose.STANDING);
            stow(w);w.getNavigation().stop();}
        if(c.usesPot&&NativeSupperPot.pack(c.level,c.cook,c.pot))keep(c.cook,new ItemStack(NativeSupperPot.item()));
        if(NativeCampfirePlacement.finish(c.level,c.host,c.fire)&&!c.usesPot
                && c.level.removeBlock(c.fire,false))keep(c.host,new ItemStack(Items.CAMPFIRE));
        else if(c.usesPot&&c.level.isEmptyBlock(c.pot)&&NativeCampfirePlacement.owns(c.level,c.host,c.fire)
                &&c.level.removeBlock(c.fire,false))keep(c.host,new ItemStack(Items.CAMPFIRE));
        LOG.info("GODONE_FACTION_NIGHT_DAWN fire={}",c.fire);
    }
    @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
        if(e.getServer().getTickCount()%5!=0)return;
        for(var camp:new HashSet<>(camps.values()))if(camp.level.getServer()==e.getServer())advance(camp);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        for(var camp:new HashSet<>(camps.values()))if(camp.level.getServer()==e.getServer())end(camp);
    }
}
